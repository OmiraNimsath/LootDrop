# One container from the LootDrop image, as an ECS task definition, and optionally a service that
# keeps desired_count copies of it running. The API, the worker and the one-off migration all use
# this module: same image, different Spring profiles (SPRING_PROFILES_ACTIVE in environment).
#
# Terraform creates the first task definition. After that the deploy pipeline registers a new
# revision with each new image and points the service at it, so Terraform ignores which revision
# the service runs (lifecycle below). A Terraform change to the task definition, such as a new
# environment variable, takes effect at the next deploy, which starts from the newest revision.

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${var.name}"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_task_definition" "this" {
  family                   = var.name
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.cpu
  memory                   = var.memory
  execution_role_arn       = var.execution_role_arn # used by ECS itself: pull the image, read secrets, write logs
  task_role_arn            = var.task_role_arn      # used by the app: SQS, SES, CloudWatch metrics

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "ARM64" # Graviton: about 20% cheaper than x86 for the same size
  }

  container_definitions = jsonencode([{
    name      = "app"
    image     = var.image
    essential = true

    portMappings = var.container_port == null ? [] : [{ containerPort = var.container_port, protocol = "tcp" }]

    environment = [for name, value in var.environment : { name = name, value = value }]
    # Read from Secrets Manager when the task starts; never visible in the task definition.
    secrets = [for name, value_from in var.secrets : { name = name, valueFrom = value_from }]

    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.this.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "app"
      }
    }

    # Spring Boot finishes in-flight requests and queue messages before exiting (graceful shutdown).
    stopTimeout = 60
  }])
}

resource "aws_ecs_service" "this" {
  count = var.create_service ? 1 : 0

  name            = var.name
  cluster         = var.cluster_arn
  task_definition = aws_ecs_task_definition.this.arn
  desired_count   = var.desired_count

  capacity_provider_strategy {
    capacity_provider = var.capacity_provider
    weight            = 1
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = true # no NAT gateway: the public IP is how tasks reach the internet
  }

  dynamic "load_balancer" {
    for_each = var.target_group_arn == null ? [] : [var.target_group_arn]
    content {
      target_group_arn = load_balancer.value
      container_name   = "app"
      container_port   = var.container_port
    }
  }

  # Spring Boot needs a while to start on a small task; don't count it unhealthy meanwhile.
  health_check_grace_period_seconds = var.target_group_arn == null ? null : 180

  # Start new tasks before stopping old ones, and if the new ones keep failing, go back to the
  # last version that worked.
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  propagate_tags = "SERVICE"

  lifecycle {
    ignore_changes = [task_definition] # owned by the deploy pipeline after the first apply
  }
}
