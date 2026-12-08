variable "domain_name" {
  description = "The domain to send from, or null to verify a single sender address instead."
  type        = string
  default     = null
}

variable "sender_email" {
  description = "The From address, such as alerts@lootdrop.example.com. Must be on domain_name when one is set."
  type        = string

  validation {
    condition     = can(regex("^[^@\\s]+@[^@\\s]+$", var.sender_email))
    error_message = "sender_email must be an email address."
  }
}

variable "verified_recipients" {
  description = "Addresses allowed to receive email while SES is in the sandbox. Each gets a verification email."
  type        = list(string)
  default     = []
}
