#!/bin/bash
cd "$(dirname "$0")"
echo "Starting VaultIndex Direct LAN Server (Wi-Fi streaming + M3U8 host) on port 8780 ..."
python3 server.py --port 8780 --lan --open
