#!/usr/bin/env bash
# Abre o cierra el firewall del PostgreSQL de Azure para la IP pública del runner de GitHub Actions.
# Uso: pg-firewall.sh abrir|cerrar
# Requiere: az login previo y las variables PREFIJO y GITHUB_RUN_ID.
set -euo pipefail

ACCION="${1:?Uso: pg-firewall.sh abrir|cerrar}"
RG="${PREFIJO}-rg"
SERVER="${PREFIJO}-pg"
RULE="gh-runner-${GITHUB_RUN_ID:-local}"

case "$ACCION" in
  abrir)
    IP=$(curl -fsS https://api.ipify.org)
    echo "Abriendo $SERVER para la IP del runner ($IP)"
    az postgres flexible-server firewall-rule create -g "$RG" -n "$SERVER" -r "$RULE" \
      --start-ip-address "$IP" --end-ip-address "$IP" -o none
    ;;
  cerrar)
    echo "Cerrando la regla $RULE de $SERVER"
    az postgres flexible-server firewall-rule delete -g "$RG" -n "$SERVER" -r "$RULE" --yes -o none || true
    ;;
  *)
    echo "Acción desconocida: $ACCION" >&2
    exit 1
    ;;
esac
