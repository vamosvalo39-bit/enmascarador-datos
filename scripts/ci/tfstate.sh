#!/usr/bin/env bash
# Guarda y recupera el estado de Terraform cifrado (GPG AES-256) en la rama "tfstate" de este repositorio.
# Así el estado persiste entre ejecuciones de GitHub Actions sin servicios externos y sin exponer secretos.
#
# Uso: tfstate.sh bajar <archivo.tfstate>    (no hace nada si todavía no existe la rama)
#      tfstate.sh subir <archivo.tfstate>
# Requiere: TF_STATE_PASSPHRASE; para subir, GITHUB_TOKEN con permiso contents:write y GITHUB_REPOSITORY.
set -euo pipefail

ACCION="${1:?Uso: tfstate.sh bajar|subir <archivo.tfstate>}"
ARCHIVO="${2:?Falta el archivo de estado}"
RAMA=tfstate
: "${TF_STATE_PASSPHRASE:?Defina el secreto TF_STATE_PASSPHRASE}"

gpg_() { gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 0 "$@" <<< "$TF_STATE_PASSPHRASE"; }

case "$ACCION" in
  bajar)
    if git ls-remote --exit-code --heads origin "$RAMA" >/dev/null 2>&1; then
      git fetch -q origin "$RAMA"
      CIFRADO="$(mktemp)"
      git show FETCH_HEAD:terraform.tfstate.gpg > "$CIFRADO"
      gpg_ --decrypt --output "$ARCHIVO" "$CIFRADO"
      rm -f "$CIFRADO"
      echo "Estado de Terraform recuperado de la rama $RAMA"
    else
      echo "Sin estado previo: es el primer apply"
    fi
    ;;
  subir)
    [ -f "$ARCHIVO" ] || { echo "No existe $ARCHIVO" >&2; exit 1; }
    TMP="$(mktemp -d)"
    gpg_ --symmetric --cipher-algo AES256 --output "$TMP/terraform.tfstate.gpg" "$ARCHIVO"
    printf '# Estado de Terraform cifrado con GPG (AES-256)\nLo gestiona .github/workflows/infra.yml; no lo edite a mano.\n' > "$TMP/README.md"
    (
      cd "$TMP"
      git init -q -b "$RAMA"
      git config user.name "github-actions[bot]"
      git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
      git add terraform.tfstate.gpg README.md
      git commit -q -m "Estado de Terraform $(date -u '+%Y-%m-%d %H:%M UTC') [skip ci]"
      git push -q -f "${TFSTATE_REMOTE:-https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git}" "$RAMA"
    )
    rm -rf "$TMP"
    echo "Estado de Terraform guardado cifrado en la rama $RAMA"
    ;;
  *)
    echo "Acción desconocida: $ACCION" >&2
    exit 1
    ;;
esac
