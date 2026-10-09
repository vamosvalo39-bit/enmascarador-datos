variable "proyecto" {
  type        = string
  description = "Nombre del proyecto en Railway"
  default     = "enmascarador-g9"

  validation {
    condition     = can(regex("^[a-z0-9-]{3,40}$", var.proyecto))
    error_message = "El nombre solo admite minúsculas, números y guiones (3 a 40 caracteres)."
  }
}

variable "subdominio" {
  type        = string
  description = "Subdominio público de la app: <subdominio>.up.railway.app (debe ser único en Railway)"
  default     = "enmascarador-g9"

  validation {
    condition     = can(regex("^[a-z0-9-]{3,40}$", var.subdominio))
    error_message = "El subdominio solo admite minúsculas, números y guiones (3 a 40 caracteres)."
  }
}

variable "postgres_image" {
  type        = string
  description = "Imagen de PostgreSQL (la plantilla oficial de Railway, con SSL)"
  default     = "ghcr.io/railwayapp-templates/postgres-ssl:16"
}

variable "db_name" {
  type        = string
  description = "Nombre de la BD interna"
  default     = "enmascarador_app"
}

variable "db_admin_user" {
  type        = string
  description = "Usuario de PostgreSQL"

  validation {
    condition     = can(regex("^[a-z_][a-z0-9_]{2,30}$", var.db_admin_user)) && var.db_admin_user != "postgres"
    error_message = "Usuario inválido: minúsculas, números y _ (3 a 31 caracteres), distinto de postgres."
  }
}

variable "db_admin_password" {
  type        = string
  description = "Contraseña de PostgreSQL"
  sensitive   = true

  validation {
    condition     = length(var.db_admin_password) >= 12
    error_message = "La contraseña debe tener al menos 12 caracteres."
  }
}

variable "masking_master_salt" {
  type        = string
  description = "Semilla secreta del HMAC y de la clave FF1 (RN02)"
  sensitive   = true

  validation {
    condition     = length(var.masking_master_salt) >= 16
    error_message = "La semilla debe tener al menos 16 caracteres."
  }
}

variable "admin_password" {
  type        = string
  description = "Contraseña inicial del usuario admin de la aplicación"
  sensitive   = true
}
