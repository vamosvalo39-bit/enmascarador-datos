#!/usr/bin/env bash
# ==================================================================
# restore.sh — Restaura un backup de backup.sh y verifica el conteo de filas
# ------------------------------------------------------------------
# Uso: restore.sh <archivo.dump[.gpg]> [conteo.txt]
#   Restaura en la BD de PGDATABASE (debe existir; se reemplazan los objetos con --clean).
#   Si se pasa conteo.txt, compara las filas por tabla y falla si no coinciden.
# Variables: PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE, BACKUP_ENCRYPTION_KEY (si está cifrado)
# ==================================================================
set -Eeuo pipefail

log()  { echo "[$(date -u '+%Y-%m-%d %H:%M:%S UTC')] $*"; }
fail() { log "ERROR: $*" >&2; exit 1; }

ARCHIVO="${1:?Uso: restore.sh <archivo.dump[.gpg]> [conteo.txt]}"
CONTEO="${2:-}"
: "${PGDATABASE:?Defina PGDATABASE}"

[ -f "$ARCHIVO" ] || fail "No existe $ARCHIVO"
if [ -f "$ARCHIVO.sha256" ]; then
  (cd "$(dirname "$ARCHIVO")" && sha256sum -c "$(basename "$ARCHIVO").sha256") || fail "Checksum incorrecto"
fi

DUMP="$ARCHIVO"
if [[ "$ARCHIVO" == *.gpg ]]; then
  [ -n "${BACKUP_ENCRYPTION_KEY:-}" ] || fail "El backup está cifrado: defina BACKUP_ENCRYPTION_KEY"
  DUMP="$(mktemp --suffix=.dump)"
  trap 'rm -f "$DUMP"' EXIT
  gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 0 \
      --decrypt --output "$DUMP" "$ARCHIVO" <<< "$BACKUP_ENCRYPTION_KEY"
fi

log "Restaurando $(basename "$ARCHIVO") en ${PGDATABASE}@${PGHOST:-localhost}"
pg_restore --clean --if-exists --no-owner --no-privileges --exit-on-error --dbname="$PGDATABASE" "$DUMP"

if [ -n "$CONTEO" ]; then
  ERRORES=0
  while IFS='|' read -r TABLA ESPERADO; do
    REAL=$(psql -X -At -c "SELECT COUNT(*) FROM public.\"$TABLA\"")
    if [ "$REAL" = "$ESPERADO" ]; then
      echo "OK    $TABLA: $REAL filas"
    else
      echo "FALLA $TABLA: esperado $ESPERADO, restaurado $REAL"
      ERRORES=$((ERRORES + 1))
    fi
  done < "$CONTEO"
  [ "$ERRORES" -eq 0 ] || fail "$ERRORES tablas no coinciden"
fi
log "Restauración verificada"
