# 0005. One database instance, a schema per environment

Status: Accepted (December 2026)

## Context

Staging and production each need their own data. Separate RDS instances would double the
largest fixed cost after the load balancer (about US$15 a month each for the smallest
instance). The brief asked for one small instance with **a separate database per environment**.

Creating a database inside RDS is a SQL statement (`CREATE DATABASE`), not an AWS API call, so
the AWS Terraform provider can't do it. It would need the PostgreSQL Terraform provider, which
connects to the database itself. The database is in private subnets (see
[0001](0001-no-nat-gateway.md)), so the GitHub runner that applies Terraform can't reach it
without a bastion host or a VPN.

## Decision

- One `db.t4g.micro` PostgreSQL instance (single-AZ, 1-day backups, deletion protection on),
  created by the `shared` stack.
- One database in it, with **a schema per environment**: `staging` and `production`.
- Each environment's tasks connect with `currentSchema=<environment>` in the JDBC URL, and
  Flyway's default schema is set to the same name. Flyway creates the schema before the first
  migration, so no manual SQL or extra Terraform provider is needed.

## Consequences

- Saves about US$15 a month compared with a second instance.
- Everything is set up by Terraform and the deploy pipeline. Nobody needs to connect to the
  database by hand.
- **The isolation is by configuration, not by permission.** Both environments use the same
  database user (the master user, from Secrets Manager), so a mistake in staging's configuration
  could read or change production's schema. To close that gap: add a database user per
  environment that may only use its own schema, and give each environment its own secret.
- Staging and production share the instance's CPU, memory and connections. A heavy load test on
  staging slows production down. At LootDrop's size the instance is mostly idle.
- Single-AZ: if that availability zone fails, the database is down until AWS recovers it. Backups
  are kept for one day, and a final snapshot is taken if the instance is ever deleted. That's
  acceptable for a portfolio project, not for a business.
- Moving to separate instances later is a data copy (`pg_dump` of one schema) and a change of the
  JDBC URL. Nothing in the app depends on the schemas sharing an instance.
