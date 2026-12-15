#!/usr/bin/env bash
# Gera backup lógico do PostgreSQL (formato custom do pg_dump) e valida o arquivo gerado.
# Uso: scripts/backup-db.sh [diretório_destino]   (padrão: ./backups)
set -euo pipefail
. "$(dirname "$0")/lib.sh"

load_env
require_vars POSTGRES_DB POSTGRES_USER

dest_dir="${1:-$ROOT_DIR/backups}"
mkdir -p "$dest_dir"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
file="$dest_dir/${POSTGRES_DB}-${timestamp}.dump"

log "Gerando backup de '${POSTGRES_DB}' em ${file}..."
compose exec -T postgres pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --format=custom --no-owner --no-privileges > "$file"

[ -s "$file" ] || { rm -f "$file"; fail "Backup vazio"; }
compose exec -T postgres pg_restore --list < "$file" >/dev/null || { rm -f "$file"; fail "Arquivo de backup inválido"; }

if command -v shasum >/dev/null 2>&1; then
  shasum -a 256 "$file" > "${file}.sha256"
else
  sha256sum "$file" > "${file}.sha256"
fi

log "Backup concluído: ${file} ($(du -h "$file" | cut -f1))"
echo "$file"
