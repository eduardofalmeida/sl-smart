#!/usr/bin/env bash
# Funções compartilhadas pelos scripts operacionais. Não executar diretamente.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

log() { printf '\033[1;34m[sl-smart]\033[0m %s\n' "$*"; }
fail() { printf '\033[1;31m[sl-smart] ERRO:\033[0m %s\n' "$*" >&2; exit 1; }

load_env() {
  local env_file="$ROOT_DIR/.env"
  [ -f "$env_file" ] || fail "Arquivo .env não encontrado. Execute: cp .env.example .env e preencha os segredos."
  set -a
  # shellcheck disable=SC1090
  . "$env_file"
  set +a
}

require_vars() {
  local missing=()
  for name in "$@"; do
    local value="${!name:-}"
    if [ -z "$value" ] || [[ "$value" == troque-* ]]; then
      missing+=("$name")
    fi
  done
  [ ${#missing[@]} -eq 0 ] || fail "Variáveis não configuradas no .env: ${missing[*]}"
}

compose() {
  docker compose --project-directory "$ROOT_DIR" -f "$ROOT_DIR/docker-compose.yml" "$@"
}

# shellcheck disable=SC1091
. "$ROOT_DIR/scripts/dev-env.sh"
command -v docker >/dev/null 2>&1 || fail "Docker não encontrado. Inicie o Docker Desktop."
