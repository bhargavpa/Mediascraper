@echo off
setlocal
set "ROOT_DIR=%~dp0"
for %%I in ("%ROOT_DIR%..") do set "REPO_ROOT=%%~fI"
set "SERVER_DIR=%ROOT_DIR%server"
set "BIN_PATH=%SERVER_DIR%\target\release\device_hub.exe"

set "HOST=0.0.0.0"
if "%PORT%"=="" set "PORT=8790"
set "VAULTHUB_ROOT=%REPO_ROOT%"

if not exist "%BIN_PATH%" (
  echo Building VaultHub release binary...
  pushd "%SERVER_DIR%"
  cargo build --release
  popd
)

echo.
echo VaultHub LAN server starting on port %PORT%.
echo Open from phones/tablets using this PC's Wi-Fi IPv4 address (ipconfig):
echo   http://^<YOUR-IPv4^>:%PORT%
echo.
start "" "http://127.0.0.1:%PORT%"
"%BIN_PATH%"
