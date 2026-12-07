variable "name" {
  description = "Identifier of the instance, and prefix of its parts."
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private subnets, in at least two availability zones (RDS requires two)."
  type        = list(string)
}

variable "engine_version" {
  description = "PostgreSQL major version; the same as local development and tests."
  type        = string
  default     = "18"
}

variable "instance_class" {
  description = "The smallest Graviton class is enough for a demo."
  type        = string
  default     = "db.t4g.micro"
}

variable "username" {
  description = "Master user name."
  type        = string
  default     = "lootdrop"
}

variable "password_version" {
  description = "Raise by one to make and set a new master password."
  type        = number
  default     = 1
}
