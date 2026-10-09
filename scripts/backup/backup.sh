#!/usr/bin/env bash
# ==================================================================
# backup.sh — Backup lógico completo de la BD interna (PostgreSQL)
# ------------------------------------------------------------------
# Genera en BACKUP_DIR:
#   enmascarador_<tipo>_<fecha>.dump[.gpg]   pg_dump formato custom (comprimido, restauración selectiva)
#   ....sha256                               checksum para verificar antes de restaurar
#   conteo.txt                               filas por tabla al momento del backup
#
# Variables: PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE, PGSSLMODE (estándar de libpq)
#            BACKUP_DIR (./backups), BACKUP_TIPO (diario|semanal|mensual)
#            BACKUP_ENCRYPTION_KEY (opcional: cifra con GPG AES-256; recomendado, la BD guarda hashes de contraseñas)
# ==================================================================
set -Eeuo pipefail

log()  { echo "[$(date -u '+%Y-%m-%d %H:%M:%S UTC')] $*"; }
fail() { log "ERROR: $*" >&2; exit 1; }

: "${PGDATABASE:?Defina PGDATABASE}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
BACKUP_TIPO="${BACKUP_TIPO:-diario}"
BACKUP_ENCRYPTION_KEY="${BACKUP_ENCRYPTION_KEY:-}"

command -v pg_dump >/dev/null || fail "No se encontró pg_dump"
mkdir -p "$BACKUP_DIR"

NOMBRE="enmascarador_${BACKUP_TIPO}_$(date -u +%Y%m%d_%H%M%S).dump"
ARCHIVO="${BACKUP_DIR%/}/${NOMBRE}"
trap 'rc=$?; [ $rc -ne 0 ] && rm -f "$ARCHIVO" "$ARCHIVO.gpg"; exit $rc' EXIT

log "Backup ${BACKUP_TIPO} de ${PGDATABASE} en ${PGHOST:-localhost} ($(pg_dump --version))"
INICIO=$(date +%s)

# Conteo de filas por tabla: sirve para verificar la restauración
psql -X -v ON_ERROR_STOP=1 -At -c "
  SELECT format('SELECT %L || ''|'' || COUNT(*) FROM %I.%I;', table_name, table_schema, table_name)
  FROM information_schema.tables
  WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name" \
  | psql -X -v ON_ERROR_STOP=1 -At > "${BACKUP_DIR%/}/conteo.txt"

# --format=custom: comprimido y permite restaurar tablas sueltas con pg_restore
pg_dump --format=custom --compress=9 --no-owner --no-privileges --file="$ARCHIVO"

pg_restore --list "$ARCHIVO" > /dev/null || fail "El archivo de backup no es legible por pg_restore"

if [ -n "$BACKUP_ENCRYPTION_KEY" ]; then
  log "Cifrando con GPG (AES-256)"
  gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 0 \
      --symmetric --cipher-algo AES256 --output "$ARCHIVO.gpg" "$ARCHIVO" <<< "$BACKUP_ENCRYPTION_KEY"
  rm -f "$ARCHIVO"
  ARCHIVO="$ARCHIVO.gpg"
  NOMBRE="$NOMBRE.gpg"
fi

(cd "$BACKUP_DIR" && sha256sum "$NOMBRE" > "$NOMBRE.sha256")

BYTES=$(stat -c%s "$ARCHIVO")
log "Backup listo: $ARCHIVO ($(du -h "$ARCHIVO" | cut -f1), $(( $(date +%s) - INICIO )) s)"

if [ -n "${GITHUB_OUTPUT:-}" ]; then
  {
    echo "archivo=$ARCHIVO"
    echo "nombre=$NOMBRE"
    echo "tamano=$(du -h "$ARCHIVO" | cut -f1)"
    echo "bytes=$BYTES"
    echo "sha256=$(cut -d' ' -f1 < "$ARCHIVO.sha256")"
    echo "duracion=$(( $(date +%s) - INICIO ))"
    echo "tablas=$(wc -l < "${BACKUP_DIR%/}/conteo.txt")"
    echo "filas=$(awk -F'|' '{s+=$2} END {print s+0}' "${BACKUP_DIR%/}/conteo.txt")"
  } >> "$GITHUB_OUTPUT"
fi
