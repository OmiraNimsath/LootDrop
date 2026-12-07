variable "name" {
  description = "Name for the VPC and the prefix of its parts."
  type        = string
}

variable "cidr_block" {
  description = "The VPC's address range. Subnets are /24 blocks inside it."
  type        = string
  default     = "10.40.0.0/16"
}
