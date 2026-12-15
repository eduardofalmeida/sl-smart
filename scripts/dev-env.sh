#!/usr/bin/env bash
# Carrega as ferramentas locais de desenvolvimento do SL Smart no shell atual.
# Uso: source scripts/dev-env.sh
#
# Variáveis opcionais:
#   SLSMART_TOOLS_DIR  diretório com jdk21/, node22/ e maven/ (padrão: ~/.local/sl-smart-tools)

SLSMART_TOOLS_DIR="${SLSMART_TOOLS_DIR:-$HOME/.local/sl-smart-tools}"

if [ -d "$SLSMART_TOOLS_DIR/jdk21/Contents/Home" ]; then
  export JAVA_HOME="$SLSMART_TOOLS_DIR/jdk21/Contents/Home"
elif [ -d "$SLSMART_TOOLS_DIR/jdk21" ]; then
  export JAVA_HOME="$SLSMART_TOOLS_DIR/jdk21"
fi

[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
[ -d "$SLSMART_TOOLS_DIR/node22/bin" ] && export PATH="$SLSMART_TOOLS_DIR/node22/bin:$PATH"
[ -d "$SLSMART_TOOLS_DIR/maven/bin" ] && export PATH="$SLSMART_TOOLS_DIR/maven/bin:$PATH"

DOCKER_DESKTOP_BIN="/Applications/Docker.app/Contents/Resources/bin"
if ! command -v docker >/dev/null 2>&1 && [ -x "$DOCKER_DESKTOP_BIN/docker" ]; then
  export PATH="$DOCKER_DESKTOP_BIN:$PATH"
fi

if [ -z "${DOCKER_HOST:-}" ] && [ ! -S /var/run/docker.sock ] && [ -S "$HOME/.docker/run/docker.sock" ]; then
  export DOCKER_HOST="unix://$HOME/.docker/run/docker.sock"
  # O contêiner Ryuk do Testcontainers monta o socket de dentro da VM do Docker Desktop.
  export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="${TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE:-/var/run/docker.sock}"
fi
