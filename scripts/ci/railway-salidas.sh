#!/usr/bin/env bash
# Lee las salidas de Terraform (IDs de Railway, URL de la app y acceso público a PostgreSQL) desde el estado cifrado
# y las exporta como variables de entorno del job: RW_PROJECT_ID, RW_ENVIRONMENT_ID, RW_APP_SERVICE_ID, RW_APP_URL,
# RW_DB_HOST, RW_DB_PORT, RW_DB_NAME.
# Requiere: TF_STATE_PASSPHRASE y GITHUB_ENV. Falla si la infraestructura todavía no se aprovisionó.
set -euo pipefail

command -v jq >/dev/null || { echo "::error::Se necesita jq" >&2; exit 1; }
DIR="$(cd "$(dirname "$0")" && pwd)"
ESTADO="$(mktemp)"
trap 'rm -f "$ESTADO"' EXIT

bash "$DIR/tfstate.sh" bajar "$ESTADO"
if [ ! -s "$ESTADO" ] || [ "$(jq '.outputs | length' "$ESTADO")" = "0" ]; then
  echo "::error::No hay infraestructura en Railway. Ejecute 'Infraestructura (Terraform)' con la acción apply."
  exit 1
fi

salida() { jq -r --arg k "$1" '.outputs[$k].value' "$ESTADO"; }
{
  echo "RW_PROJECT_ID=$(salida project_id)"
  echo "RW_ENVIRONMENT_ID=$(salida environment_id)"
  echo "RW_APP_SERVICE_ID=$(salida app_service_id)"
  echo "RW_APP_URL=$(salida app_url)"
  echo "RW_DB_HOST=$(salida db_public_host)"
  echo "RW_DB_PORT=$(salida db_public_port)"
  echo "RW_DB_NAME=$(salida db_name)"
} >> "$GITHUB_ENV"
echo "Salidas de Terraform cargadas (proyecto $(salida project_id))"
