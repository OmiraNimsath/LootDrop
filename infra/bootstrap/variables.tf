variable "region" {
  type    = string
  default = "ap-south-1"
}

variable "github_repository" {
  description = "owner/name of the GitHub repository whose workflows may use the roles."
  type        = string
  default     = "lootdrop-org/LootDrop"
}
