import Foundation

/// Queries Archive.org's Scrape + Metadata APIs, classifies files, ranks results,
/// and builds/parses M3U8 playlists. Pure Foundation (URLSession) — no third-party
/// dependencies. Privacy: sends only a generic User-Agent + the query. No account,
/// cookies, device ID, or local IP.
actor ArchiveRepository {
    static let shared = ArchiveRepository()

    private let session: URLSession
    var metadataCacheStore: [String: [ArchiveFile]] = [:]
    var searchCacheStore: [String: (resp: SearchResponse, at: Date)] = [:]
    let searchTTLValue: TimeInterval = 600

    private let userAgent = "VaultIndexMac/1.0 (Archive.org media browser)"

    init() {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 20
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        self.session = URLSession(configuration: cfg)
    }

    // MARK: - Format classification tables

    static let hqVideoFormats: Set<String> = [
        "Matroska", "h.264 HD", "h.264", "MPEG4", "MPEG2", "QuickTime",
        "AVI", "WebM", "Motion JPEG", "Apple ProRes", "DV", "Cinepack",
    ]
    static let losslessAudio: Set<String> = [
        "24bit Flac", "FLAC", "Flac", "WAVE", "Shorten", "SHN", "Apple Lossless", "AIFF", "APE", "WavPack",
    ]
    static let stdAudio: Set<String> = [
        "VBR MP3", "MP3", "128Kbps MP3", "64Kbps MP3", "Ogg Vorbis", "AAC", "M4A", "Opus",
    ]
    static let subtitleFormats: Set<String> = [
        "SubRip", "WebVTT", "Closed Caption Text", "SubViewer", "SubStation Alpha",
    ]

    nonisolated static func categorizePublic(format: String, name: String) -> FileCategory {
        let f = format
        let lower = name.lowercased()
        if hqVideoFormats.contains(f) || lower.hasSuffix(".mkv") || lower.hasSuffix(".mp4") || lower.hasSuffix(".m4v") || lower.hasSuffix(".webm") || lower.hasSuffix(".avi") || lower.hasSuffix(".mov") { return .video }
        if losslessAudio.contains(f) || stdAudio.contains(f) || lower.hasSuffix(".flac") || lower.hasSuffix(".mp3") || lower.hasSuffix(".wav") || lower.hasSuffix(".ogg") || lower.hasSuffix(".m4a") { return .audio }
        if subtitleFormats.contains(f) || lower.hasSuffix(".srt") || lower.hasSuffix(".vtt") || lower.hasSuffix(".ass") { return .subtitles }
        if lower.hasSuffix(".jpg") || lower.hasSuffix(".png") || lower.hasSuffix(".gif") || lower.hasSuffix(".jp2") { return .images }
        if lower.hasSuffix(".torrent") || f == "Metadata" || f == "Archive BitTorrent" { return .metadata }
        return .docsArchives
    }

    // MARK: - HTTP helper

    func getPublic(_ url: URL) async throws -> (Data, URLResponse) {
        var req = URLRequest(url: url)
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue("application/json, */*", forHTTPHeaderField: "Accept")
        return try await session.data(for: req)
    }
}
