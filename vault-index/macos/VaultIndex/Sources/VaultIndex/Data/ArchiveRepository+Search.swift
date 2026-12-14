import Foundation

extension ArchiveRepository {

    // MARK: - Search (Archive.org advancedsearch API)

    func search(query: String, scope: MediaScope, sortMode: SortMode) async throws -> SearchResponse {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return SearchResponse(numFound: 0, items: [], latencyMs: 0) }
        let cacheKey = "\(q)|\(scope.rawValue)"
        if let hit = cachedSearch(cacheKey) { return hit }

        let started = Date()
        var clause = "(\(q))"
        if let filter = scope.solrFilter { clause += " AND \(filter)" }

        var comps = URLComponents(string: "https://archive.org/advancedsearch.php")!
        comps.queryItems = [
            URLQueryItem(name: "q", value: clause),
            URLQueryItem(name: "rows", value: "50"),
            URLQueryItem(name: "output", value: "json"),
            URLQueryItem(name: "sort[]", value: "downloads desc"),
        ]
        for field in ["identifier", "title", "mediatype", "creator", "year", "downloads", "item_size", "avg_rating", "num_reviews", "format", "collection"] {
            comps.queryItems?.append(URLQueryItem(name: "fl[]", value: field))
        }

        let (data, _) = try await getPublic(comps.url!)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let response = json?["response"] as? [String: Any]
        let numFound = (response?["numFound"] as? Int) ?? 0
        let docs = (response?["docs"] as? [[String: Any]]) ?? []

        var items = docs.compactMap { Self.parseDoc($0) }
        items = items.map { var c = $0; c.score = Self.scoreItem($0, query: q); return c }
        items = Self.sortItems(items, mode: sortMode)

