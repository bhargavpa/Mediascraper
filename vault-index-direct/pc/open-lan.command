#!/bin/bash
cd "$(dirname "$0")"
if command -v lsof >/dev/null 2>&1; then
  lsof -ti :8780 | xargs kill -9 2>/dev/null || true
fi
echo "Starting VaultIndex Direct LAN Server (Wi-Fi streaming + M3U8 host) on port 8780 ..."
python3 server.py --port 8780 --lan --open
