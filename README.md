# VaultIndex Suite

Cross-platform media search, direct-host mining, binary MediaInfo inspection, and Android TV / Android Mobile streaming apps.

## Projects Included

1. **`archive-org-scraper/`** — Archive.org search, multi-factor ranker, web preview, and LAN M3U8 playlist server (`port 8765`).
2. **`vaultindex-direct/`** — Direct-host search, URL/page/bulk link miner (**Pixeldrain, Google Drive, MediaFire, OneDrive, Gofile, GDFlix, Open Directories, Archive.org, Wikimedia, GitHub lists**), HTTP Range proxy, and pure-Python binary MediaInfo header inspector (`port 8780`).
3. **`vaultindex-tv/`** — Native Android & Android TV app in Jetpack Compose + LibVLC + Media3 ExoPlayer with two Gradle flavors:
   - `tv` (`com.vaultindex.tv`): D-pad TV interface (`tv-material`) for Android TV / Jio STB.
   - `mobile` (`com.vaultindex.mobile`): Touch-first Material3 interface for phones and tablets (e.g., Galaxy Tab S7).

---

## Quick Start on macOS (MacBook)

Requires **Python 3** (standard library only — no `pip install` needed).

### VaultIndex Direct (Multi-host + MediaInfo, Port 8780)
- Run in Terminal:
  ```bash
  cd vaultindex-direct
  chmod +x *.command
  ./open-local.command   # or ./open-lan.command for TV/tablet Wi-Fi access
  ```
  (After `chmod +x` or cloning with executable bit preserved, double-clicking `open-local.command` in Finder opens Terminal + your browser automatically.)

### VaultIndex Archive.org Scraper (Port 8765)
```bash
cd archive-org-scraper
chmod +x *.command
./open-local.command     # or ./open-lan.command
```

### Android / TV Builds (`vaultindex-tv/`)
Requires Android SDK (`ANDROID_HOME`) + JDK 17:
```bash
cd vaultindex-tv
./gradlew :app:testTvDebugUnitTest :app:testMobileDebugUnitTest
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
```

---

## Quick Start on Windows

- Double-click `vaultindex-direct\open-local.bat` (or `open-lan.bat`).
- Double-click `archive-org-scraper\open-local.bat` (or `open-lan.bat`).
- Build APKs: `cd vaultindex-tv && .\gradlew.bat :app:assembleTvRelease :app:assembleMobileRelease`.
