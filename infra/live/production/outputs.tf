output "url" {
  description = "Where LootDrop is."
  value       = module.environment.url
}

output "deploy" {
  description = "What the deploy pipeline needs (read with terraform output -json deploy)."
  value = {
    site_bucket            = module.environment.site_bucket
    distribution_id        = module.environment.distribution_id
    cluster                = module.environment.cluster_name
    api_service            = module.environment.api_service_name
    worker_service         = module.environment.worker_service_name
    api_task_family        = module.environment.api_task_family
    worker_task_family     = module.environment.worker_task_family
    migrate_task_family    = module.environment.migrate_task_family
    migrate_log_group      = module.environment.migrate_log_group
    task_subnet_ids        = module.environment.task_subnet_ids
    task_security_group_id = module.environment.task_security_group_id
    url                    = module.environment.url
  }
}

output "dashboard" {
  value = module.environment.dashboard_name
}
