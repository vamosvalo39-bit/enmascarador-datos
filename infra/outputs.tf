output "project_id" {
  value = railway_project.proyecto.id
}

output "environment_id" {
  value = local.environment_id
}

output "app_service_id" {
  value = railway_service.app.id
}

output "app_url" {
  value = "https://${railway_service_domain.app.domain}"
}

output "db_host_privado" {
  value = local.db_host_privado
}

output "db_public_host" {
  value = railway_tcp_proxy.postgres.domain
}

output "db_public_port" {
  value = railway_tcp_proxy.postgres.proxy_port
}

output "db_name" {
  value = var.db_name
}
