# Infraestructura del Enmascarador de Datos en Azure
#   - App Service Linux con Tomcat 10.1 / Java 17 (se despliega el WAR)
#   - Azure Database for PostgreSQL Flexible Server (BD interna: usuarios, perfiles e historial)
# El estado se guarda en una cuenta de almacenamiento (backend azurerm) que crea el workflow infra.yml.

terraform {
  required_version = ">= 1.7.0"

  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.0"
    }
  }

  backend "azurerm" {}
}

provider "azurerm" {
  features {}
  subscription_id = var.subscription_id
}

locals {
  tags = {
    proyecto = "enmascarador-datos"
    curso    = "base-de-datos-ii"
    equipo   = "group-9"
  }
}

resource "azurerm_resource_group" "rg" {
  name     = "${var.prefijo}-rg"
  location = var.location
  tags     = local.tags
}

# ---------- Base de datos interna ----------
resource "azurerm_postgresql_flexible_server" "pg" {
  name                          = "${var.prefijo}-pg"
  resource_group_name           = azurerm_resource_group.rg.name
  location                      = azurerm_resource_group.rg.location
  version                       = "16"
  administrator_login           = var.db_admin_user
  administrator_password        = var.db_admin_password
  sku_name                      = var.db_sku
  storage_mb                    = 32768
  backup_retention_days         = 7
  geo_redundant_backup_enabled  = false
  public_network_access_enabled = true
  zone                          = "1"
  tags                          = local.tags
}

resource "azurerm_postgresql_flexible_server_database" "app" {
  name      = "enmascarador_app"
  server_id = azurerm_postgresql_flexible_server.pg.id
  charset   = "UTF8"
  collation = "en_US.utf8"
}

# 0.0.0.0 - 0.0.0.0 permite solo el tráfico de servicios de Azure (App Service).
# Los workflows de Liquibase y backup abren temporalmente la IP del runner y la cierran al terminar.
resource "azurerm_postgresql_flexible_server_firewall_rule" "azure" {
  name             = "AllowAzureServices"
  server_id        = azurerm_postgresql_flexible_server.pg.id
  start_ip_address = "0.0.0.0"
  end_ip_address   = "0.0.0.0"
}

# ---------- Aplicación web ----------
resource "azurerm_service_plan" "plan" {
  name                = "${var.prefijo}-plan"
  resource_group_name = azurerm_resource_group.rg.name
  location            = azurerm_resource_group.rg.location
  os_type             = "Linux"
  sku_name            = var.app_sku
  tags                = local.tags
}

resource "azurerm_linux_web_app" "app" {
  name                = "${var.prefijo}-web"
  resource_group_name = azurerm_resource_group.rg.name
  location            = azurerm_resource_group.rg.location
  service_plan_id     = azurerm_service_plan.plan.id
  https_only          = true
  tags                = local.tags

  site_config {
    always_on         = var.app_sku != "F1"
    health_check_path = "/health"
    # Azure exige este valor cuando se define health_check_path
    health_check_eviction_time_in_min = 5
    ftps_state                        = "Disabled"
    minimum_tls_version               = "1.2"

    application_stack {
      java_server         = "TOMCAT"
      java_server_version = "10.1"
      java_version        = "17"
    }
  }

  app_settings = {
    APP_DB_URL          = "jdbc:postgresql://${azurerm_postgresql_flexible_server.pg.fqdn}:5432/${azurerm_postgresql_flexible_server_database.app.name}?sslmode=require"
    APP_DB_USER         = var.db_admin_user
    APP_DB_PASSWORD     = var.db_admin_password
    MASKING_MASTER_SALT = var.masking_master_salt
    ADMIN_PASSWORD      = var.admin_password
    SEED_DEMO_USERS     = "true"
    DATA_DIR            = "/home/data"
    # Conserva /home entre reinicios (BD demo y logs)
    WEBSITES_ENABLE_APP_SERVICE_STORAGE = "true"
  }
}
