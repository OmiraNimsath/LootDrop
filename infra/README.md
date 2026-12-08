# LootDrop on AWS

Terraform for everything LootDrop runs on in AWS (region `ap-south-1`, Mumbai), and how to set
it up the first time. After that, GitHub Actions plans and applies every change: nobody runs
Terraform against staging or production from their own computer.

## What's here

```
infra/
  bootstrap/          Applied once, by a person: the Terraform state bucket, GitHub's sign-in
                      to AWS (OpenID Connect) and the roles the workflows use.
  live/shared/        What both environments share: network, load balancer, database
                      instance, image registry, email sending, monthly budget.
  live/staging/       One environment: ECS services, queues, CloudFront and S3 for the
  live/production/    web app, secrets, alarms and a dashboard. Both use modules/environment.
  modules/            The building blocks: network, ecr, rds, sqs, ecs-service, cdn-site,
                      ses, monitoring, budgets, environment.
```

How a request travels:

```
browser ──HTTPS──▶ CloudFront ──┬── /api/* ──HTTP + secret header──▶ load balancer ──▶ API tasks (ECS)
                                └── everything else ──▶ S3 (the built web app)
API and worker tasks ──▶ PostgreSQL (RDS, private subnets), SQS, SES, Steam, Epic, Discord
```

The choices behind this layout (no NAT gateway, one load balancer and one database instance for
both environments, the CloudFront-to-load-balancer hop) are explained in [docs/adr](../docs/adr).

## What it costs

