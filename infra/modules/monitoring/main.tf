# Alarms that email a person when something needs a look, and a dashboard for one environment.
#
# LootDrop's own metrics come from the app through Micrometer (see CloudWatchMetricsConfig), in
# the namespace LootDrop/<environment>. Micrometer names a counter's value <name>.count and a
# timer's average <name>.avg, in milliseconds.

locals {
  namespace = "LootDrop/${var.environment}"
  prefix    = "lootdrop-${var.environment}"
  actions   = [aws_sns_topic.alarms.arn]
}

resource "aws_sns_topic" "alarms" {
  name = "${local.prefix}-alarms"
}

# AWS sends a confirmation email first; alarms reach the address once the link in it is clicked.
resource "aws_sns_topic_subscription" "email" {
  for_each = toset(var.alarm_emails)

  topic_arn = aws_sns_topic.alarms.arn
  protocol  = "email"
  endpoint  = each.value
}

# ---------- A message gave up: something is broken, not just slow ----------

resource "aws_cloudwatch_metric_alarm" "dead_letters" {
  for_each = toset(var.dead_letter_queue_names)

  alarm_name          = "${each.value}-has-messages"
  alarm_description   = "A message failed every retry and moved to ${each.value}. Read it, fix the cause, then redrive it (docs/runbook.md)."
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateNumberOfMessagesVisible"
  dimensions          = { QueueName = each.value }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 0
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  ok_actions          = local.actions
}

# ---------- Price checks keep failing: Steam is down or blocking us ----------

resource "aws_cloudwatch_metric_alarm" "check_failures" {
  alarm_name          = "${local.prefix}-price-check-failures"
  alarm_description   = "More than half of price checks failed for 15 minutes. Steam may be down, or limiting LootDrop's requests (docs/runbook.md)."
  evaluation_periods  = 3
  comparison_operator = "GreaterThanThreshold"
  threshold           = 50
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  ok_actions          = local.actions

  metric_query {
    id          = "failure_percent"
    expression  = "IF(checks > 0, 100 * failures / checks, 0)"
    label       = "Failed price checks (%)"
    return_data = true
  }

  metric_query {
    id = "failures"
    metric {
      namespace   = local.namespace
      metric_name = "lootdrop.check.failures.count"
      stat        = "Sum"
      period      = 300
    }
  }

  metric_query {
    id = "checks"
    metric {
      namespace   = local.namespace
      metric_name = "lootdrop.checks.count"
      stat        = "Sum"
      period      = 300
    }
  }
}

# ---------- The API answers with server errors ----------

resource "aws_cloudwatch_metric_alarm" "api_5xx" {
  alarm_name          = "${local.prefix}-api-5xx"
  alarm_description   = "The API answered with more than 5 server errors in 5 minutes. Look for errors in its logs (docs/runbook.md)."
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HTTPCode_Target_5XX_Count"
  dimensions          = { LoadBalancer = var.load_balancer_arn_suffix, TargetGroup = var.target_group_arn_suffix }
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 5
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  ok_actions          = local.actions
}

# ---------- A service isn't running healthily ----------
# Off in staging, which is usually scaled to zero on purpose.

resource "aws_cloudwatch_metric_alarm" "api_unhealthy" {
  count = var.service_alarms_enabled ? 1 : 0

  alarm_name          = "${local.prefix}-api-no-healthy-task"
  alarm_description   = "No API task has passed the load balancer's health check for 5 minutes, so LootDrop's API is down (docs/runbook.md)."
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HealthyHostCount"
  dimensions          = { LoadBalancer = var.load_balancer_arn_suffix, TargetGroup = var.target_group_arn_suffix }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 5
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = local.actions
  ok_actions          = local.actions
}

resource "aws_cloudwatch_metric_alarm" "worker_not_running" {
  count = var.service_alarms_enabled ? 1 : 0

  alarm_name        = "${local.prefix}-worker-not-running"
  alarm_description = "No worker task has run for 10 minutes, so prices aren't checked and alerts aren't sent (docs/runbook.md)."
  namespace         = "AWS/ECS"
  # A running task reports its CPU every minute, so no reports means no running task.
  metric_name         = "CPUUtilization"
  dimensions          = { ClusterName = var.cluster_name, ServiceName = var.worker_service_name }
  statistic           = "SampleCount"
  period              = 300
  evaluation_periods  = 2
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = local.actions
  ok_actions          = local.actions
}

