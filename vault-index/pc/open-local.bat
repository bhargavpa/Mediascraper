@echo off
cd /d "%~dp0"
echo Starting VaultIndex local server + live M3U8 playlist host at http://127.0.0.1:8765 ...
start "" "http://127.0.0.1:8765/"
py server.py --port 8765
