# VaultHub — LAN Android TV & Device Discovery Hub

VaultHub is a cross-device responsive web app (phone, tablet, PC, Mac) backed by a fast Rust/Axum + Tokio ADB server (`device-hub/server`) and a 120Hz `d3motion-pro` UI (`device-hub/web/index.html`).

## Capabilities

- **Bluetooth-style Paired Device Registry:** Immediately shows previously seen Android TV / Fire TV / Google TV / Realme Stick / JioTV STB devices with custom aliases, model tags, and offline/online/unauthorized badges (`device-hub/data/devices.json`).
- **Instant ADB Subnet Discovery:** Sweeps the active LAN `/24` subnets concurrently alongside ARP entries, saved IPs, and active `adb devices` connections, reconciling duplicate IP entries via hardware serial (`ro.serialno`) and streaming live progress over SSE (`/api/events`).
- **Full Hardware & Software Inspector:** Runs a batched `adb shell` probe per device and presents System & OS, SoC/CPU/Thermals/RAM/Storage, Display/HDR/HDMI Audio Bitstream Formats/Codecs, Network (Wi-Fi/Ethernet, SSID, RSSI, DNS), Installed Apps (launch/uninstall), and Live Remote Control (D-pad + instant screenshot).
- **Universal 1-Click APK Push:** Auto-discovers `.apk` files across `device-hub/apks/`, `vault-index/releases/`, and `~/Downloads/` (parsed with `aapt2` when available), plus browser drag-and-drop upload and SSRF-safe public URL fetch. Install/update Stremio, Nuvio, BitChord, VyseTV, VaultIndex, or any APK onto one or multiple TVs simultaneously (`adb install -r -d`).

## Launchers

- **macOS (local only):** Double-click `open-local.command` → builds release binary if needed and opens `http://127.0.0.1:8790`.
- **macOS (LAN / Phone & Tablet access):** Double-click `open-lan.command` → binds `0.0.0.0:8790` and prints your local Wi-Fi URLs.
- **Windows:** Run `open-local.bat` or `open-lan.bat`.

### Environment Overrides

- `HOST` (default `0.0.0.0`)
- `PORT` (default `8790`)
- `ADB` (path to `adb` binary)
- `ADB_PORT` (default `5038` so it runs cleanly alongside Android Studio / system `adb` on `5037`)
- `AAPT2` (path to `aapt2` binary)
- `VAULTHUB_ROOT` (repo root for `device-hub/data`, `device-hub/apks`, and `vault-index/releases`)
