import Foundation
import AppKit

enum AppTheme: String, Codable, CaseIterable {
    case dark, paper
    var label: String { self == .dark ? "Dark" : "Paper" }
    var symbol: String { self == .dark ? "moon.stars.fill" : "sun.max.fill" }
}

enum ViewMode: String, Codable, CaseIterable, Identifiable {
    case grid, largeGrid, list, detailedList
    var id: String { rawValue }
    var label: String {
        switch self {
        case .grid: return "Grid"
        case .largeGrid: return "Large Grid"
        case .list: return "List"
        case .detailedList: return "Detailed List"
        }
    }
    var symbol: String {
        switch self {
        case .grid: return "square.grid.2x2"
        case .largeGrid: return "square.grid.3x3"
        case .list: return "list.bullet"
        case .detailedList: return "list.bullet.rectangle"
        }
    }
}

enum PlayerEngine: String, Codable, CaseIterable, Identifiable {
    case builtIn, builtInVLC, builtInAVKit, iina, vlc, kodi, mpv, infuse, quicktime
    var id: String { rawValue }

    var isBuiltIn: Bool {
        self == .builtIn || self == .builtInVLC || self == .builtInAVKit
    }

    var label: String {
        switch self {
        case .builtIn: return "Built-in (Auto: VLC + AVKit)"
        case .builtInVLC: return "Built-in (VLC — All Formats)"
        case .builtInAVKit: return "Built-in (AVKit — Apple)"
        case .iina: return "IINA"
        case .vlc: return "VLC (External App)"
        case .kodi: return "Kodi"
        case .mpv: return "mpv"
        case .infuse: return "Infuse"
        case .quicktime: return "QuickTime Player"
        }
    }

    var symbol: String {
        switch self {
        case .builtIn: return "sparkles.tv"
        case .builtInVLC: return "cone.fill"
        case .builtInAVKit: return "play.rectangle.fill"
        case .iina: return "play.tv"
        case .vlc: return "cone"
        case .kodi: return "tv"
        case .mpv: return "terminal"
        case .infuse: return "film.stack"
        case .quicktime: return "play.circle"
        }
    }

    var bundleIDs: [String] {
        switch self {
        case .builtIn, .builtInVLC, .builtInAVKit: return []
        case .iina: return ["com.colliderli.iina"]
        case .vlc: return ["org.videolan.vlc"]
        case .kodi: return ["org.xbmc.kodi"]
        case .mpv: return ["io.mpv"]
        case .infuse: return ["com.firecore.infuse"]
        case .quicktime: return ["com.apple.QuickTimePlayerX"]
        }
    }

    var appPaths: [String] {
        switch self {
        case .builtIn, .builtInVLC, .builtInAVKit: return []
        case .iina: return ["/Applications/IINA.app"]
        case .vlc: return ["/Applications/VLC.app"]
        case .kodi: return ["/Applications/Kodi.app"]
        case .mpv: return ["/Applications/mpv.app"]
        case .infuse: return ["/Applications/Infuse.app"]
        case .quicktime: return ["/System/Applications/QuickTime Player.app", "/Applications/QuickTime Player.app"]
        }
    }

    var cliPaths: [String] {
        self == .mpv ? ["/opt/homebrew/bin/mpv", "/usr/local/bin/mpv"] : []
    }

    var installedAppURL: URL? {
        for bid in bundleIDs {
            if let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: bid) { return url }
        }
        for path in appPaths where FileManager.default.fileExists(atPath: path) {
            return URL(fileURLWithPath: path)
        }
        return nil
    }

    var installedCLIPath: String? {
        cliPaths.first { FileManager.default.isExecutableFile(atPath: $0) }
    }

    var isInstalled: Bool {
        isBuiltIn || installedAppURL != nil || installedCLIPath != nil
    }

    static var externalPlayers: [PlayerEngine] { [.iina, .vlc, .kodi, .mpv, .infuse, .quicktime] }
}

struct AppSettings: Codable {
    var preferredM3u8URL: String = ""
    var autoPlayBest: Bool = true
    var viewMode: ViewMode = .grid
    var theme: AppTheme = .dark
    var preferredPlayer: PlayerEngine = .builtIn
    var enableStreamBooster: Bool = true

