variable "name" {
  description = "Task definition family and service name, such as lootdrop-staging-api."
  type        = string
}

variable "region" {
  type = string
}

variable "image" {
  description = "The image for the first task definition. Later images come from the deploy pipeline."
  type        = string
}

variable "cpu" {
  description = "CPU units: 256 is a quarter of a vCPU."
  type        = number
  default     = 256
}

variable "memory" {
  description = "Memory in MiB. The JVM uses up to 75% of it for its heap (see the Dockerfile)."
  type        = number
  default     = 512
}

variable "environment" {
  description = "Plain environment variables for the container."
  type        = map(string)
  default     = {}
}

variable "secrets" {
  description = "Environment variables read from Secrets Manager: name => secret ARN, or ARN:json-key:: for one key of a JSON secret."
  type        = map(string)
  default     = {}
}

variable "container_port" {
  description = "The port the app listens on, or null for none."
  type        = number
  default     = 8080
}

variable "execution_role_arn" {
  type = string
}

variable "task_role_arn" {
  type = string
}

variable "log_retention_days" {
  type    = number
  default = 14
}

variable "create_service" {
  description = "false for a task that is only started on demand, like the database migration."
  type        = bool
  default     = true
}

variable "cluster_arn" {
  type    = string
  default = null
}

variable "desired_count" {
  description = "How many copies to keep running. 0 stops the service without deleting it."
  type        = number
  default     = 1
}

variable "capacity_provider" {
  description = "FARGATE, or FARGATE_SPOT: about 70% cheaper, but AWS may stop a task at two minutes' notice."
  type        = string
  default     = "FARGATE"

  validation {
    condition     = contains(["FARGATE", "FARGATE_SPOT"], var.capacity_provider)
    error_message = "capacity_provider must be FARGATE or FARGATE_SPOT."
  }
}

variable "subnet_ids" {
  type    = list(string)
  default = []
}

variable "security_group_ids" {
  type    = list(string)
  default = []
}

variable "target_group_arn" {
  description = "The load balancer target group to register tasks with, or null."
  type        = string
  default     = null
}
