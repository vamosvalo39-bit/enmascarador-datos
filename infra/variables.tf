variable "subscription_id" {
  type        = string
  description = "Id de la suscripción de Azure"
}

variable "prefijo" {
  type        = string
  description = "Prefijo de todos los recursos. El App Service y el servidor PostgreSQL deben tener nombre único en Azure"
  default     = "enmascarador-g9"

  validation {
    condition     = can(regex("^[a-z0-9-]{3,40}$", var.prefijo))
    error_message = "El prefijo solo admite minúsculas, números y guiones (3 a 40 caracteres)."
  }
}

variable "location" {
  type        = string
  description = "Región de Azure (Azure for Students restringe algunas regiones)"
  default     = "eastus2"
}

variable "app_sku" {
  type        = string
  description = "Plan del App Service (F1 gratuito, B1 básico)"
  default     = "B1"

  validation {
    condition     = contains(["F1", "B1", "B2", "S1", "P0v3"], var.app_sku)
    error_message = "app_sku debe ser F1, B1, B2, S1 o P0v3."
  }
}

variable "db_sku" {
  type        = string
  description = "SKU del PostgreSQL Flexible Server"
  default     = "B_Standard_B1ms"

  validation {
    condition     = startswith(var.db_sku, "B_") || startswith(var.db_sku, "GP_")
    error_message = "db_sku debe ser de la familia Burstable (B_) o General Purpose (GP_)."
  }
}

variable "db_admin_user" {
  type        = string
  description = "Usuario administrador de PostgreSQL"

  validation {
    condition     = !contains(["admin", "administrator", "root", "postgres", "azure_superuser"], lower(var.db_admin_user))
    error_message = "Azure no permite ese nombre de usuario administrador."
  }
}

variable "db_admin_password" {
  type        = string
  description = "Contraseña del administrador de PostgreSQL"
  sensitive   = true

  validation {
    condition     = length(var.db_admin_password) >= 8
    error_message = "La contraseña debe tener al menos 8 caracteres."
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
