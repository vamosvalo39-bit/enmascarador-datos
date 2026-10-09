# Pruebas de la infraestructura con `terraform test`.
# Usan un proveedor simulado (mock_provider): no necesitan credenciales ni crean recursos en Azure.

mock_provider "azurerm" {
  mock_resource "azurerm_postgresql_flexible_server" {
    defaults = {
      id   = "/subscriptions/00000000-0000-0000-0000-000000000000/resourceGroups/rg/providers/Microsoft.DBforPostgreSQL/flexibleServers/pg"
      fqdn = "enmascarador-g9-pg.postgres.database.azure.com"
    }
  }
  mock_resource "azurerm_service_plan" {
    defaults = {
      id = "/subscriptions/00000000-0000-0000-0000-000000000000/resourceGroups/rg/providers/Microsoft.Web/serverFarms/plan"
    }
  }
  mock_resource "azurerm_linux_web_app" {
    defaults = {
      default_hostname = "enmascarador-g9-web.azurewebsites.net"
    }
  }
}

variables {
  subscription_id     = "00000000-0000-0000-0000-000000000000"
  db_admin_user       = "enmascaradoradm"
  db_admin_password   = "Prueba#2026segura"
  masking_master_salt = "semilla-de-prueba-0123456789"
  admin_password      = "Admin#2026"
}

run "nombres_y_region" {
  command = plan

  assert {
    condition     = azurerm_resource_group.rg.name == "enmascarador-g9-rg"
    error_message = "El grupo de recursos debe usar el prefijo del proyecto."
  }
  assert {
    condition     = azurerm_linux_web_app.app.name == "enmascarador-g9-web"
    error_message = "El nombre del App Service no sigue la convención <prefijo>-web."
  }
  assert {
    condition     = azurerm_postgresql_flexible_server.pg.location == "eastus2"
    error_message = "La región por defecto debe ser eastus2."
  }
}

run "postgresql_bd_interna" {
  command = plan

  assert {
    condition     = azurerm_postgresql_flexible_server.pg.version == "16"
    error_message = "La BD interna debe usar PostgreSQL 16 (igual que docker-compose)."
  }
  assert {
    condition     = azurerm_postgresql_flexible_server_database.app.name == "enmascarador_app"
    error_message = "La base de datos debe llamarse enmascarador_app."
  }
  assert {
    condition     = azurerm_postgresql_flexible_server.pg.backup_retention_days >= 7
    error_message = "Los backups automáticos de Azure deben retenerse al menos 7 días."
  }
}

run "firewall_solo_servicios_azure" {
  command = plan

  assert {
    condition     = azurerm_postgresql_flexible_server_firewall_rule.azure.start_ip_address == "0.0.0.0" && azurerm_postgresql_flexible_server_firewall_rule.azure.end_ip_address == "0.0.0.0"
    error_message = "El firewall no debe abrir PostgreSQL a todo Internet."
  }
}

run "app_service_seguro" {
  command = apply

  assert {
    condition     = azurerm_linux_web_app.app.https_only
    error_message = "La aplicación debe forzar HTTPS."
  }
  assert {
    condition     = azurerm_linux_web_app.app.site_config[0].minimum_tls_version == "1.2"
    error_message = "La versión mínima de TLS debe ser 1.2."
  }
  assert {
    condition     = azurerm_linux_web_app.app.site_config[0].health_check_path == "/health"
    error_message = "El health check debe apuntar a /health."
  }
  assert {
    condition     = azurerm_linux_web_app.app.site_config[0].application_stack[0].java_server == "TOMCAT" && azurerm_linux_web_app.app.site_config[0].application_stack[0].java_server_version == "10.1"
    error_message = "La aplicación necesita Tomcat 10.1 (Jakarta EE 10)."
  }
  assert {
    condition     = startswith(azurerm_linux_web_app.app.app_settings["APP_DB_URL"], "jdbc:postgresql://enmascarador-g9-pg.postgres.database.azure.com:5432/enmascarador_app")
    error_message = "APP_DB_URL debe apuntar al servidor PostgreSQL aprovisionado."
  }
  assert {
    condition     = endswith(azurerm_linux_web_app.app.app_settings["APP_DB_URL"], "sslmode=require")
    error_message = "La conexión a PostgreSQL debe exigir SSL."
  }
  assert {
    condition     = output.webapp_url == "https://enmascarador-g9-web.azurewebsites.net"
    error_message = "La salida webapp_url no es correcta."
  }
}

run "plan_gratuito_sin_always_on" {
  command = plan

  variables {
    app_sku = "F1"
  }

  assert {
    condition     = azurerm_linux_web_app.app.site_config[0].always_on == false
    error_message = "El plan F1 no admite always_on."
  }
}

run "rechaza_prefijo_invalido" {
  command = plan

  variables {
    prefijo = "Enmascarador_G9"
  }

  expect_failures = [var.prefijo]
}

run "rechaza_usuario_reservado" {
  command = plan

  variables {
    db_admin_user = "postgres"
  }

  expect_failures = [var.db_admin_user]
}

run "rechaza_semilla_corta" {
  command = plan

  variables {
    masking_master_salt = "corta"
  }

  expect_failures = [var.masking_master_salt]
}
