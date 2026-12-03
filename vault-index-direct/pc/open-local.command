#!/bin/bash
cd "$(dirname "$0")"
if command -v lsof >/dev/null 2>&1; then
  lsof -ti :8780 | xargs kill -9 2>/dev/null || true
fi
echo "Starting VaultIndex Direct on http://127.0.0.1:8780 ..."
python3 server.py --port 8780 --open