Roughly US$70–85 a month with both environments running, about US$15 less with staging scaled
to zero. The load balancer, the database and public IPv4 addresses are most of it. See the
[README](../README.md#costs) for the breakdown, and [docs/runbook.md](../docs/runbook.md) for
scaling staging to zero and tearing everything down.

AWS Budgets emails you when the month's bill passes US$10 and US$25 (`modules/budgets`).

## First-time setup

### Before you start

- An AWS account, and the AWS CLI signed in on your computer as someone allowed to create IAM
  roles and S3 buckets (for example `aws configure sso`, or an administrator's access keys).
  Check with `aws sts get-caller-identity`.
- Terraform 1.11 or newer (`terraform version`).
- Admin rights on the GitHub repository.

### 1. Bootstrap (once, from your computer)

```sh
cd infra/bootstrap
terraform init
terraform apply
```

It creates the state bucket `lootdrop-tfstate-<account number>`, GitHub as an identity provider,
and four roles:

| Role | Used by | Can |
| --- | --- | --- |
| `lootdrop-github-plan` | pull requests, the nightly drift check | read everything, change nothing |
| `lootdrop-github-build` | the deploy workflow's build job, on `main` | push images to the LootDrop registry |
| `lootdrop-github-staging` | jobs in the GitHub environment `staging` | apply and deploy staging and shared |
| `lootdrop-github-production` | jobs in the GitHub environment `production`, after approval | apply and deploy production |

Each role trusts only workflows of this repository, and the staging and production roles only
jobs that run in their GitHub environment. No AWS keys are stored in GitHub: each job gets
credentials valid for at most an hour.

It also creates a **permissions boundary** per environment (`lootdrop-<env>-task-boundary`): a
ceiling on what that environment's ECS tasks may ever do (their own queues and secrets, sending
email, their own metrics namespace, pulling the image, writing logs). The deploy roles can only
create or change roles that carry it, and can't remove it. So neither a mistake in a task role's
policy nor a compromised pipeline run can turn a task role into an administrator, or reach the
other environment.

The bootstrap stack's own state stays in `infra/bootstrap/terraform.tfstate` on your computer
(Git ignores it). Keep it: it's how you change or remove these roles later.

### 2. Connect GitHub

In the repository's **Settings → Secrets and variables → Actions**:

**Variables** (the values `terraform output` printed at the end of step 1):

| Variable | Value |
| --- | --- |
| `TF_STATE_BUCKET` | output `TF_STATE_BUCKET` |
| `AWS_PLAN_ROLE_ARN` | output `AWS_PLAN_ROLE_ARN` |
| `AWS_BUILD_ROLE_ARN` | output `AWS_BUILD_ROLE_ARN` |
| `AWS_STAGING_ROLE_ARN` | output `AWS_STAGING_ROLE_ARN` |
| `AWS_PRODUCTION_ROLE_ARN` | output `AWS_PRODUCTION_ROLE_ARN` |

**Secret:**

| Secret | Value |
| --- | --- |
| `OWNER_EMAIL` | Your email address. Alerts are sent from it until there is a domain, and budget and alarm emails go to it. A secret so it never shows in the (public) logs. |

**Optional variables**, all of which can be added later:

| Variable | Meaning |
| --- | --- |
| `PRODUCTION_DOMAIN`, `PRODUCTION_CERTIFICATE_ARN` | See "Adding a domain" below. |
| `STAGING_DOMAIN`, `STAGING_CERTIFICATE_ARN` | The same for staging. |
| `STAGING_DESIRED_COUNT` | `0` stops staging's API and worker to save money; `1` (or unset) runs them. |

In **Settings → Environments**, create two environments:

- `staging`: under **Deployment branches and tags**, choose **Selected branches and tags** and add
  `main`. No reviewer: staging deploys by itself, but only from `main`.
- `production`: under **Required reviewers**, add yourself. Under **Deployment branches and
  tags**, choose **Selected branches and tags** and add `main`. Every production apply and
  deploy then waits for your approval, and only `main` can deploy there.

### 3. The first release

Merge a release into `main` (see the Git Flow section in the [README](../README.md)). Two
workflows start:

1. **Infrastructure** applies `shared` (about 15 minutes, mostly the database), then `staging`,
   then waits for your approval and applies `production`.
2. **Deploy** builds the image, waits for those applies, then deploys staging, smoke-tests it,
   and waits for your approval to deploy production.

Until the first deploy, the new ECS services keep trying to start an image that doesn't exist
yet. That's expected and costs nothing.

AWS then sends some emails to `OWNER_EMAIL`. Click the link in each:

- **Amazon Web Services – Email Address Verification Request**: lets SES send alerts from (and
  to) your address. Without it, no alert email is sent.
- **AWS Notification – Subscription Confirmation**, twice (staging and production alarms).

SES starts in the sandbox: it only delivers to verified addresses, at most 200 emails a day.
That's enough for a demo; to let anyone sign up and get email, request production access
(docs/runbook.md).

## Changing the infrastructure

1. Change the Terraform on a feature branch, and open a pull request into `develop`.
2. The **Infrastructure** workflow checks formatting (`terraform fmt`), validates, runs
   `tflint`, and posts the plan of each stack as a comment. Read the plans: they say exactly
   what will be created, changed or destroyed.
3. Nothing is applied until the change is released to `main`.

To check your work before pushing:

```sh
cd infra
terraform fmt -recursive
terraform -chdir=live/staging init -backend=false && terraform -chdir=live/staging validate
tflint --init && tflint --recursive --config "$PWD/.tflint.hcl"
```

### Running a plan from your computer

You need the state bucket's name and read access to the account:

```sh
cd infra/live/staging
cp terraform.tfvars.example terraform.tfvars   # then fill it in; Git ignores terraform.tfvars
terraform init -backend-config="bucket=lootdrop-tfstate-<account number>"
terraform plan
```

Don't apply from your computer: the pipeline is the one place changes come from, so the state,
the code on `main` and AWS stay in step. The drift check opens an issue if they don't.

The provider lock files (`.terraform.lock.hcl`) list checksums for Linux (CI) and Windows. On a
Mac, add yours once: `terraform providers lock -platform=darwin_arm64`.

## Adding a domain

LootDrop works on the `*.cloudfront.net` addresses until there is a domain. With one (DNS on
Cloudflare, for example `lootdrop.example.com` and `staging.lootdrop.example.com`):

1. In AWS Certificate Manager, **in us-east-1** (CloudFront only uses certificates from there),
   request a certificate for both names. Add the CNAME records it shows in Cloudflare; it's
   issued within minutes.
2. Set the repository variables `PRODUCTION_DOMAIN`, `PRODUCTION_CERTIFICATE_ARN`,
   `STAGING_DOMAIN` and `STAGING_CERTIFICATE_ARN`, and run the **Infrastructure** workflow on
   `main`.
3. In Cloudflare, add a CNAME for each name to its CloudFront address (output `url`), set to
   **DNS only** (grey cloud): CloudFront already does what Cloudflare's proxy would.
4. Alerts are then sent from `alerts@<production domain>`. Add the three DKIM CNAME records from
   the shared stack's `dkim_records` output in Cloudflare, so SES can sign mail for the domain.
