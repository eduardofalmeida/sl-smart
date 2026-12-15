#!/usr/bin/env bash
# Smoke de carga: N requisições paralelas em /actuator/health.
# Não é um teste de stress; serve para detectar recusa imediata da borda/API.
set -euo pipefail
. "$(dirname "$0")/lib.sh"

url="${1:-${SLSMART_LOAD_URL:-http://localhost:8080/actuator/health}}"
requests="${2:-40}"
concurrency="${3:-8}"

command -v curl >/dev/null 2>&1 || fail "curl não encontrado."

log "Smoke de carga: ${requests} GET ${url} (${concurrency} em paralelo)"
tmp="$(mktemp)"
seq 1 "$requests" | xargs -P "$concurrency" -I{} curl -sS -o /dev/null -w "%{http_code}\n" --max-time 5 "$url" >"$tmp"
ok="$(grep -c '^200$' "$tmp" || true)"
fail_count="$((requests - ok))"
rm -f "$tmp"

if [ "$ok" -ne "$requests" ]; then
  fail "Carga falhou: ${ok}/${requests} respostas 200 (${fail_count} falhas)."
fi
log "Carga ok: ${ok}/${requests} respostas 200."
