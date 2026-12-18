#!/bin/zsh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$ROOT_DIR/.." && pwd)"
SERVER_DIR="$ROOT_DIR/server"
BIN_PATH="$SERVER_DIR/target/release/device_hub"

export HOST="0.0.0.0"
export PORT="${PORT:-8790}"
export VAULTHUB_ROOT="$REPO_ROOT"

if [ ! -x "$BIN_PATH" ] || find "$SERVER_DIR/src" "$ROOT_DIR/web" -type f -newer "$BIN_PATH" | grep -q .; then
  echo "Building VaultHub release binary..."
  (cd "$SERVER_DIR" && cargo build --release)
fi

echo ""
echo "VaultHub LAN endpoints (open on any phone/tablet/PC on Wi-Fi):"
echo "  • http://127.0.0.1:$PORT"
for iface in en0 en1 en2 en3 bridge0; do
  ip="$(ipconfig getifaddr "$iface" 2>/dev/null || true)"
  if [ -n "$ip" ]; then
    echo "  • http://$ip:$PORT  ($iface)"
  fi
done
echo ""

if lsof -iTCP:"$PORT" -sTCP:LISTEN -t >/dev/null 2>&1; then
  echo "VaultHub is already listening on port $PORT — opening browser."
  open "http://127.0.0.1:$PORT"
  exit 0
fi

(sleep 0.9 && open "http://127.0.0.1:$PORT") &
exec "$BIN_PATH"
