# Personal values (email addresses) are not committed. The pipeline passes them as TF_VAR_*
# environment variables from the GitHub environment; locally, use a terraform.tfvars file,
# which Git ignores (see infra/README.md).

variable "region" {
  type    = string
  default = "ap-south-1"
}

variable "state_bucket" {
  description = "The Terraform state bucket, to read the shared stack's outputs."
  type        = string
}

variable "api_desired_count" {
  description = "API tasks to run."
  type        = number
  default     = 1
}

variable "worker_desired_count" {
  type    = number
  default = 1
}

variable "domain_name" {
  description = "For example lootdrop.example.com, or null for the cloudfront.net address."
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
