variable "region" {
  type    = string
  default = "ap-south-1"
}

variable "github_subject_prefix" {
  description = <<-EOT
    How GitHub names the repository whose workflows may use the roles, at the start of the
    subject ("sub") of its OpenID Connect tokens. This repository uses GitHub's immutable format,
    repo:<owner>@<owner id>/<name>@<repository id>. The numeric IDs never change, so a deleted
    and recreated organization or repository with the same name can't use the roles. Check it
    with: gh api repos/<owner>/<name>/actions/oidc/customization/sub (sub_claim_prefix).
  EOT
  type        = string
  default     = "repo:lootdrop-org@365236476/LootDrop@1484808396"
}
