#!/usr/bin/env bash
# Teste de restauração: gera backup, restaura em banco temporário e compara com a origem
# (histórico do Flyway, extensões e contagem de linhas por tabela). Remove o banco temporário ao final.
# Executar periodicamente (ex.: cron semanal) e após mudanças estruturais.
set -euo pipefail
. "$(dirname "$0")/lib.sh"

load_env
require_vars POSTGRES_DB POSTGRES_USER

check_db="${POSTGRES_DB}_restore_check"
file="$("$ROOT_DIR/scripts/backup-db.sh" "$ROOT_DIR/backups" | tail -1)"
"$ROOT_DIR/scripts/restore-db.sh" "$file" "$check_db"

fingerprint() {
  compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$1" -At <<'SQL'
SELECT 'flyway:' || string_agg(version || ':' || checksum || ':' || success, ',' ORDER BY installed_rank)
  FROM flyway_schema_history;
SELECT 'ext:' || string_agg(extname, ',' ORDER BY extname) FROM pg_extension;
SELECT 'rows:' || schemaname || '.' || relname || '=' || n_live_tup
  FROM pg_stat_user_tables ORDER BY schemaname, relname;
SQL
}

# Atualiza estatísticas para que a contagem de linhas reflita o conteúdo restaurado.
compose exec -T postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "ANALYZE;" >/dev/null
compose exec -T postgres psql -U "$POSTGRES_USER" -d "$check_db" -c "ANALYZE;" >/dev/null

source_fp="$(fingerprint "$POSTGRES_DB")"
restored_fp="$(fingerprint "$check_db")"

compose exec -T postgres psql -U "$POSTGRES_USER" -d postgres -c "DROP DATABASE IF EXISTS \"${check_db}\";" >/dev/null

if [ "$source_fp" != "$restored_fp" ]; then
  diff <(echo "$source_fp") <(echo "$restored_fp") || true
  fail "Restauração divergente da origem."
fi

log "Restauração verificada com sucesso ($(echo "$source_fp" | grep -c '^rows:') tabelas comparadas)."
