# One small PostgreSQL instance shared by staging and production, each in its own schema (see
# docs/adr, "one database instance"). Single-AZ with 1-day backups: cheap, and fine for a demo.
#
# The master password is made during `terraform apply` and sent to RDS and Secrets Manager
# through write-only arguments, so it is never stored in the Terraform state. ECS reads it from
# Secrets Manager when a task starts. To change it, raise password_version and apply.

ephemeral "random_password" "master" {
  length  = 32
  special = false # letters and digits only: nothing to escape in a JDBC URL or a shell
}

resource "aws_secretsmanager_secret" "master" {
  name                    = "${var.name}/master"
  description             = "LootDrop PostgreSQL master user. ECS injects username and password into the app."
  recovery_window_in_days = 7
}

resource "aws_secretsmanager_secret_version" "master" {
  secret_id = aws_secretsmanager_secret.master.id
  secret_string_wo = jsonencode({
    username = var.username
    password = ephemeral.random_password.master.result
  })
  secret_string_wo_version = var.password_version
}

resource "aws_db_subnet_group" "this" {
  name       = var.name
  subnet_ids = var.subnet_ids
}

resource "aws_security_group" "this" {
  name        = "${var.name}-db"
  description = "PostgreSQL. Each environment adds a rule letting its own ECS tasks in."
  vpc_id      = var.vpc_id
}

resource "aws_db_instance" "this" {
  identifier     = var.name
  engine         = "postgres"
  engine_version = var.engine_version # a major version: RDS picks the minor and upgrades it
  instance_class = var.instance_class

  allocated_storage     = 20
  max_allocated_storage = 50 # grows by itself if it fills up, up to this
  storage_type          = "gp3"
  storage_encrypted     = true

  db_name             = "lootdrop"
  username            = var.username
  password_wo         = ephemeral.random_password.master.result
  password_wo_version = var.password_version

  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.this.id]
  publicly_accessible    = false
  multi_az               = false

  backup_retention_period    = 1
  auto_minor_version_upgrade = true
  copy_tags_to_snapshot      = true

  # Deleting the database needs two deliberate steps (see docs/runbook.md, "Tearing down"), and
  # even then a final snapshot is kept.
  deletion_protection       = true
  skip_final_snapshot       = false
  final_snapshot_identifier = "${var.name}-final"
}
