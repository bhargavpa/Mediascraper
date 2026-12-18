#!/bin/zsh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$ROOT_DIR/.." && pwd)"
SERVER_DIR="$ROOT_DIR/server"
BIN_PATH="$SERVER_DIR/target/release/device_hub"

export HOST="127.0.0.1"
export PORT="${PORT:-8790}"
export VAULTHUB_ROOT="$REPO_ROOT"

if [ ! -x "$BIN_PATH" ] || find "$SERVER_DIR/src" "$ROOT_DIR/web" -type f -newer "$BIN_PATH" | grep -q .; then
  echo "Building VaultHub release binary..."
  (cd "$SERVER_DIR" && cargo build --release)
fi

if lsof -iTCP:"$PORT" -sTCP:LISTEN -t >/dev/null 2>&1; then
  echo "VaultHub already running on http://127.0.0.1:$PORT — opening browser."
  open "http://127.0.0.1:$PORT"
  exit 0
fi

(sleep 0.9 && open "http://127.0.0.1:$PORT") &
exec "$BIN_PATH"