    init() {}

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        preferredM3u8URL = try c.decodeIfPresent(String.self, forKey: .preferredM3u8URL) ?? ""
        autoPlayBest = try c.decodeIfPresent(Bool.self, forKey: .autoPlayBest) ?? true
        viewMode = try c.decodeIfPresent(ViewMode.self, forKey: .viewMode) ?? .grid
        theme = try c.decodeIfPresent(AppTheme.self, forKey: .theme) ?? .dark
        preferredPlayer = try c.decodeIfPresent(PlayerEngine.self, forKey: .preferredPlayer) ?? .builtIn
        enableStreamBooster = try c.decodeIfPresent(Bool.self, forKey: .enableStreamBooster) ?? true
    }
}

struct PersistedState: Codable {
    var buckets: [StreamBucket] = [
        StreamBucket(id: "default", name: "My Collection", slug: "my-collection")
    ]
    var activeBucketID: String = "default"
    var folders: [MediaFolder] = []
    var activeFolderID: String? = nil
    var curatedSeedVersion: Int = 0
    var favorites: [ArchiveItem] = []
    var recentSearches: [String] = []
    var resumePositionsMs: [String: Int64] = [:]
    var settings: AppSettings = AppSettings()

    init() {}

    enum CodingKeys: String, CodingKey {
        case buckets
        case activeBucketID, activeBucketId
        case folders
        case activeFolderID, activeFolderId
        case curatedSeedVersion
        case favorites
        case recentSearches
        case resumePositionsMs
        case settings
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        buckets = (try? c.decode([StreamBucket].self, forKey: .buckets)) ?? [
            StreamBucket(id: "default", name: "My Collection", slug: "my-collection")
        ]
        activeBucketID = (try? c.decode(String.self, forKey: .activeBucketID))
            ?? (try? c.decode(String.self, forKey: .activeBucketId))
            ?? "default"
        folders = (try? c.decode([MediaFolder].self, forKey: .folders)) ?? []
        activeFolderID = (try? c.decodeIfPresent(String.self, forKey: .activeFolderID))
            ?? (try? c.decodeIfPresent(String.self, forKey: .activeFolderId))
        curatedSeedVersion = (try? c.decode(Int.self, forKey: .curatedSeedVersion)) ?? 0
        favorites = (try? c.decode([ArchiveItem].self, forKey: .favorites)) ?? []
        recentSearches = (try? c.decode([String].self, forKey: .recentSearches)) ?? []
        resumePositionsMs = (try? c.decode([String: Int64].self, forKey: .resumePositionsMs)) ?? [:]
        settings = (try? c.decode(AppSettings.self, forKey: .settings)) ?? AppSettings()
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(buckets, forKey: .buckets)
        try c.encode(activeBucketID, forKey: .activeBucketID)
        try c.encode(folders, forKey: .folders)
        try c.encodeIfPresent(activeFolderID, forKey: .activeFolderID)
        try c.encode(curatedSeedVersion, forKey: .curatedSeedVersion)
        try c.encode(favorites, forKey: .favorites)
        try c.encode(recentSearches, forKey: .recentSearches)
        try c.encode(resumePositionsMs, forKey: .resumePositionsMs)
        try c.encode(settings, forKey: .settings)
    }
}

/// Atomic JSON persistence to Application Support + Android-compatible backup import/export. Data never leaves the Mac.
final class VaultStorage {
    static let shared = VaultStorage()
    static let curatedSeedVersionTarget = 2

    private let fileURL: URL
    private let queue = DispatchQueue(label: "vaultindex.storage")

