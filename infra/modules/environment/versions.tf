# Ephemeral resources and write-only arguments (passwords that never enter the state) need
# Terraform 1.11 and these provider versions or newer.
terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 6.75"
    }
    random = {
      source  = "hashicorp/random"
      version = ">= 3.7"
    }
  }
}
