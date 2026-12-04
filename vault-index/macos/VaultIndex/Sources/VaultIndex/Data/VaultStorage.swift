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
    var favorites: [ArchiveItem] = []
    var recentSearches: [String] = []
    var settings: AppSettings = AppSettings()
}


/// Atomic JSON persistence to Application Support. Data never leaves the Mac.
final class VaultStorage {
    static let shared = VaultStorage()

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

    func save(_ state: PersistedState) {
        queue.async { [fileURL] in
            guard let data = try? JSONEncoder().encode(state) else { return }
            let tmp = fileURL.appendingPathExtension("tmp")
            try? data.write(to: tmp, options: .atomic)
            try? FileManager.default.replaceItemAt(fileURL, withItemAt: tmp)
        }
    }

    func exportBucketM3u8(_ bucket: StreamBucket) -> URL? {
        let dir = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first
            ?? fileURL.deletingLastPathComponent()
        let slug = bucket.slug.isEmpty ? Self.slugify(bucket.name) : bucket.slug
        let out = dir.appendingPathComponent("\(slug).m3u8")
        let text = ArchiveRepository.buildM3u8Text(bucket)
        try? text.data(using: .utf8)?.write(to: out)
        return out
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
