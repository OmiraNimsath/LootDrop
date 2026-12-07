# The shared stack's outputs: the VPC, load balancer, database and registry.
data "terraform_remote_state" "shared" {
  backend = "s3"
  config = {
    bucket = var.state_bucket
    key    = "shared/terraform.tfstate"
    region = var.region
  }
}

locals {
  shared = data.terraform_remote_state.shared.outputs
}

module "environment" {
  source = "../../modules/environment"

  environment = "staging"
  region      = var.region

  vpc_id                          = local.shared.vpc_id
  task_subnet_ids                 = local.shared.public_subnet_ids
  load_balancer_security_group_id = local.shared.load_balancer_security_group_id
  load_balancer_listener_arn      = local.shared.load_balancer_listener_arn
  load_balancer_dns_name          = local.shared.load_balancer_dns_name
  load_balancer_arn_suffix        = local.shared.load_balancer_arn_suffix
  database_address                = local.shared.database_address
  database_port                   = local.shared.database_port
  database_name                   = local.shared.database_name
  database_secret_arn             = local.shared.database_secret_arn
  database_security_group_id      = local.shared.database_security_group_id
  ecr_repository_url              = local.shared.ecr_repository_url
  ses_identity_arns               = local.shared.ses_identity_arns
  sender_email                    = local.shared.sender_email

  listener_rule_priority = 100

  # Staging costs least on Spot, and can be stopped completely by setting both counts to 0.
  api_desired_count        = var.api_desired_count
  worker_desired_count     = var.worker_desired_count
  api_capacity_provider    = "FARGATE_SPOT"
  worker_capacity_provider = "FARGATE_SPOT"
  service_alarms_enabled   = false

  domain_name     = var.domain_name
  certificate_arn = var.certificate_arn
  alarm_emails    = var.alarm_emails
}
