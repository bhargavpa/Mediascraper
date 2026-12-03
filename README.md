# Mediascraper

Cross-platform media scraping, direct-host resolution, binary MediaInfo inspection, and Android TV / Android Mobile streaming suite.

## Repository Structure

### 1. `vault-index/` (Exclusive to Archive.org)
- **`vault-index/pc/`** — PC & macOS web search, composite ranker, web preview, and LAN M3U8 playlist server (`port 8765`).
- **`vault-index/releases/`** — Prebuilt ready-to-install APKs (`VaultIndex-TV-v2.1.0.apk` & `VaultIndex-Mobile-v2.1.0.apk`) so you can install directly on Jio STB, Android TV, phones, or tablets without recompiling.
- **`vault-index/android/`** — Native Android & Android TV app (Jetpack Compose + LibVLC + Media3 ExoPlayer + HTTP Range read-ahead proxy) with two Gradle flavors:
  - `tv` (`com.vaultindex.tv`): D-pad Android TV / Jio STB UI.
  - `mobile` (`com.vaultindex.mobile`): Touch-first Material3 phone & tablet UI.

### 2. `vault-index-direct/` (Multi-Host Direct Scraper & MediaInfo)
- **`vault-index-direct/pc/`** — PC & macOS multi-host search, URL/folder/bulk link miner (**Pixeldrain, Google Drive, MediaFire, OneDrive, Gofile, GDFlix, Open Directories, Archive.org, Wikimedia, GitHub lists**), HTTP `206` Range streaming proxy, and pure-Python binary MediaInfo header inspector (`port 8780`).
- *(Reserved for `vault-index-direct/android/` when Android TV & Android Mobile apps are added.)*

---

## Quick Start on macOS (MacBook)

Requires **Python 3** (stdlib only — zero `pip install` needed).

### VaultIndex Direct (`port 8780`)
```bash
cd vault-index-direct/pc
./open-local.command     # or ./open-lan.command for TV / tablet Wi-Fi streaming
```

### VaultIndex (`Archive.org`, `port 8765`)
```bash
cd vault-index/pc
./open-local.command     # or ./open-lan.command
```

### Android TV & Mobile APKs (`vault-index/android/`)
Requires Android SDK (`ANDROID_HOME`) + JDK 17:
```bash
cd vault-index/android
./gradlew :app:testTvDebugUnitTest :app:testMobileDebugUnitTest
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
```

---

## Quick Start on Windows

- **VaultIndex Direct (Multi-host + MediaInfo):** Double-click `vault-index-direct\pc\open-local.bat` (or `open-lan.bat`).
- **VaultIndex (`Archive.org`):** Double-click `vault-index\pc\open-local.bat` (or `open-lan.bat`).
- **Android Builds:** `cd vault-index\android && .\gradlew.bat :app:assembleTvRelease :app:assembleMobileRelease`.
