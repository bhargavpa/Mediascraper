@echo off
cd /d "%~dp0"
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":8780 " ^| findstr "LISTENING"') do taskkill /F /PID %%a >nul 2>&1
echo Starting VaultIndex Direct on http://127.0.0.1:8780 ...
py -3 server.py --port 8780 --open
