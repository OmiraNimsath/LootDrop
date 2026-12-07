# Everything one environment (staging or production) needs on top of the shared VPC, load
# balancer, database and image registry. live/staging and live/production each use this module
# with their own settings, so the two environments can't drift apart by accident.

data "aws_caller_identity" "current" {}

locals {
  name  = "lootdrop-${var.environment}"
  image = "${var.ecr_repository_url}:${var.initial_image_tag}"

  # The ceiling on what this environment's roles may do. Created by infra/bootstrap; the deploy
  # roles can only create roles that carry it.
  task_boundary_arn = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:policy/lootdrop-${var.environment}-task-boundary"

  # Each environment has its own schema in the shared database. Flyway creates it on the first
  # migration, and currentSchema makes every query use it.
  database_url = "jdbc:postgresql://${var.database_address}:${var.database_port}/${var.database_name}?currentSchema=${var.environment}"

  app_environment = {
    LOOTDROP_ENVIRONMENT              = var.environment
    SPRING_DATASOURCE_URL             = local.database_url
    SPRING_FLYWAY_DEFAULT_SCHEMA      = var.environment
    LOOTDROP_AWS_QUEUES_PRICECHECKS   = module.price_checks.name
    LOOTDROP_AWS_QUEUES_NOTIFICATIONS = module.notifications.name
    LOOTDROP_WEB_BASE_URL             = module.site.url
    LOOTDROP_MAIL_FROM                = "LootDrop <${var.sender_email}>"
  }

  app_secrets = {
    SPRING_DATASOURCE_USERNAME = "${var.database_secret_arn}:username::"
    SPRING_DATASOURCE_PASSWORD = "${var.database_secret_arn}:password::"
    LOOTDROP_ENCRYPTION_KEY    = aws_secretsmanager_secret.encryption_key.arn
  }
}

# ---------- Secrets ----------

# The key that encrypts Discord webhook URLs in the database (AES-256). Made once, during the
# first apply, and written to Secrets Manager without passing through the Terraform state.
# Never change it: webhooks saved with the old key could no longer be read.
ephemeral "random_password" "encryption_key" {
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret" "encryption_key" {
  name                    = "${local.name}/encryption-key"
  description             = "LOOTDROP_ENCRYPTION_KEY: AES-256 key for secrets stored in the database."
  recovery_window_in_days = 7
}

resource "aws_secretsmanager_secret_version" "encryption_key" {
  secret_id                = aws_secretsmanager_secret.encryption_key.id
  secret_string_wo         = base64encode(ephemeral.random_password.encryption_key.result) # Base64 of 32 bytes
  secret_string_wo_version = 1
}

# Proves a request came through this environment's CloudFront distribution. CloudFront and the
# load balancer rule both need the value, so it is kept in the (encrypted) Terraform state.
resource "random_password" "origin_verify" {
  length  = 40
  special = false
}

# ---------- Network access ----------

resource "aws_security_group" "tasks" {
  name        = "${local.name}-tasks"
  description = "LootDrop ${var.environment} ECS tasks: reachable only from the load balancer."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "tasks_from_load_balancer" {
  security_group_id            = aws_security_group.tasks.id
  description                  = "HTTP from the load balancer"
  referenced_security_group_id = var.load_balancer_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}

resource "aws_vpc_security_group_egress_rule" "tasks_to_anywhere" {
  security_group_id = aws_security_group.tasks.id
  description       = "Steam, Epic, Discord, AWS APIs and the database"
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_vpc_security_group_ingress_rule" "database_from_tasks" {
  security_group_id            = var.database_security_group_id
  description                  = "PostgreSQL from LootDrop ${var.environment} tasks"
  referenced_security_group_id = aws_security_group.tasks.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

# ---------- Load balancer routing ----------

resource "aws_lb_target_group" "api" {
  name                 = "${local.name}-api"
  vpc_id               = var.vpc_id
  port                 = 8080
  protocol             = "HTTP"
  target_type          = "ip"
  deregistration_delay = 30 # seconds to finish in-flight requests before a task is stopped

  health_check {
    path                = "/api/actuator/health/readiness"
    matcher             = "200"
    interval            = 15
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }
}

resource "aws_lb_listener_rule" "api" {
  listener_arn = var.load_balancer_listener_arn
  priority     = var.listener_rule_priority

  condition {
    http_header {
      http_header_name = "X-Origin-Verify"
      values           = [random_password.origin_verify.result]
    }
  }

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.api.arn
  }
}

# ---------- Queues ----------

module "price_checks" {
  source = "../sqs"

  name = "${local.name}-price-checks"
  # A message is up to 50 games; refreshing their details goes one request at a time, two
  # seconds apart, so handling one can take a couple of minutes.
  visibility_timeout_seconds = 300
}

module "notifications" {
  source = "../sqs"

  name                       = "${local.name}-notifications"
  visibility_timeout_seconds = 60 # one email or Discord post, with a 10-second timeout
}

# ---------- Permissions ----------

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
    # Only ECS tasks in this account (guards against the "confused deputy" problem).
    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [data.aws_caller_identity.current.account_id]
    }
  }
}

# Used by ECS itself to start tasks: pull the image, read the secrets, write the logs.
resource "aws_iam_role" "execution" {
  name                 = "${local.name}-ecs-execution"
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
  permissions_boundary = local.task_boundary_arn
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

data "aws_iam_policy_document" "read_secrets" {
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.database_secret_arn, aws_secretsmanager_secret.encryption_key.arn]
  }
}

resource "aws_iam_role_policy" "execution_secrets" {
  name   = "read-secrets"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.read_secrets.json
}

