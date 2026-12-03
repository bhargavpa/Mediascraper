@echo off
cd /d "%~dp0"
echo Starting VaultIndex Direct on http://127.0.0.1:8780 ...
py -3 server.py --port 8780 --open
