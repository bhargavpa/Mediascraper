@echo off
cd /d "%~dp0"
echo Starting VaultIndex LAN server (accessible by Kodi/VLC on your Wi-Fi) on port 8765 ...
start "" "http://127.0.0.1:8765/"
py server.py --port 8765 --lan