    init() {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        let dir = base.appendingPathComponent("VaultIndex", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        self.fileURL = dir.appendingPathComponent("state.json")
    }

    func load() -> PersistedState {
        guard let data = try? Data(contentsOf: fileURL),
              var parsed = try? JSONDecoder().decode(PersistedState.self, from: data)
        else { return PersistedState() }
        if parsed.buckets.isEmpty {
            parsed.buckets = [StreamBucket(id: "default", name: "My Collection", slug: "my-collection")]
            parsed.activeBucketID = "default"
        }
        return parsed
    }

    func loadAndSeed() -> PersistedState {
        var state = load()
        if state.curatedSeedVersion < Self.curatedSeedVersionTarget {
            let curated = loadCuratedFoldersAsset()
            if !curated.isEmpty {
                state = mergeCuratedFolders(state: state, curated: curated)
                save(state)
            }
        }
        return state
    }

    func loadCuratedFoldersAsset() -> [MediaFolder] {
        let candidates: [URL?] = [
            Bundle.main.url(forResource: "curated_folders", withExtension: "json"),
            Bundle.main.resourceURL?.appendingPathComponent("curated_folders.json"),
            Bundle.module.url(forResource: "curated_folders", withExtension: "json"),
            Bundle.module.url(forResource: "curated_folders", withExtension: "json", subdirectory: "Resources")
        ]
        for url in candidates.compactMap({ $0 }) {
            if let data = try? Data(contentsOf: url),
               let parsed = try? JSONDecoder().decode([MediaFolder].self, from: data),
               !parsed.isEmpty {
                return parsed
            }
        }
        return []
    }

    func mergeCuratedFolders(state: PersistedState, curated: [MediaFolder]) -> PersistedState {
        guard !curated.isEmpty else { return state }
        let curatedIds = Set(curated.map(\.id))
        let customFolders = state.folders.filter { !curatedIds.contains($0.id) && !$0.id.hasPrefix("curated_") }
        var next = state
        next.folders = curated + customFolders
        next.curatedSeedVersion = Self.curatedSeedVersionTarget
        return next
    }

    func save(_ state: PersistedState) {
        queue.async { [fileURL] in
            guard let data = try? JSONEncoder().encode(state) else { return }
            let tmp = fileURL.appendingPathExtension("tmp")
            try? data.write(to: tmp, options: .atomic)
            try? FileManager.default.replaceItemAt(fileURL, withItemAt: tmp)
        }
    }

    func exportBucketM3u8(_ bucket: StreamBucket) -> URL? {
        exportTracksM3u8(slugBase: bucket.slug.isEmpty ? Self.slugify(bucket.name) : bucket.slug, name: bucket.name, tracks: bucket.tracks)
    }

    func exportTracksM3u8(slugBase: String, name: String, tracks: [BucketTrack]) -> URL? {
        let dir = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first
            ?? fileURL.deletingLastPathComponent()
        let slug = slugBase.isEmpty ? Self.slugify(name) : slugBase
        let out = dir.appendingPathComponent("\(slug).m3u8")
        let bucket = StreamBucket(id: "export", name: name, slug: slug, tracks: tracks)
        let text = ArchiveRepository.buildM3u8Text(bucket)
        try? text.data(using: .utf8)?.write(to: out)
        return out
    }

    /// Exports in Android TV `PersistedVaultState` JSON schema (`vaultindex_backup.json`) so Jio STB / Realme TV can import directly.
    func exportAndroidBackup(_ state: PersistedState, to destination: URL? = nil) -> URL? {
        let dir = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first
            ?? fileURL.deletingLastPathComponent()
        let target = destination ?? dir.appendingPathComponent("vaultindex_backup.json")

        func encodeTrack(_ t: BucketTrack) -> [String: Any] {
            [
                "id": t.id,
                "title": t.title,
                "url": t.url,
                "durationSec": t.durationSec,
                "format": t.format,
                "category": t.category.androidRawValue,
                "source": t.source,
                "identifier": t.identifier,
                "logoUrl": t.logoURL,
                "subtitleUrls": t.subtitleURLs
            ]
        }

        let bucketsJson: [[String: Any]] = state.buckets.map { b in
            [
                "id": b.id,
                "name": b.name,
                "slug": b.slug,
                "tracks": b.tracks.map(encodeTrack)
            ]
        }
        let foldersJson: [[String: Any]] = state.folders.map { f in
            var dict: [String: Any] = [
                "id": f.id,
                "name": f.name,
                "tracks": f.tracks.map(encodeTrack)
            ]
            dict["parentId"] = f.parentId ?? NSNull()
            return dict
        }

        let favData = (try? JSONEncoder().encode(state.favorites)) ?? Data("[]".utf8)
        let favAny = (try? JSONSerialization.jsonObject(with: favData)) ?? []

        let payload: [String: Any] = [
            "buckets": bucketsJson,
            "activeBucketId": state.activeBucketID,
            "folders": foldersJson,
            "activeFolderId": state.activeFolderID ?? NSNull(),
            "curatedSeedVersion": state.curatedSeedVersion,
            "favorites": favAny,
            "recentSearches": state.recentSearches,
            "resumePositionsMs": state.resumePositionsMs,
            "settings": [
                "defaultPlayer": state.settings.preferredPlayer == .builtInVLC ? "LIBVLC" : "EXOPLAYER",
                "passthroughMode": "AUTO_PASSTHROUGH",
                "preferredLanM3u8Url": state.settings.preferredM3u8URL,
                "deepScrapeEnabled": false,
                "useStreamBoosterProxy": state.settings.enableStreamBooster,
                "themeMode": state.settings.theme == .dark ? "DARK" : "LIGHT",
                "dynamicColor": false,
                "viewMode": state.settings.viewMode == .detailedList ? "DETAILED_LIST" : (state.settings.viewMode == .list ? "LIST" : "GRID")
            ]
        ]

        guard let data = try? JSONSerialization.data(withJSONObject: payload, options: []) else { return nil }
        do {
            try data.write(to: target, options: .atomic)
            return target
        } catch {
            return nil
        }
    }

    /// Imports an Android `vaultindex_backup.json` (or Mac `state.json`), preserving valid Mac settings while syncing buckets, folders, favorites & recent searches.
    func importBackup(from sourceURL: URL, currentSettings: AppSettings) -> PersistedState? {
        guard let data = try? Data(contentsOf: sourceURL),
              var parsed = try? JSONDecoder().decode(PersistedState.self, from: data)
        else { return nil }

        if parsed.buckets.isEmpty {
            parsed.buckets = [StreamBucket(id: "default", name: "My TV Bucket", slug: "my-tv-bucket")]
            parsed.activeBucketID = "default"
        }
        // Keep Mac-specific player/booster settings intact while optionally syncing theme/viewMode/m3u8 URL if present in Android backup.
        var mergedSettings = currentSettings
        if let rawObj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let s = rawObj["settings"] as? [String: Any] {
            if let m3u = s["preferredLanM3u8Url"] as? String, !m3u.isEmpty {
                mergedSettings.preferredM3u8URL = m3u
            }
            if let booster = s["useStreamBoosterProxy"] as? Bool {
                mergedSettings.enableStreamBooster = booster
            }
            if let themeStr = s["themeMode"] as? String {
                mergedSettings.theme = themeStr.uppercased() == "LIGHT" ? .paper : .dark
            }
            if let vmStr = s["viewMode"] as? String {
                switch vmStr.uppercased() {
                case "GRID": mergedSettings.viewMode = .grid
                case "LIST": mergedSettings.viewMode = .list
                case "DETAILED_LIST": mergedSettings.viewMode = .detailedList
                default: break
                }
            }
        }
        parsed.settings = mergedSettings

        if parsed.folders.isEmpty || parsed.curatedSeedVersion < Self.curatedSeedVersionTarget {
            let curated = loadCuratedFoldersAsset()
            if !curated.isEmpty {
                parsed = mergeCuratedFolders(state: parsed, curated: curated)
            }
        }
        save(parsed)
        return parsed
    }

    static func slugify(_ name: String) -> String {
        let lowered = name.lowercased()
        let cleaned = lowered.map { ch -> Character in
            (ch.isLetter || ch.isNumber || ch == "-" || ch == "_") ? ch : "-"
        }
        let s = String(cleaned).trimmingCharacters(in: CharacterSet(charactersIn: "-_"))
        return s.isEmpty ? "collection" : String(s.prefix(64))
    }
}
