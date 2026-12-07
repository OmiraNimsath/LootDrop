variable "name" {
  type    = string
  default = "lootdrop-monthly"
}

variable "limit_usd" {
  description = "The monthly budget; warnings at 100% of it, actual or forecast."
  type        = number
  default     = 25
}

variable "warning_usd" {
  description = "An earlier warning, in dollars actually spent this month."
  type        = number
  default     = 10
}

variable "emails" {
  description = "Who gets the warnings."
  type        = list(string)

  validation {
    condition     = length(var.emails) > 0
    error_message = "Give at least one email address for budget warnings."
  }
}
