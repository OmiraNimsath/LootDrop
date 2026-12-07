# Read by the staging and production stacks through terraform_remote_state.

output "vpc_id" {
  value = module.network.vpc_id
}

output "public_subnet_ids" {
  value = module.network.public_subnet_ids
}

output "load_balancer_security_group_id" {
  value = aws_security_group.load_balancer.id
}

output "load_balancer_listener_arn" {
  value = aws_lb_listener.http.arn
}

output "load_balancer_dns_name" {
  value = aws_lb.this.dns_name
}

output "load_balancer_arn_suffix" {
  value = aws_lb.this.arn_suffix
}

output "database_address" {
  value = module.database.address
}

output "database_port" {
  value = module.database.port
}

output "database_name" {
  value = module.database.database_name
}

output "database_secret_arn" {
  value = module.database.master_secret_arn
}

output "database_security_group_id" {
  value = module.database.security_group_id
}

output "ecr_repository_url" {
  value = module.registry.repository_url
}

output "ecr_repository_name" {
  value = module.registry.repository_name
}

output "ses_identity_arns" {
  value = module.email.identity_arns
}

output "sender_email" {
  value = var.sender_email
}

output "dkim_records" {
  description = "Add these at the DNS provider when sending from a domain."
  value       = module.email.dkim_records
}
