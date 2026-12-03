# VaultIndex for Mac

A native **SwiftUI** desktop client for the **Archive.org** media scraper, with a
**liquid-glass** interface inspired by Apple's macOS design language and the depth
of Stremio / Zaply. Same search-rank-inspect-collect workflow as the Android TV
and Mobile apps, re-imagined for the Mac.

## Features

- **Search & Rank** — queries Archive.org's advancedsearch API, scores results by
  title match + format quality + popularity, with scope filters (Movies, Audio,
  Books, Software) and multiple sort modes.
- **Detail & Files** — per-item file list from the Metadata API, grouped by
  category (Video / Audio / Subtitles / Images / Docs), with a "best stream"
  picker that prefers the highest-resolution original.
- **Built-in player** — AVKit video/audio playback in a glass overlay.
- **Collections** — build playlists of streams, export to `.m3u8`, import M3U/M3U8
  URLs (shared format with the Android apps and the LAN playlist servers).
- **Favorites** — save items for later.
- **Liquid-glass UI** — `.ultraThinMaterial` panels, vermilion accent gradient,
  ambient glow, spring animations, hover depth.

## Build & Run

Requires **Xcode 15+ / Swift 5.9+** on **macOS 13+**.

```bash
cd vault-index/macos/VaultIndex

# Quick run during development:
swift run

# Build a double-clickable .app bundle:
./build-app.sh
open VaultIndex.app

# Build a distributable DMG (drag-to-Applications installer):
./build-dmg.sh
open VaultIndex.dmg
```

### Installing from the DMG
1. Double-click `VaultIndex.dmg`.
2. Drag **VaultIndex** onto the **Applications** shortcut.
3. Launch from Applications. On first run, right-click → **Open** (the app is
   ad-hoc signed, not notarized, so Gatekeeper asks for confirmation once).

The `.app`/`.dmg` are ad-hoc signed, so they run locally without a developer
account. To ship widely, sign & notarize with a Developer ID.

## Architecture

```
Sources/VaultIndex/
├── Data/
│   ├── Models.swift                     # ArchiveItem, ArchiveFile, BucketTrack, enums
│   ├── ArchiveRepository.swift          # actor: HTTP + format classification
│   ├── ArchiveRepository+Search.swift   # advancedsearch + ranking
│   ├── ArchiveRepository+Files.swift    # metadata API + M3U8 build/parse
│   └── VaultStorage.swift               # atomic JSON persistence
└── UI/
    ├── VaultIndexApp.swift              # @main app + root + toast
    ├── VaultViewModel(+Actions).swift   # @MainActor observable state
    ├── SidebarView.swift                # glass navigation rail
    ├── PlayerOverlay.swift              # AVKit player
    ├── Design/Theme.swift               # liquid-glass tokens & modifiers
    ├── Search/                          # SearchView, ResultCard, FlowRow
    ├── Detail/DetailView.swift          # item files sheet
    ├── Buckets/CollectionsView.swift    # playlists + M3U8 import/export
    └── Settings/FavoritesAndSettings.swift
```

## Privacy & Security

Mirrors the rest of the Mediascraper repo's posture:

- **No account, no servers** — all state lives in `~/Library/Application Support/VaultIndex/`.
- **No device ID / fingerprint** — outbound requests send only a generic
  `User-Agent` and the query. No cookies, hostname, MAC, or local IP.
- **No third-party assets** — zero external requests at launch (system fonts only).
- **TLS always verified** on every Archive.org request.
- Archive.org is the only host contacted (search + metadata + media CDN).
