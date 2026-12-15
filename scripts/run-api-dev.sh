#!/usr/bin/env bash
# Executa a API localmente (profile dev) contra o PostgreSQL e o Redis do docker-compose.
# Pré-requisito: compose up -d postgres redis storage
set -euo pipefail
. "$(dirname "$0")/lib.sh"

load_env
require_vars POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD POSTGRES_APP_USER POSTGRES_APP_PASSWORD REDIS_PASSWORD \
    STORAGE_ACCESS_KEY STORAGE_SECRET_KEY

export SLSMART_DB_URL="jdbc:postgresql://localhost:${POSTGRES_PORT:-5432}/${POSTGRES_DB}"
export SLSMART_DB_USERNAME="$POSTGRES_APP_USER"
export SLSMART_DB_PASSWORD="$POSTGRES_APP_PASSWORD"
export SLSMART_DB_MIGRATION_USERNAME="$POSTGRES_USER"
export SLSMART_DB_MIGRATION_PASSWORD="$POSTGRES_PASSWORD"
export SLSMART_REDIS_HOST=localhost
export SLSMART_REDIS_PORT="${REDIS_PORT:-6379}"
export SLSMART_REDIS_PASSWORD="$REDIS_PASSWORD"
export SLSMART_STORAGE_ENDPOINT="http://localhost:${STORAGE_PORT:-8333}"
export SLSMART_STORAGE_BUCKET="${STORAGE_BUCKET:-slsmart-media}"
export SLSMART_STORAGE_ACCESS_KEY="$STORAGE_ACCESS_KEY"
export SLSMART_STORAGE_SECRET_KEY="$STORAGE_SECRET_KEY"
export SLSMART_CORS_ALLOWED_ORIGINS="${SLSMART_CORS_ALLOWED_ORIGINS:-http://localhost:5173}"

cd "$ROOT_DIR/sl-smart-api"
exec ./mvnw -B spring-boot:run -Dspring-boot.run.profiles=dev
