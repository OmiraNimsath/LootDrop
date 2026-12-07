variable "environment" {
  description = "staging or production."
  type        = string

  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}

variable "region" {
  type = string
}

# ---------- From the shared stack ----------

variable "vpc_id" {
  type = string
}

variable "task_subnet_ids" {
  description = "Public subnets for the ECS tasks (no NAT gateway; see the network module)."
  type        = list(string)
}

variable "load_balancer_security_group_id" {
  type = string
}

variable "load_balancer_listener_arn" {
  type = string
}

variable "load_balancer_dns_name" {
  type = string
}

variable "load_balancer_arn_suffix" {
  type = string
}

variable "database_address" {
  type = string
}

variable "database_port" {
  type = number
}

variable "database_name" {
  type = string
}

variable "database_secret_arn" {
  description = "Secrets Manager secret with the database username and password."
  type        = string
}

variable "database_security_group_id" {
  type = string
}

variable "ecr_repository_url" {
  type = string
}

variable "ses_identity_arns" {
  type = list(string)
}

variable "sender_email" {
  description = "The From address of alert emails, verified in SES."
  type        = string
}

# ---------- This environment's settings ----------

variable "initial_image_tag" {
  description = "Image tag for the first task definitions only. Deploys set the image after that."
  type        = string
  default     = "initial"
}

variable "listener_rule_priority" {
  description = "Unique per environment on the shared load balancer listener."
  type        = number
}

variable "api_cpu" {
  type    = number
  default = 256
}

variable "api_memory" {
  description = "MiB. Spring Boot with Hibernate needs more than 512."
  type        = number
  default     = 1024
}

variable "worker_cpu" {
  type    = number
  default = 256
}

variable "worker_memory" {
  type    = number
  default = 1024
}

variable "api_desired_count" {
  type    = number
  default = 1
}

variable "worker_desired_count" {
  description = "Keep at 0 or 1: ShedLock lets several workers share the jobs, but one is plenty."
  type        = number
  default     = 1
}

variable "api_capacity_provider" {
  description = "FARGATE or FARGATE_SPOT. Spot is ~70% cheaper but a stopped API task means a short outage."
  type        = string
  default     = "FARGATE"
}

variable "worker_capacity_provider" {
  description = "Spot suits the worker: a stopped task's messages simply come back for the next one."
  type        = string
  default     = "FARGATE_SPOT"
}

variable "domain_name" {
  description = "Custom domain for this environment, or null for the cloudfront.net address."
  type        = string
  default     = null
}

variable "certificate_arn" {
  description = "ACM certificate in us-east-1 for domain_name."
  type        = string
  default     = null
}

variable "alarm_emails" {
  type = list(string)
}

variable "service_alarms_enabled" {
  description = "Alarm when the API or worker isn't running; off where the services are scaled to zero."
  type        = bool
  default     = true
}