# What the app itself may do. Both roles: send email and put metrics in this environment's
# namespace. The worker also reads and writes this environment's queues.
data "aws_iam_policy_document" "app" {
  statement {
    sid       = "SendAlertEmails"
    actions   = ["ses:SendEmail", "ses:SendRawEmail"]
    resources = var.ses_identity_arns
  }

  statement {
    sid       = "PutMetrics"
    actions   = ["cloudwatch:PutMetricData"]
    resources = ["*"] # PutMetricData has no resource ARNs; the condition limits it instead
    condition {
      test     = "StringEquals"
      variable = "cloudwatch:namespace"
      values   = ["LootDrop/${var.environment}"]
    }
  }
}

data "aws_iam_policy_document" "worker" {
  source_policy_documents = [data.aws_iam_policy_document.app.json]

  statement {
    sid = "UseQueues"
    actions = [
      "sqs:GetQueueUrl",
      "sqs:GetQueueAttributes",
      "sqs:SendMessage",
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:ChangeMessageVisibility",
    ]
    resources = [module.price_checks.arn, module.notifications.arn]
  }
}

resource "aws_iam_role" "api" {
  name                 = "${local.name}-api"
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
  permissions_boundary = local.task_boundary_arn
}

resource "aws_iam_role_policy" "api" {
  name   = "app"
  role   = aws_iam_role.api.id
  policy = data.aws_iam_policy_document.app.json
}

resource "aws_iam_role" "worker" {
  name                 = "${local.name}-worker"
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
  permissions_boundary = local.task_boundary_arn
}

resource "aws_iam_role_policy" "worker" {
  name   = "app"
  role   = aws_iam_role.worker.id
  policy = data.aws_iam_policy_document.worker.json
}

# ---------- The services ----------

resource "aws_ecs_cluster" "this" {
  name = local.name

  # Container Insights adds per-container metrics at extra cost; the service-level CPU and
  # memory that ECS reports for free are enough here.
  setting {
    name  = "containerInsights"
    value = "disabled"
  }
}

resource "aws_ecs_cluster_capacity_providers" "this" {
  cluster_name       = aws_ecs_cluster.this.name
  capacity_providers = ["FARGATE", "FARGATE_SPOT"]
}

module "api" {
  source     = "../ecs-service"
  depends_on = [aws_ecs_cluster_capacity_providers.this, aws_lb_listener_rule.api]

  name               = "${local.name}-api"
  region             = var.region
  image              = local.image
  cpu                = var.api_cpu
  memory             = var.api_memory
  environment        = merge(local.app_environment, { SPRING_PROFILES_ACTIVE = "api,aws" })
  secrets            = local.app_secrets
  execution_role_arn = aws_iam_role.execution.arn
  task_role_arn      = aws_iam_role.api.arn
  cluster_arn        = aws_ecs_cluster.this.arn
  desired_count      = var.api_desired_count
  capacity_provider  = var.api_capacity_provider
  subnet_ids         = var.task_subnet_ids
  security_group_ids = [aws_security_group.tasks.id]
  target_group_arn   = aws_lb_target_group.api.arn
}

module "worker" {
  source     = "../ecs-service"
  depends_on = [aws_ecs_cluster_capacity_providers.this]

  name               = "${local.name}-worker"
  region             = var.region
  image              = local.image
  cpu                = var.worker_cpu
  memory             = var.worker_memory
  environment        = merge(local.app_environment, { SPRING_PROFILES_ACTIVE = "worker,aws" })
  secrets            = local.app_secrets
  execution_role_arn = aws_iam_role.execution.arn
  task_role_arn      = aws_iam_role.worker.arn
  cluster_arn        = aws_ecs_cluster.this.arn
  desired_count      = var.worker_desired_count
  capacity_provider  = var.worker_capacity_provider
  subnet_ids         = var.task_subnet_ids
  security_group_ids = [aws_security_group.tasks.id]
}

# Not a service: the deploy pipeline starts it once per deploy to apply database migrations
# (see MigrateAndExit in the backend), and waits for it to exit before updating the services.
module "migrate" {
  source = "../ecs-service"

  name               = "${local.name}-migrate"
  region             = var.region
  image              = local.image
  cpu                = var.api_cpu
  memory             = var.api_memory
  environment        = merge(local.app_environment, { SPRING_PROFILES_ACTIVE = "migrate,aws" })
  secrets            = local.app_secrets
  execution_role_arn = aws_iam_role.execution.arn
  task_role_arn      = aws_iam_role.api.arn
  container_port     = null
  create_service     = false
}

# ---------- What people visit ----------

module "site" {
  source = "../cdn-site"

  name                   = local.name
  api_origin_domain_name = var.load_balancer_dns_name
  origin_verify_secret   = random_password.origin_verify.result
  domain_name            = var.domain_name
  certificate_arn        = var.certificate_arn
}

# ---------- Alarms and dashboard ----------

module "monitoring" {
  source = "../monitoring"

  environment              = var.environment
  region                   = var.region
  alarm_emails             = var.alarm_emails
  queue_names              = [module.price_checks.name, module.notifications.name]
  dead_letter_queue_names  = [module.price_checks.dead_letter_name, module.notifications.dead_letter_name]
  load_balancer_arn_suffix = var.load_balancer_arn_suffix
  target_group_arn_suffix  = aws_lb_target_group.api.arn_suffix
  cluster_name             = aws_ecs_cluster.this.name
  api_service_name         = module.api.service_name
  worker_service_name      = module.worker.service_name
  service_alarms_enabled   = var.service_alarms_enabled
}
