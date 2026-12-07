variable "environment" {
  description = "staging or production."
  type        = string
}

variable "region" {
  type = string
}

variable "alarm_emails" {
  description = "Who gets alarm emails. Each address must confirm the subscription once."
  type        = list(string)
}

variable "queue_names" {
  type = list(string)
}

variable "dead_letter_queue_names" {
  type = list(string)
}

variable "load_balancer_arn_suffix" {
  description = "The load balancer's id as CloudWatch names it (app/<name>/<id>)."
  type        = string
}

variable "target_group_arn_suffix" {
  description = "The API target group's id as CloudWatch names it (targetgroup/<name>/<id>)."
  type        = string
}

variable "cluster_name" {
  type = string
}

variable "api_service_name" {
  type = string
}

variable "worker_service_name" {
  type = string
}

variable "service_alarms_enabled" {
  description = "Alarm when the API or worker isn't running. Off for an environment that is scaled to zero on purpose."
  type        = bool
  default     = true
}