# ---------- The dashboard ----------

resource "aws_cloudwatch_dashboard" "this" {
  dashboard_name = local.prefix

  dashboard_body = jsonencode({
    widgets = [
      {
        type = "metric", x = 0, y = 0, width = 12, height = 6
        properties = {
          title  = "Price checks per 5 minutes"
          region = var.region
          stat   = "Sum"
          period = 300
          metrics = [
            [local.namespace, "lootdrop.checks.count", { label = "Checks" }],
            [local.namespace, "lootdrop.check.failures.count", { label = "Failed", color = "#d62728" }],
          ]
        }
      },
      {
        type = "metric", x = 12, y = 0, width = 12, height = 6
        properties = {
          title  = "Alerts per hour"
          region = var.region
          stat   = "Sum"
          period = 3600
          metrics = [
            [local.namespace, "lootdrop.alerts.sent.count", "channel", "EMAIL", { label = "Email sent" }],
            [local.namespace, "lootdrop.alerts.sent.count", "channel", "DISCORD", { label = "Discord sent" }],
            [local.namespace, "lootdrop.alerts.failed.count", "channel", "EMAIL", { label = "Email given up", color = "#d62728" }],
            [local.namespace, "lootdrop.alerts.failed.count", "channel", "DISCORD", { label = "Discord given up", color = "#ff7f0e" }],
          ]
        }
      },
      {
        type = "metric", x = 0, y = 6, width = 12, height = 6
        properties = {
          title  = "Steam response time (ms)"
          region = var.region
          period = 300
          metrics = [
            [local.namespace, "lootdrop.steam.requests.avg", { stat = "Average", label = "Average" }],
            [local.namespace, "lootdrop.steam.requests.max", { stat = "Maximum", label = "Slowest" }],
          ]
        }
      },
      {
        type = "metric", x = 12, y = 6, width = 12, height = 6
        properties = {
          title  = "API requests and errors"
          region = var.region
          stat   = "Sum"
          period = 300
          metrics = [
            ["AWS/ApplicationELB", "RequestCount", "LoadBalancer", var.load_balancer_arn_suffix, "TargetGroup", var.target_group_arn_suffix, { label = "Requests" }],
            ["AWS/ApplicationELB", "HTTPCode_Target_5XX_Count", "LoadBalancer", var.load_balancer_arn_suffix, "TargetGroup", var.target_group_arn_suffix, { label = "5xx", color = "#d62728" }],
            ["AWS/ApplicationELB", "HTTPCode_Target_4XX_Count", "LoadBalancer", var.load_balancer_arn_suffix, "TargetGroup", var.target_group_arn_suffix, { label = "4xx" }],
          ]
        }
      },
      {
        type = "metric", x = 0, y = 12, width = 12, height = 6
        properties = {
          title  = "CPU and memory (%)"
          region = var.region
          stat   = "Average"
          period = 300
          metrics = [
            ["AWS/ECS", "CPUUtilization", "ClusterName", var.cluster_name, "ServiceName", var.api_service_name, { label = "API CPU" }],
            ["AWS/ECS", "MemoryUtilization", "ClusterName", var.cluster_name, "ServiceName", var.api_service_name, { label = "API memory" }],
            ["AWS/ECS", "CPUUtilization", "ClusterName", var.cluster_name, "ServiceName", var.worker_service_name, { label = "Worker CPU" }],
            ["AWS/ECS", "MemoryUtilization", "ClusterName", var.cluster_name, "ServiceName", var.worker_service_name, { label = "Worker memory" }],
          ]
        }
      },
      {
        type = "metric", x = 12, y = 12, width = 12, height = 6
        properties = {
          title   = "Messages waiting"
          region  = var.region
          stat    = "Maximum"
          period  = 300
          metrics = [for queue in concat(var.queue_names, var.dead_letter_queue_names) : ["AWS/SQS", "ApproximateNumberOfMessagesVisible", "QueueName", queue, { label = queue }]]
        }
      },
    ]
  })
}
