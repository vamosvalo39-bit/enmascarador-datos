# Pruebas de la infraestructura con `terraform test`.
# Usan un proveedor simulado (mock_provider): no necesitan token ni crean recursos en Railway.

mock_provider "railway" {
  mock_resource "railway_project" {
    defaults = {
      id = "11111111-1111-1111-1111-111111111111"
      default_environment = {
        id   = "22222222-2222-2222-2222-222222222222"
        name = "production"
      }
    }
  }
  mock_resource "railway_service" {
    defaults = {
      id = "33333333-3333-3333-3333-333333333333"
    }
  }
  mock_resource "railway_service_domain" {
    defaults = {
      domain = "enmascarador-g9.up.railway.app"
    }
  }
  mock_resource "railway_tcp_proxy" {
    defaults = {
      domain     = "shuttle.proxy.rlwy.net"
      proxy_port = 41234
    }
  }
}

variables {
  db_admin_user       = "enmascarador"
  db_admin_password   = "Prueba#2026segura"
  masking_master_salt = "semilla-de-prueba-0123456789"
  admin_password      = "Admin#2026"
}

run "proyecto_y_entorno" {
  command = plan

  assert {
    condition     = railway_project.proyecto.name == "enmascarador-g9"
    error_message = "El proyecto debe llamarse enmascarador-g9."
  }
  assert {
    condition     = railway_project.proyecto.private
    error_message = "El proyecto debe ser privado."
  }
  assert {
    condition     = railway_project.proyecto.default_environment.name == "production"
    error_message = "El entorno por defecto debe ser production."
  }
}

run "postgresql_con_volumen_persistente" {
  command = plan

  assert {
    condition     = startswith(railway_service.postgres.source_image, "ghcr.io/railwayapp-templates/postgres-ssl:16")
    error_message = "La BD interna debe usar PostgreSQL 16 con SSL (plantilla oficial de Railway)."
  }
  assert {
    condition     = railway_service.postgres.volume.mount_path == "/var/lib/postgresql/data"
    error_message = "Los datos de PostgreSQL deben guardarse en un volumen persistente."
  }
  assert {
    condition     = contains([for v in railway_variable_collection.postgres.variables : v.name], "PGDATA")
    error_message = "PGDATA debe apuntar a una subcarpeta del volumen."
  }
  assert {
    condition     = one([for v in railway_variable_collection.postgres.variables : v.value if v.name == "POSTGRES_DB"]) == "enmascarador_app"
    error_message = "La base de datos debe llamarse enmascarador_app."
  }
}

run "app_usa_red_privada" {
  command = apply

  assert {
    condition     = one([for v in railway_variable_collection.app.variables : v.value if v.name == "APP_DB_URL"]) == "jdbc:postgresql://postgres.railway.internal:5432/enmascarador_app"
    error_message = "La app debe conectarse a PostgreSQL por la red privada de Railway."
  }
  assert {
    condition     = alltrue([for n in ["APP_DB_URL", "APP_DB_USER", "APP_DB_PASSWORD", "MASKING_MASTER_SALT", "ADMIN_PASSWORD"] : contains([for v in railway_variable_collection.app.variables : v.name], n)])
    error_message = "Faltan variables de entorno de la aplicación."
  }
  assert {
    condition     = output.app_url == "https://enmascarador-g9.up.railway.app"
    error_message = "La salida app_url no es correcta."
  }
  assert {
    condition     = output.db_public_port == 41234
    error_message = "La salida db_public_port debe venir del proxy TCP."
  }
}

run "proxy_tcp_solo_al_puerto_de_postgres" {
  command = plan

  assert {
    condition     = railway_tcp_proxy.postgres.application_port == 5432
    error_message = "El proxy TCP debe exponer solo el puerto 5432 de PostgreSQL."
  }
}

run "dominio_publico_de_la_app" {
  command = plan

  assert {
    condition     = railway_service_domain.app.subdomain == "enmascarador-g9"
    error_message = "El subdominio por defecto debe ser enmascarador-g9."
  }
}

run "rechaza_nombre_invalido" {
  command = plan

  variables {
    proyecto = "Enmascarador_G9"
  }

  expect_failures = [var.proyecto]
}

run "rechaza_usuario_postgres" {
  command = plan

  variables {
    db_admin_user = "postgres"
  }

  expect_failures = [var.db_admin_user]
}

run "rechaza_contrasena_corta" {
  command = plan

  variables {
    db_admin_password = "corta"
  }

  expect_failures = [var.db_admin_password]
}

run "rechaza_semilla_corta" {
  command = plan

  variables {
    masking_master_salt = "corta"
  }

  expect_failures = [var.masking_master_salt]
}
