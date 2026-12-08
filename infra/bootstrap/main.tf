# Applied once, by a person, from their own computer (see infra/README.md). It creates what the
# pipeline needs before it can run Terraform itself:
#
# 1. The S3 bucket that holds every other stack's Terraform state.
# 2. GitHub as an OpenID Connect identity provider, so a workflow can prove to AWS which
#    repository, branch or environment it runs for, and get short-lived credentials. No AWS
#    access keys are stored anywhere.
# 3. Four roles the workflows can assume:
#    - plan:       read-only; for plans on pull requests and the nightly drift check.
#    - build:      pushes images to the registry, only from main.
#    - staging:    applies Terraform and deploys, only from the GitHub "staging" environment.
#    - production: the same, only from the GitHub "production" environment, which requires a
#                  reviewer's approval before any job using it starts.
#
# This stack keeps its own state in a local file (terraform.tfstate here, ignored by Git): it
# creates the bucket the others store theirs in.

terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.75"
    }
  }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project   = "LootDrop"
      Stack     = "bootstrap"
      ManagedBy = "Terraform"
    }
  }
}

data "aws_caller_identity" "current" {}

locals {
  account_id = data.aws_caller_identity.current.account_id
  github     = "token.actions.githubusercontent.com"
}

# ---------- Terraform state bucket ----------

resource "aws_s3_bucket" "state" {
  bucket = "lootdrop-tfstate-${local.account_id}"

  lifecycle {
    prevent_destroy = true # losing the state means Terraform forgets everything it created
  }
}

resource "aws_s3_bucket_versioning" "state" {
  bucket = aws_s3_bucket.state.id

  versioning_configuration {
    status = "Enabled" # every earlier state is kept, so a bad apply can be traced and undone
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "state" {
  bucket = aws_s3_bucket.state.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_public_access_block" "state" {
  bucket = aws_s3_bucket.state.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_lifecycle_configuration" "state" {
  bucket = aws_s3_bucket.state.id

  rule {
    id     = "forget-old-versions"
    status = "Enabled"
    filter {}

    noncurrent_version_expiration {
      noncurrent_days = 90
    }
  }
}

resource "aws_s3_bucket_policy" "state" {
  bucket = aws_s3_bucket.state.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "HttpsOnly"
      Effect    = "Deny"
      Principal = "*"
      Action    = "s3:*"
      Resource  = [aws_s3_bucket.state.arn, "${aws_s3_bucket.state.arn}/*"]
      Condition = { Bool = { "aws:SecureTransport" = "false" } }
    }]
  })
}

# ---------- GitHub Actions sign-in ----------

resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://${local.github}"
  client_id_list = ["sts.amazonaws.com"]
}

# Who may assume a role: a workflow in this repository whose token's subject matches. The subject
# is the repository (var.github_subject_prefix) followed by what the job is: a pull request, a
# branch, or a GitHub environment.
data "aws_iam_policy_document" "trust" {
  for_each = {
    plan = [
      "${var.github_subject_prefix}:pull_request",
      "${var.github_subject_prefix}:ref:refs/heads/develop", # the nightly drift check
    ]
    build      = ["${var.github_subject_prefix}:ref:refs/heads/main"] # the deploy workflow's build job
    staging    = ["${var.github_subject_prefix}:environment:staging"]
    production = ["${var.github_subject_prefix}:environment:production"]
  }

  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "${local.github}:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "${local.github}:sub"
      values   = each.value
    }
  }
}

# ---------- plan: read-only ----------

resource "aws_iam_role" "plan" {
  name                 = "lootdrop-github-plan"
  description          = "Terraform plans on pull requests and the nightly drift check. Read-only."
  assume_role_policy   = data.aws_iam_policy_document.trust["plan"].json
  max_session_duration = 3600
}

resource "aws_iam_role_policy_attachment" "plan_read_only" {
  role       = aws_iam_role.plan.name
  policy_arn = "arn:aws:iam::aws:policy/ReadOnlyAccess"
}

# Two things a plan needs beyond reading:
data "aws_iam_policy_document" "plan_extras" {
  # Terraform locks a stack's state while planning, by writing a small <state>.tflock file next
  # to it, so two runs can't work from the same state at once.
  statement {
    sid       = "StateLock"
    actions   = ["s3:PutObject", "s3:DeleteObject"]
    resources = ["${aws_s3_bucket.state.arn}/*.tflock"]
  }

  # Refreshing a Terraform-managed secret reads it (ReadOnlyAccess deliberately can't).
  statement {
    sid       = "ReadLootDropSecrets"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = ["arn:aws:secretsmanager:${var.region}:${local.account_id}:secret:lootdrop*"]
  }
}

