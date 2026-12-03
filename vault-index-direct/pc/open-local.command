#!/bin/bash
cd "$(dirname "$0")"
echo "Starting VaultIndex Direct on http://127.0.0.1:8780 ..."
python3 server.py --port 8780 --open