        let resp = SearchResponse(numFound: numFound, items: items, latencyMs: Int(Date().timeIntervalSince(started) * 1000))
        storeSearch(cacheKey, resp)
        return resp
    }

    private static func parseDoc(_ d: [String: Any]) -> ArchiveItem? {
        guard let identifier = d["identifier"] as? String else { return nil }
        func stringList(_ v: Any?) -> [String] {
            if let a = v as? [String] { return a }
            if let s = v as? String { return [s] }
            return []
        }
        let title = (d["title"] as? String) ?? stringList(d["title"]).first ?? identifier
        return ArchiveItem(
            identifier: identifier,
            title: title,
            mediatype: (d["mediatype"] as? String) ?? "other",
            creator: (d["creator"] as? String) ?? stringList(d["creator"]).first ?? "",
            year: Int("\(d["year"] ?? "")") ?? 0,
            downloads: (d["downloads"] as? Int) ?? 0,
            itemSize: (d["item_size"] as? Int) ?? 0,
            avgRating: (d["avg_rating"] as? Double) ?? Double("\(d["avg_rating"] ?? "")") ?? 0,
            numReviews: (d["num_reviews"] as? Int) ?? 0,
            formats: stringList(d["format"]),
            collections: stringList(d["collection"])
        )
    }

    // MARK: - Ranking

    static func scoreItem(_ item: ArchiveItem, query: String) -> ScoreBreakdown {
        let tokens = query.lowercased().split(whereSeparator: { !$0.isLetter && !$0.isNumber }).map(String.init)
        let hay = item.title.lowercased()
        let matched = tokens.filter { hay.contains($0) }.count
        let match = tokens.isEmpty ? 0 : (Double(matched) / Double(tokens.count)) * 40.0
        let exact = hay == query.lowercased() ? 15.0 : 0
        let quality = item.formats.contains(where: { hqVideoFormats.contains($0) || losslessAudio.contains($0) }) ? 20.0 : 8.0
        let pop = item.downloads > 0 ? min(20.0, log10(Double(item.downloads)) * 4.0) : 0
        let rating = min(5.0, item.avgRating)
        let total = match + exact + quality + pop + rating
        return ScoreBreakdown(total: total, match: match + exact, quality: quality, popularity: pop)
    }

    nonisolated static func sortItems(_ items: [ArchiveItem], mode: SortMode) -> [ArchiveItem] {
        switch mode {
        case .composite: return items.sorted { $0.score.total > $1.score.total }
        case .titleMatch: return items.sorted { $0.score.match > $1.score.match }
        case .quality: return items.sorted { $0.score.quality > $1.score.quality }
        case .downloads: return items.sorted { $0.downloads > $1.downloads }
        case .rating: return items.sorted { $0.avgRating > $1.avgRating }
        case .size: return items.sorted { $0.itemSize > $1.itemSize }
        case .yearDesc: return items.sorted { $0.year > $1.year }
        }
    }

    nonisolated static func pickBestPlayableFile(_ files: [ArchiveFile], preferAVKitCompatible: Bool = false) -> ArchiveFile? {
        let playable = files.filter { ($0.category == .video || $0.category == .audio) && !$0.name.lowercased().hasSuffix(".gif") }
        guard !playable.isEmpty else { return nil }
        let avkitExts = [".mp4", ".m4v", ".mov", ".m3u8", ".mp3", ".m4a", ".aac", ".wav", ".flac"]
        let avkitPool = preferAVKitCompatible
            ? playable.filter { f in let l = f.name.lowercased(); return avkitExts.contains { l.hasSuffix($0) } }
            : []
        let candidates = avkitPool.isEmpty ? playable : avkitPool
        let originals = candidates.filter { $0.source == "original" }
        let pool = originals.isEmpty ? candidates : originals
        return pool.max { a, b in
            let aPix = a.width * a.height
            let bPix = b.width * b.height
            if aPix != bPix { return aPix < bPix }
            let aDisc = ArchiveRepository.detectDiscKind(name: a.name, format: a.format) != nil ? 1 : 0
            let bDisc = ArchiveRepository.detectDiscKind(name: b.name, format: b.format) != nil ? 1 : 0
            if aDisc != bDisc && a.sizeBytes == b.sizeBytes { return aDisc < bDisc }
            return a.sizeBytes < b.sizeBytes
        }
    }

    nonisolated static func filterSearchResults(_ items: [ArchiveItem], sourceFilter: FileSourceFilter) -> [ArchiveItem] {
        switch sourceFilter {
        case .all: return items
        case .original: return items.filter { $0.isOriginalPreferred }
        case .derivative: return items.filter { !$0.isOriginalPreferred }
        }
    }

    nonisolated static func pickSubtitleURLs(_ files: [ArchiveFile]) -> [String] {
        files.filter { $0.category == .subtitles }.map { $0.downloadURL }
    }

    // MARK: - Autocomplete suggestions (title-only, fast)

    func suggestTitles(_ partial: String, scope: MediaScope) async -> [String] {
        let p = partial.trimmingCharacters(in: .whitespacesAndNewlines)
        guard p.count >= 2 else { return [] }
        var clause = "(title:(\(p)*) OR title:(\(p)))"
        if let filter = scope.solrFilter { clause += " AND \(filter)" }
        var comps = URLComponents(string: "https://archive.org/advancedsearch.php")!
        comps.queryItems = [
            URLQueryItem(name: "q", value: clause),
            URLQueryItem(name: "rows", value: "8"),
            URLQueryItem(name: "output", value: "json"),
            URLQueryItem(name: "sort[]", value: "downloads desc"),
            URLQueryItem(name: "fl[]", value: "title"),
        ]
        guard let url = comps.url else { return [] }
        do {
            let (data, _) = try await getPublic(url)
            let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
            let docs = ((json?["response"] as? [String: Any])?["docs"] as? [[String: Any]]) ?? []
            var seen = Set<String>()
            var out: [String] = []
            for d in docs {
                let t: String
                if let s = d["title"] as? String { t = s }
                else if let a = d["title"] as? [String], let f = a.first { t = f }
                else { continue }
                let clean = t.trimmingCharacters(in: .whitespacesAndNewlines)
                if !clean.isEmpty, seen.insert(clean.lowercased()).inserted {
                    out.append(clean)
                }
            }
            return out
        } catch {
            return []
        }
    }
}

