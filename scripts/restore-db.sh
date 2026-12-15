#!/usr/bin/env bash
# Restaura um backup gerado por backup-db.sh.
#
# Uso:
#   scripts/restore-db.sh <arquivo.dump> [banco_destino]
#
# Por segurança, o banco destino padrão é "<POSTGRES_DB>_restore" (cópia para conferência).
# Restaurar sobre o banco principal exige banco_destino == POSTGRES_DB E a flag CONFIRM_OVERWRITE=sim,
# com a API parada, pois o banco existente é recriado.
set -euo pipefail
. "$(dirname "$0")/lib.sh"

load_env
require_vars POSTGRES_DB POSTGRES_USER

file="${1:-}"
[ -n "$file" ] && [ -f "$file" ] || fail "Informe um arquivo de backup existente."
target="${2:-${POSTGRES_DB}_restore}"
[[ "$target" =~ ^[a-z_][a-z0-9_]{0,62}$ ]] || fail "Nome de banco inválido: $target"

if [ -f "${file}.sha256" ]; then
  log "Verificando integridade (SHA-256)..."
  (cd "$(dirname "$file")" && { shasum -a 256 -c "$(basename "$file").sha256" 2>/dev/null || sha256sum -c "$(basename "$file").sha256"; }) >/dev/null \
    || fail "Checksum não confere: arquivo corrompido ou alterado."
fi

if [ "$target" = "$POSTGRES_DB" ]; then
  [ "${CONFIRM_OVERWRITE:-}" = "sim" ] || fail "Restaurar sobre o banco principal exige CONFIRM_OVERWRITE=sim (e a API parada)."
  log "ATENÇÃO: recriando o banco principal '${target}'."
fi

psql_admin() { compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres "$@"; }

log "Recriando banco '${target}'..."
psql_admin -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '${target}' AND pid <> pg_backend_pid();" >/dev/null
psql_admin -c "DROP DATABASE IF EXISTS \"${target}\";" >/dev/null
psql_admin -c "CREATE DATABASE \"${target}\";" >/dev/null

log "Restaurando ${file} em '${target}'..."
compose exec -T postgres pg_restore -U "$POSTGRES_USER" -d "$target" --no-owner --no-privileges --exit-on-error < "$file"

log "Restauração concluída em '${target}'."
