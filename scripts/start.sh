#!/usr/bin/env bash
# Sobe o ambiente completo via Docker Compose e aguarda todos os serviços ficarem saudáveis.
# Uso: scripts/start.sh [--no-build]
set -euo pipefail
. "$(dirname "$0")/lib.sh"

load_env
require_vars POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD POSTGRES_APP_USER POSTGRES_APP_PASSWORD REDIS_PASSWORD \
    STORAGE_ACCESS_KEY STORAGE_SECRET_KEY SLSMART_JWT_SECRET

build_flag="--build"
[ "${1:-}" = "--no-build" ] && build_flag=""

log "Subindo serviços (postgres, redis, storage, api, web, nginx)..."
# shellcheck disable=SC2086
compose up -d $build_flag --wait --wait-timeout 300
# O Nginx resolve o DNS dos upstreams na subida. Sem recreate, um IP antigo da API
# (comum após incluir o storage ou recriar o contêiner) faz /api e /actuator
# caírem em outro serviço da rede.
compose up -d --force-recreate --no-deps --wait --wait-timeout 60 nginx

port="${HTTP_PORT:-8080}"
log "Verificando endpoints públicos..."
curl -fsS "http://localhost:${port}/actuator/health" >/dev/null || fail "Health check da API falhou"
curl -fsS "http://localhost:${port}/api/v1/public/system/status" >/dev/null || fail "Status da API indisponível"
curl -fsS "http://localhost:${port}/" >/dev/null || fail "Frontend indisponível"

log "Ambiente pronto:"
log "  Frontend:  http://localhost:${port}/"
log "  API:       http://localhost:${port}/api/v1/public/system/status"
log "  Swagger:   http://localhost:${port}/swagger-ui.html"
