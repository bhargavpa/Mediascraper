# AI Agent Guide (Mediascraper — Windows & macOS)

This repository (`Mediascraper`) contains two standalone subprojects that share VaultIndex visual design tokens and LAN M3U8 playlist conventions. When working from macOS or Windows with any AI assistant:

## 1. Repository Map
- `vault-index/` — **Exclusive to Archive.org**:
  - `vault-index/pc/`: Standalone HTML (`index.html`) + Python stdlib server (`server.py`, port `8765`), with `open-local.{bat,command}` and `open-lan.{bat,command}`. Leave Archive-only.
  - `vault-index/releases/`: Prebuilt release APKs (`VaultIndex-TV-v*.apk`, `VaultIndex-Mobile-v*.apk`) — refresh copies here whenever assembling updated release APKs.
  - `vault-index/android/`: Kotlin Android Gradle project (`namespace = com.vaultindex.tv`):
    - `app/src/main/`: Shared repository (`ArchiveRepository.kt`), HTTP Range proxy (`StreamProxyServer.kt`), `VaultViewModel.kt`, and shared playback engine core (`player/VaultMediaCore.kt`).
    - `app/src/tv/`: TV D-pad UI (`androidx.tv.material3`) -> `applicationId = com.vaultindex.tv`.
    - `app/src/mobile/`: Touch Material3 UI (`androidx.compose.material3`) -> `applicationId = com.vaultindex.mobile`.
- `vault-index-direct/` — **Multi-host Direct Scraper, Range Proxy & Binary MediaInfo**:
  - `vault-index-direct/pc/`: Modular Python stdlib engine (port `8780`):
    - `server.py`: `ThreadingHTTPServer`, `/api/search`, `/api/mine`, `/api/mediainfo`, `/proxy/<id>` (206 Range streaming, SSRF-guarded via `is_safe_public_url`), `/download/<id>`, `/api/playlists`.
    - `resolvers.py`: Concurrent host resolvers (`pixeldrain`, `gdrive`, `mediafire`, `onedrive`, `gofile`, `gdflix`, `opendir`, `archive`, `wikimedia`, `github_lists`), rank scorer, `TTLRegistry`, and **zero-config multi-host discovery** (`_search_public_web` → DuckDuckGo no-JS HTML endpoint, then public SearXNG fallback) so a plain text query surfaces Pixeldrain / Gofile / MediaFire / GDrive / OneDrive links without any API key. Keyless web engines are rate-limited, so a configured Brave / Google CSE / SearXNG key remains the most reliable indexer.
    - `mediainfo_probe.py`: Zero-dependency HTTP `Range` (`192 KB`) binary header parser for Matroska/EBML, MP4/ISOBMFF (with tail `moov` probe), FLAC, WAV, and MP3.
    - `index.html`: VaultIndex Screening Room Dark / Paper Light web UI.
    - `test_direct.py`: Unit + live server/MediaInfo/proxy integration tests.
  - `vault-index-direct/android/` *(future)*: Planned home for Android TV (`tv`) and Android Mobile (`mobile`) clients for `vault-index-direct`.

## 2. Verification Commands
- **VaultIndex Direct tests:**
  - macOS: `cd vault-index-direct/pc && python3 test_direct.py`
  - Windows: `cd vault-index-direct/pc && py -3 test_direct.py`
- **VaultIndex Android unit tests & release APKs:**
  - macOS: `cd vault-index/android && ./gradlew :app:testTvDebugUnitTest :app:testMobileDebugUnitTest :app:assembleTvRelease :app:assembleMobileRelease`
  - Windows: `cd vault-index/android && .\gradlew.bat :app:testTvDebugUnitTest :app:testMobileDebugUnitTest :app:assembleTvRelease :app:assembleMobileRelease`

## 3. Sync Workflow Between Windows & Mac
Always `git pull --rebase` before making edits, and `git add -A && git commit -m "..." && git push` after verifying changes so Windows and Mac stay synchronized. Keep build outputs, `local.properties`, and generated `playlists/` untracked per `.gitignore`.

## 4. Privacy & Security Posture (keep these guarantees)
- **No device identity leaves the machine.** Outbound requests send only a generic spoofed Chrome `User-Agent` (and `UA_API` for Wikimedia/GitHub APIs) plus the query/URL. No hostname, MAC, OS build, cookies, account, or local IP is transmitted.
- **No third-party assets at page load.** Both `index.html` files use system-font fallback stacks — the Google Fonts CDN links were removed, so opening the UI makes zero third-party requests (no IP/timing leak to Google).
- **SSRF guard on the proxy.** `/proxy/<id>` and `/download/<id>` call `resolvers.is_safe_public_url()` before fetching; private/loopback/link-local/metadata targets (`127.*`, `10.*`, `192.168.*`, `172.16-31.*`, `169.254.169.254`, `localhost`, `*.local`, non-http(s) schemes) are rejected with `403`.
- **No internal detail in error bodies.** Proxy failures return a generic message (never the upstream URL or exception text).
- **TLS is always verified** (`ssl.create_default_context()`); it is never disabled.
- **Secrets stay local.** Any Brave/Google/SearXNG keys live only in `config.json` on disk and are never logged or sent anywhere except the respective API they belong to.
- When adding resolvers or endpoints, never forward client headers upstream, never echo exceptions to clients, and always route new proxy fetches through `is_safe_public_url()`.
