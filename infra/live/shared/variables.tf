# Personal values (email addresses) are not committed. The pipeline passes them as TF_VAR_*
# environment variables from GitHub; locally, put them in a terraform.tfvars file, which Git
# ignores (see infra/README.md).

variable "region" {
  type    = string
  default = "ap-south-1"
}

variable "domain_name" {
  description = "LootDrop's domain, or null until there is one. With it, email is sent from the domain."
  type        = string
  default     = null
}

variable "sender_email" {
  description = "The From address of alert emails."
  type        = string
}

variable "ses_verified_recipients" {
  description = "Addresses that may receive alert emails while SES is in the sandbox."
  type        = list(string)
  default     = []
}

variable "budget_emails" {
  description = "Who is warned when the monthly bill passes US$10 and US$25."
  type        = list(string)
}