resource "aws_iam_role_policy" "plan_extras" {
  name   = "terraform-plan-extras"
  role   = aws_iam_role.plan.id
  policy = data.aws_iam_policy_document.plan_extras.json
}

# ---------- build: push images ----------
#
# The deploy workflow builds the image once, on main, and pushes it to the registry; the
# environments' jobs then deploy that same image. Pushing is all this role can do.

resource "aws_iam_role" "build" {
  name                 = "lootdrop-github-build"
  description          = "Pushes LootDrop images to ECR from the deploy workflow on main."
  assume_role_policy   = data.aws_iam_policy_document.trust["build"].json
  max_session_duration = 3600
}

data "aws_iam_policy_document" "build" {
  statement {
    sid       = "SignInToTheRegistry"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"] # not tied to a repository
  }

  statement {
    sid = "PushToLootDropsRepository"
    actions = [
      "ecr:BatchCheckLayerAvailability", "ecr:InitiateLayerUpload", "ecr:UploadLayerPart",
      "ecr:CompleteLayerUpload", "ecr:PutImage", "ecr:BatchGetImage", "ecr:DescribeImages",
    ]
    resources = ["arn:aws:ecr:${var.region}:${local.account_id}:repository/lootdrop"]
  }
}

resource "aws_iam_role_policy" "build" {
  name   = "push-images"
  role   = aws_iam_role.build.id
  policy = data.aws_iam_policy_document.build.json
}

# ---------- The most an environment's ECS tasks may ever do ----------
#
# A permissions boundary is a ceiling: a role's effective permissions are what its own policies
# allow AND what the boundary allows. Every role Terraform creates for an environment must carry
# that environment's boundary (modules/environment), so a mistake or a malicious change in a
# task role's policy can't reach beyond LootDrop's needs, or into the other environment.

data "aws_iam_policy_document" "task_boundary" {
  for_each = toset(["staging", "production"])

  statement {
    sid = "OwnQueues"
    actions = [
      "sqs:GetQueueUrl", "sqs:GetQueueAttributes", "sqs:SendMessage", "sqs:ReceiveMessage",
      "sqs:DeleteMessage", "sqs:ChangeMessageVisibility",
    ]
    resources = ["arn:aws:sqs:${var.region}:${local.account_id}:lootdrop-${each.key}-*"]
  }

  statement {
    sid       = "SendEmail"
    actions   = ["ses:SendEmail", "ses:SendRawEmail"]
    resources = ["*"]
  }

  statement {
    sid       = "OwnMetrics"
    actions   = ["cloudwatch:PutMetricData"]
    resources = ["*"]
    condition {
      test     = "StringEquals"
      variable = "cloudwatch:namespace"
      values   = ["LootDrop/${each.key}"]
    }
  }

  # The database's master secret (shared: one instance, one user) and the environment's own.
  statement {
    sid     = "ReadOwnSecrets"
    actions = ["secretsmanager:GetSecretValue"]
    resources = [
      "arn:aws:secretsmanager:${var.region}:${local.account_id}:secret:lootdrop/*",
      "arn:aws:secretsmanager:${var.region}:${local.account_id}:secret:lootdrop-${each.key}/*",
    ]
  }

  # What ECS needs to start a task: pull the image and write its logs.
  statement {
    sid = "StartTasks"
    actions = [
      "ecr:GetAuthorizationToken", "ecr:BatchCheckLayerAvailability", "ecr:GetDownloadUrlForLayer",
      "ecr:BatchGetImage", "logs:CreateLogStream", "logs:PutLogEvents",
    ]
    resources = ["*"]
  }
}

resource "aws_iam_policy" "task_boundary" {
  for_each = data.aws_iam_policy_document.task_boundary

  # modules/environment refers to it by this name.
  name        = "lootdrop-${each.key}-task-boundary"
  description = "The most LootDrop ${each.key}'s ECS tasks may do, whatever their own policies say."
  policy      = each.value.json
}

# ---------- staging and production: apply and deploy ----------
#
# Terraform creates and changes almost anything in the services LootDrop uses, so the policy
# allows those services broadly. The limits:
# - no other AWS services;
# - IAM only for the environment's own roles (lootdrop-staging-* or lootdrop-production-*), so
#   neither role can give itself more access, or touch the roles defined here;
# - production's real protection is the required reviewer on its GitHub environment: this role
#   can only be assumed by a job that reviewer has approved.
# The staging role also applies the shared stack (network, load balancer, database, registry),
# whose plan is reviewed on the pull request (see docs/adr).

