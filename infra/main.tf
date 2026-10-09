# Infraestructura del Enmascarador de Datos en Railway
#   - Proyecto con el entorno "production"
#   - Servicio web (se despliega con el Dockerfile mediante `railway up` desde release.yml)
#   - PostgreSQL 16 con volumen persistente (BD interna: usuarios, perfiles e historial)
#   - Dominio público para la app y proxy TCP para que GitHub Actions llegue a la BD (Liquibase y backups)
# El token se toma de la variable de entorno RAILWAY_TOKEN. El estado lo guarda cifrado el workflow infra.yml.

terraform {
  required_version = ">= 1.7.0"

  required_providers {
    railway = {
      source  = "terraform-community-providers/railway"
      version = "~> 0.6"
    }
  }
}

provider "railway" {}

locals {
  environment_id = railway_project.proyecto.default_environment.id
  # Red privada de Railway: cada servicio es accesible como <nombre>.railway.internal
  db_host_privado = "${railway_service.postgres.name}.railway.internal"
}

resource "railway_project" "proyecto" {
  name           = var.proyecto
  description    = "Enmascarador de Datos en BD - Base de Datos II - UPT (grupo 9)"
  private        = true
  has_pr_deploys = false

  default_environment = {
    name = "production"
  }
}

# ---------- Base de datos interna ----------
resource "railway_service" "postgres" {
  name         = "postgres"
  project_id   = railway_project.proyecto.id
  source_image = var.postgres_image

  volume = {
    name       = "postgres-data"
    mount_path = "/var/lib/postgresql/data"
  }
}

resource "railway_variable_collection" "postgres" {
  environment_id = local.environment_id
  service_id     = railway_service.postgres.id

  variables = [
    { name = "POSTGRES_USER", value = var.db_admin_user },
    { name = "POSTGRES_PASSWORD", value = var.db_admin_password },
    { name = "POSTGRES_DB", value = var.db_name },
    # Subcarpeta: la raíz del volumen contiene lost+found
    { name = "PGDATA", value = "/var/lib/postgresql/data/pgdata" },
  ]
}

# Acceso público por TCP (con SSL) solo para los workflows de Liquibase y backup
resource "railway_tcp_proxy" "postgres" {
  application_port = 5432
  environment_id   = local.environment_id
  service_id       = railway_service.postgres.id
}

# ---------- Aplicación web ----------
resource "railway_service" "app" {
  name       = "enmascarador-web"
  project_id = railway_project.proyecto.id
}

resource "railway_variable_collection" "app" {
  environment_id = local.environment_id
  service_id     = railway_service.app.id

  variables = [
    { name = "APP_DB_URL", value = "jdbc:postgresql://${local.db_host_privado}:5432/${var.db_name}" },
    { name = "APP_DB_USER", value = var.db_admin_user },
    { name = "APP_DB_PASSWORD", value = var.db_admin_password },
    { name = "MASKING_MASTER_SALT", value = var.masking_master_salt },
    { name = "ADMIN_PASSWORD", value = var.admin_password },
    { name = "SEED_DEMO_USERS", value = "true" },
    { name = "DATA_DIR", value = "/data" },
  ]
}

resource "railway_service_domain" "app" {
  subdomain      = var.subdominio
  environment_id = local.environment_id
  service_id     = railway_service.app.id
}
