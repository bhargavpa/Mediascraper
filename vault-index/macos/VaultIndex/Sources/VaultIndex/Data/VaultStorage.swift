import Foundation

struct AppSettings: Codable {
    var preferredM3u8URL: String = ""
    var autoPlayBest: Bool = true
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
