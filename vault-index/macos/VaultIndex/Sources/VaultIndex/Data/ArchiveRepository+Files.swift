import Foundation

extension ArchiveRepository {

    // MARK: - Cache helpers (actor-isolated)

    func cachedSearch(_ key: String) -> SearchResponse? {
        if let hit = searchCacheStore[key], Date().timeIntervalSince(hit.at) < searchTTLValue {
            return hit.resp
        }
        return nil
    }
    func storeSearch(_ key: String, _ resp: SearchResponse) {
        searchCacheStore[key] = (resp, Date())
    }

    // MARK: - Item files (Metadata API)

    func fetchItemFiles(_ identifier: String) async throws -> [ArchiveFile] {
        if let cached = metadataCacheStore[identifier] { return cached }
        let url = URL(string: "https://archive.org/metadata/\(identifier)")!
        let (data, _) = try await getPublic(url)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let server = (json?["server"] as? String) ?? "archive.org"
        let dir = (json?["dir"] as? String) ?? "/\(identifier)"
        let rawFiles = (json?["files"] as? [[String: Any]]) ?? []
        var files: [ArchiveFile] = []
        for f in rawFiles {
            guard let name = f["name"] as? String else { continue }
            let format = (f["format"] as? String) ?? ""
            let size = Int("\(f["size"] ?? "0")") ?? 0
            let source = (f["source"] as? String) ?? "derivative"
            let width = Int("\(f["width"] ?? "0")") ?? 0
            let height = Int("\(f["height"] ?? "0")") ?? 0
            let lengthStr = (f["length"] as? String) ?? ""
            let encodedName = name.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? name
            let downloadURL = "https://\(server)\(dir)/\(encodedName)"
            files.append(ArchiveFile(
                name: name,
                format: format,
                source: source,
                sizeBytes: size,
                width: width,
                height: height,
                durationLabel: lengthStr,
                category: Self.categorizePublic(format: format, name: name),
                downloadURL: downloadURL,
                title: (f["title"] as? String) ?? ""
            ))
        }
        metadataCacheStore[identifier] = files
        return files
    }

    func cachedItemFiles(_ identifier: String) -> [ArchiveFile]? { metadataCacheStore[identifier] }

    // MARK: - M3U8

    nonisolated static func buildM3u8Text(_ bucket: StreamBucket) -> String {
        var out = "#EXTM3U\n"
        for t in bucket.tracks {
            out += "#EXTINF:\(t.durationSec),\(t.title)\n\(t.url)\n"
        }
        return out
    }

    nonisolated static func parseM3u(_ text: String) -> [BucketTrack] {
        var tracks: [BucketTrack] = []
        var pendingTitle = ""
        var pendingDuration = -1
        for rawLine in text.split(separator: "\n", omittingEmptySubsequences: false) {
            let line = rawLine.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("#EXTINF:") {
                let info = line.dropFirst("#EXTINF:".count)
                if let comma = info.firstIndex(of: ",") {
                    pendingDuration = Int(info[..<comma].split(separator: " ").first.map(String.init) ?? "-1") ?? -1
                    pendingTitle = String(info[info.index(after: comma)...])
                }
            } else if !line.isEmpty && !line.hasPrefix("#") {
                tracks.append(BucketTrack(
                    id: "t_\(UUID().uuidString)",
                    title: pendingTitle.isEmpty ? line : pendingTitle,
                    url: line,
                    durationSec: pendingDuration
                ))
                pendingTitle = ""
                pendingDuration = -1
            }
        }
        return tracks
    }

    func importM3uFromURL(_ urlStr: String) async throws -> [BucketTrack] {
        guard let url = URL(string: urlStr) else { return [] }
        let (data, _) = try await getPublic(url)
        return Self.parseM3u(String(decoding: data, as: UTF8.self))
    }
}
