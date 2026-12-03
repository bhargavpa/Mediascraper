#!/bin/bash
cd "$(dirname "$0")"
echo "Starting VaultIndex Archive.org LAN Server on port 8765 ..."
python3 server.py --port 8765 --lan &
SERVER_PID=$!
sleep 0.5
open "http://127.0.0.1:8765/"
wait "$SERVER_PID"