data "aws_iam_policy_document" "deploy" {
  for_each = toset(["staging", "production"])

  statement {
    sid = "LootDropServices"
    actions = [
      "acm:Describe*", "acm:List*", "acm:GetCertificate",
      "budgets:*",
      "cloudfront:*",
      "cloudwatch:*",
      "ec2:*",
      "ecr:*",
      "ecs:*",
      "elasticloadbalancing:*",
      "logs:*",
      "rds:*",
      "s3:*",
      "secretsmanager:*",
      "ses:*",
      "sns:*",
      "sqs:*",
      "sts:GetCallerIdentity",
      "kms:DescribeKey", "kms:CreateGrant", "kms:ListAliases",
    ]
    resources = ["*"]
  }

  statement {
    sid = "ReadAndTagOwnRoles"
    actions = [
      "iam:GetRole", "iam:DeleteRole", "iam:UpdateRole", "iam:UpdateAssumeRolePolicy",
      "iam:TagRole", "iam:UntagRole", "iam:ListRoleTags",
      "iam:GetRolePolicy", "iam:ListRolePolicies", "iam:ListAttachedRolePolicies",
      "iam:ListInstanceProfilesForRole",
    ]
    resources = ["arn:aws:iam::${local.account_id}:role/lootdrop-${each.key}-*"]
  }

  # Creating a role or changing what it may do is only allowed for roles that carry the
  # environment's permissions boundary (below). So even a role given a wide policy can do no
  # more than the boundary allows, and this role can't use one to give itself more access.
  statement {
    sid = "ChangeOwnRolesWithinTheBoundary"
    actions = [
      "iam:CreateRole", "iam:PutRolePermissionsBoundary",
      "iam:PutRolePolicy", "iam:DeleteRolePolicy", "iam:AttachRolePolicy", "iam:DetachRolePolicy",
    ]
    resources = ["arn:aws:iam::${local.account_id}:role/lootdrop-${each.key}-*"]
    condition {
      test     = "StringEquals"
      variable = "iam:PermissionsBoundary"
      values   = [aws_iam_policy.task_boundary[each.key].arn]
    }
  }

  statement {
    sid       = "NeverRemoveTheBoundary"
    effect    = "Deny"
    actions   = ["iam:DeleteRolePermissionsBoundary"]
    resources = ["*"]
  }

  statement {
    sid       = "ReadTheBoundary"
    actions   = ["iam:GetPolicy", "iam:GetPolicyVersion"]
    resources = [aws_iam_policy.task_boundary[each.key].arn]
  }

  statement {
    sid       = "HandOwnRolesToEcsTasks"
    actions   = ["iam:PassRole"]
    resources = ["arn:aws:iam::${local.account_id}:role/lootdrop-${each.key}-*"]
    condition {
      test     = "StringEquals"
      variable = "iam:PassedToService"
      values   = ["ecs-tasks.amazonaws.com"]
    }
  }

  statement {
    sid       = "ReadAwsManagedPolicies"
    actions   = ["iam:GetPolicy", "iam:GetPolicyVersion"]
    resources = ["arn:aws:iam::aws:policy/*"]
  }

  # The first ECS service, load balancer and database each need AWS's own role for that service.
  statement {
    sid       = "FirstTimeServiceRoles"
    actions   = ["iam:CreateServiceLinkedRole"]
    resources = ["*"]
    condition {
      test     = "StringEquals"
      variable = "iam:AWSServiceName"
      values   = ["ecs.amazonaws.com", "elasticloadbalancing.amazonaws.com", "rds.amazonaws.com"]
    }
  }

  # The state bucket itself is managed here; the pipeline only reads and writes state files in it.
  statement {
    sid    = "KeepTheStateBucket"
    effect = "Deny"
    actions = [
      "s3:DeleteBucket", "s3:PutBucketPolicy", "s3:DeleteBucketPolicy",
      "s3:PutBucketVersioning", "s3:PutLifecycleConfiguration", "s3:PutBucketPublicAccessBlock",
    ]
    resources = [aws_s3_bucket.state.arn]
  }
}

resource "aws_iam_policy" "deploy" {
  for_each = data.aws_iam_policy_document.deploy

  name        = "lootdrop-github-${each.key}"
  description = "Terraform apply and app deploys for LootDrop ${each.key}, from GitHub Actions."
  policy      = each.value.json
}

resource "aws_iam_role" "deploy" {
  for_each = toset(["staging", "production"])

  name                 = "lootdrop-github-${each.key}"
  description          = "Terraform apply and deploys for LootDrop ${each.key}, from its GitHub environment."
  assume_role_policy   = data.aws_iam_policy_document.trust[each.key].json
  max_session_duration = 3600
}

resource "aws_iam_role_policy_attachment" "deploy" {
  for_each = aws_iam_role.deploy

  role       = each.value.name
  policy_arn = aws_iam_policy.deploy[each.key].arn
}
