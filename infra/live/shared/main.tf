# What staging and production share: the network, the load balancer, the database instance,
# the image registry, email sending, and the monthly budget. Sharing these is the main saving
# (see docs/adr): a second load balancer and database would roughly double the bill.

module "network" {
  source = "../../modules/network"

  name = "lootdrop"
}

module "registry" {
  source = "../../modules/ecr"

  name = "lootdrop"
}

module "database" {
  source = "../../modules/rds"

  name       = "lootdrop"
  vpc_id     = module.network.vpc_id
  subnet_ids = module.network.private_subnet_ids
}

module "email" {
  source = "../../modules/ses"

  domain_name         = var.domain_name
  sender_email        = var.sender_email
  verified_recipients = var.ses_verified_recipients
}

module "budget" {
  source = "../../modules/budgets"

  emails = var.budget_emails
}

# ---------- The load balancer ----------
#
# One load balancer for both environments. It accepts connections only from CloudFront's
# servers (an AWS-maintained list of their addresses), and forwards a request only if it carries
# an environment's secret X-Origin-Verify header, which picks staging or production. Each
# environment adds its own rule; anything else gets 403.

data "aws_ec2_managed_prefix_list" "cloudfront" {
  name = "com.amazonaws.global.cloudfront.origin-facing"
}

resource "aws_security_group" "load_balancer" {
  name        = "lootdrop-load-balancer"
  description = "HTTP from CloudFront only; out to the ECS tasks."
  vpc_id      = module.network.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "load_balancer_from_cloudfront" {
  security_group_id = aws_security_group.load_balancer.id
  description       = "HTTP from CloudFront"
  prefix_list_id    = data.aws_ec2_managed_prefix_list.cloudfront.id
  ip_protocol       = "tcp"
  from_port         = 80
  to_port           = 80
}

resource "aws_vpc_security_group_egress_rule" "load_balancer_to_tasks" {
  security_group_id = aws_security_group.load_balancer.id
  description       = "To the ECS tasks"
  cidr_ipv4         = module.network.vpc_cidr_block
  ip_protocol       = "tcp"
  from_port         = 8080
  to_port           = 8080
}

resource "aws_lb" "this" {
  name               = "lootdrop"
  load_balancer_type = "application"
  internal           = false
  security_groups    = [aws_security_group.load_balancer.id]
  subnets            = module.network.public_subnet_ids

  # Refuse requests with malformed headers instead of passing them to the app.
  drop_invalid_header_fields = true
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.this.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type = "fixed-response"

    fixed_response {
      content_type = "text/plain"
      message_body = "Forbidden"
      status_code  = "403"
    }
  }
}
