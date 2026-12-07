# 0007. One AWS role per pipeline job, and permissions boundaries

Status: Accepted (December 2026)

## Context

GitHub Actions plans and applies Terraform and deploys the app, so it needs AWS access. The
repository is public, which makes the pipeline the most exposed way into the AWS account. Two
risks matter most:

1. **Long-lived keys.** AWS access keys stored as GitHub secrets work from anywhere, for anyone
   who gets hold of them, until someone notices and deletes them.
2. **Privilege escalation.** Terraform creates IAM roles (the ECS tasks' roles). A pipeline
   allowed to create any role with any policy is effectively an administrator: it can create a
   role with `AdministratorAccess` and use it.

## Decision

**GitHub signs in to AWS with OpenID Connect, with a role per kind of job.** Each job gets
credentials for at most an hour, only if GitHub vouches that the job is what the role expects.
`infra/bootstrap` creates the roles:

| Role | Trusted for | Can |
| --- | --- | --- |
| `lootdrop-github-plan` | pull requests, `develop` | read everything (`ReadOnlyAccess`), lock the Terraform state |
| `lootdrop-github-build` | `main` only | push images to the `lootdrop` repository in ECR |
| `lootdrop-github-staging` | jobs in the GitHub environment `staging` | apply `shared` and `staging`, deploy staging |
| `lootdrop-github-production` | jobs in the GitHub environment `production` | apply and deploy production |

The production environment requires a reviewer's approval and only accepts `main`, so the
production role can only be used by a release that someone approved.

**Permissions boundaries keep the deploy roles from escalating.** For each environment,
bootstrap creates a policy `lootdrop-<env>-task-boundary`: the most an ECS task in that
environment may ever do (its own queues and secrets, sending email, its own metrics namespace,
pulling the image, writing logs). Each deploy role:

- may create and change IAM roles only under the name `lootdrop-<env>-*`, and only if the role
  carries that environment's boundary;
- may not remove a boundary;
- may pass roles only to ECS tasks.

A role's real permissions are the overlap of its policies and its boundary, so even a task role
given `AdministratorAccess` by mistake can do no more than the boundary allows.

## Consequences

- No AWS keys exist anywhere in GitHub. A leaked workflow log or a malicious pull request gets
  no credentials that work elsewhere or later.
- A pull request from a fork gets no AWS access at all; the plan job is skipped for it.
- The staging role can't touch production's roles, queues or secrets, and vice versa.
- **The staging role also applies the `shared` stack** (network, load balancer, database
  instance, ECR, SES), which production depends on. A broken change to `shared` reaches
  production without production's approval step. That is a deliberate simplification: `shared`
  changes rarely, every change is visible in a pull request plan first, and the RDS instance has
  deletion protection. A stricter setup would give `shared` its own role and GitHub environment
  with its own reviewer.
- The deploy roles still hold broad rights over the services LootDrop uses (ECS, RDS, CloudFront,
  ...), because Terraform manages all of them. Scoping every action to resource names would make
  the policies much longer and break whenever a resource is added; the boundaries cover the part
  that matters most, IAM.
- Bootstrap itself is applied once, by a person with administrator access, from their own
  computer, and its state stays there. Changing the roles means applying bootstrap again.
