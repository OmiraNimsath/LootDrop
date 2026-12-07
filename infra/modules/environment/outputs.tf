# Everything the deploy pipeline needs to find this environment's parts.

output "url" {
  description = "Where people open LootDrop."
  value       = module.site.url
}

output "site_bucket" {
  value = module.site.bucket_name
}

output "distribution_id" {
  value = module.site.distribution_id
}

output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "api_service_name" {
  value = module.api.service_name
}

output "worker_service_name" {
  value = module.worker.service_name
}

output "api_task_family" {
  value = module.api.task_definition_family
}

output "worker_task_family" {
  value = module.worker.task_definition_family
}

output "migrate_task_family" {
  value = module.migrate.task_definition_family
}

output "migrate_log_group" {
  value = module.migrate.log_group_name
}

output "task_subnet_ids" {
  description = "Where the migration task runs."
  value       = var.task_subnet_ids
}

output "task_security_group_id" {
  value = aws_security_group.tasks.id
}

output "dashboard_name" {
  value = module.monitoring.dashboard_name
}
