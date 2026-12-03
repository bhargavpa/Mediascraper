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
    - `server.py`: `ThreadingHTTPServer`, `/api/search`, `/api/mine`, `/api/mediainfo`, `/proxy/<id>` (206 Range streaming), `/download/<id>`, `/api/playlists`.
    - `resolvers.py`: Concurrent host resolvers (`pixeldrain`, `gdrive`, `mediafire`, `onedrive`, `gofile`, `gdflix`, `opendir`, `archive`, `wikimedia`, `github_lists`), rank scorer, and `TTLRegistry`.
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
