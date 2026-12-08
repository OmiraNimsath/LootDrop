terraform {
  # 1.11 for write-only arguments, which keep the database password out of the state.
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.75"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.9"
    }
  }

  # State lives in S3, with S3's own lock file stopping two applies at once. The bucket comes
  # from `terraform init -backend-config="bucket=..."`, because a backend block can't read
  # variables (see infra/README.md).
  backend "s3" {
    key          = "shared/terraform.tfstate"
    region       = "ap-south-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project   = "LootDrop"
      Stack     = "shared"
      ManagedBy = "Terraform"
    }
  }
}
