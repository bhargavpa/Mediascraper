# AI Agent Guide (Windows & macOS)

This repository contains three related projects that share design tokens and M3U8 playlist conventions. When working from macOS or Windows with any AI assistant:

## 1. Repository Map
- `archive-org-scraper/` — Single-file frontend (`index.html`) + Python stdlib server (`server.py`, port `8765`). Leave standalone unless explicitly modifying the Archive-only app.
- `vaultindex-direct/` — Modular Python stdlib multi-host engine (port `8780`):
  - `server.py`: `ThreadingHTTPServer`, `/api/search`, `/api/mine`, `/api/mediainfo`, `/proxy/<id>` (206 Range streaming), `/download/<id>`, `/api/playlists`.
  - `resolvers.py`: Concurrent host resolvers (`pixeldrain`, `gdrive`, `mediafire`, `onedrive`, `gofile`, `gdflix`, `opendir`, `archive`, `wikimedia`, `github_lists`), rank scorer, and `TTLRegistry`.
  - `mediainfo_probe.py`: Zero-dependency HTTP `Range` (`192 KB`) binary header parser for Matroska/EBML, MP4/ISOBMFF (with tail `moov` probe), FLAC, WAV, and MP3.
  - `index.html`: VaultIndex Screening Room Dark / Paper Light web UI.
  - `test_direct.py`: Unit + live server/MediaInfo/proxy integration tests (`python3 test_direct.py` on macOS, `py -3 test_direct.py` on Windows).
- `vaultindex-tv/` — Kotlin Android Gradle app (`namespace = com.vaultindex.tv`):
  - `app/src/main/`: Shared repository (`ArchiveRepository.kt`), HTTP Range proxy (`StreamProxyServer.kt`), `VaultViewModel.kt`, and shared player engine core (`player/VaultMediaCore.kt`).
  - `app/src/tv/`: TV D-pad UI (`androidx.tv.material3`) -> `applicationId = com.vaultindex.tv`.
  - `app/src/mobile/`: Touch Material3 UI (`androidx.compose.material3`) -> `applicationId = com.vaultindex.mobile`.

## 2. Verification Commands
- Direct scraper tests:
  - macOS: `cd vaultindex-direct && python3 test_direct.py`
  - Windows: `cd vaultindex-direct && py -3 test_direct.py`
- Android unit tests & release builds:
  - macOS: `cd vaultindex-tv && ./gradlew :app:testTvDebugUnitTest :app:testMobileDebugUnitTest :app:assembleTvRelease :app:assembleMobileRelease`
  - Windows: `cd vaultindex-tv && .\gradlew.bat :app:testTvDebugUnitTest :app:testMobileDebugUnitTest :app:assembleTvRelease :app:assembleMobileRelease`

## 3. Sync Workflow Between Windows & Mac
Always `git pull --rebase` before making edits, and `git add -A && git commit -m "..." && git push` after verifying changes so Windows and Mac stay synchronized. Keep generated `.apk` files, `local.properties`, `build/`, and `playlists/` untracked per `.gitignore`.
