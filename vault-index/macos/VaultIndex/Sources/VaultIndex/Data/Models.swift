import Foundation

// MARK: - Enums ported from the Android app

enum MediaScope: String, CaseIterable, Identifiable, Codable {
    case all, movies, audio, texts, software
    var id: String { rawValue }
    var label: String {
        switch self {
        case .all: return "All Media"
        case .movies: return "Movies & Video"
        case .audio: return "Audio & Lossless"
        case .texts: return "Books & Texts"
        case .software: return "Software & ISOs"
        }
    }
    /// Archive.org Solr filter clause.
    var solrFilter: String? {
        switch self {
        case .all: return nil
        case .movies: return "mediatype:(movies)"
        case .audio: return "mediatype:(audio OR etree)"
        case .texts: return "mediatype:(texts)"
        case .software: return "mediatype:(software)"
        }
    }
    var symbol: String {
        switch self {
        case .all: return "square.grid.2x2"
        case .movies: return "film"
        case .audio: return "music.note"
        case .texts: return "book"
        case .software: return "opticaldiscdrive"
        }
    }
}

enum SortMode: String, CaseIterable, Identifiable, Codable {
    case composite, titleMatch, quality, downloads, rating, size, yearDesc
    var id: String { rawValue }
    var label: String {
        switch self {
        case .composite: return "Composite Rank"
        case .titleMatch: return "Title Match"
        case .quality: return "Best Quality"
        case .downloads: return "Most Downloaded"
        case .rating: return "Highest Rated"
        case .size: return "Largest Size"
        case .yearDesc: return "Year (Newest)"
        }
    }
}

enum FileCategory: String, Codable, CaseIterable, Identifiable {
    case video, audio, subtitles, images, docsArchives, metadata
    var id: String { rawValue }
    var label: String {
        switch self {
        case .video: return "Video"
        case .audio: return "Audio"
        case .subtitles: return "Subtitles"
        case .images: return "Images"
        case .docsArchives: return "Docs & Archives"
        case .metadata: return "Metadata & Torrents"
        }
    }
    var symbol: String {
        switch self {
        case .video: return "film.stack"
        case .audio: return "waveform"
        case .subtitles: return "captions.bubble"
        case .images: return "photo"
        case .docsArchives: return "doc.zipper"
        case .metadata: return "info.circle"
        }
    }
}

// MARK: - Core models

struct ScoreBreakdown: Codable, Hashable {
    var total: Double = 0
    var match: Double = 0
    var quality: Double = 0
    var popularity: Double = 0
}

struct ArchiveItem: Codable, Identifiable, Hashable {
    var identifier: String
    var title: String
    var mediatype: String = "other"
    var creator: String = ""
    var description: String = ""
    var year: Int = 0
    var downloads: Int = 0
    var itemSize: Int = 0
    var avgRating: Double = 0
    var numReviews: Int = 0
    var formats: [String] = []
    var collections: [String] = []
    var score: ScoreBreakdown = ScoreBreakdown()

    var id: String { identifier }
    var thumbnailURL: URL? { URL(string: "https://archive.org/services/img/\(identifier)") }
}

struct ArchiveFile: Codable, Identifiable, Hashable {
    var name: String
    var format: String
    var source: String
    var sizeBytes: Int
    var width: Int = 0
    var height: Int = 0
    var durationSec: Int = -1
    var durationLabel: String = ""
    var bitrate: String = ""
    var category: FileCategory = .docsArchives
    var downloadURL: String
    var title: String = ""

    var id: String { downloadURL }
}

struct BucketTrack: Codable, Identifiable, Hashable {
    var id: String
    var title: String
    var url: String
    var durationSec: Int = -1
    var format: String = "Stream"
    var category: FileCategory = .video
    var identifier: String = ""
    var logoURL: String = ""
    var subtitleURLs: [String] = []
}

struct StreamBucket: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var slug: String
    var tracks: [BucketTrack] = []
}

struct SearchResponse {
    let numFound: Int
    let items: [ArchiveItem]
    let latencyMs: Int
}

struct MediaInfoSnapshot: Identifiable, Hashable {
    let id = UUID()
    var title: String
    var subtitle: String = ""
    var kind: String
    var format: String = ""
    var resolution: String = ""
    var duration: String = ""
    var sizeBytes: Int = 0
    var bitrate: String = ""
    var source: String = ""
    var identifier: String = ""
    var streamURL: String = ""
    var archiveURL: String = ""
    var year: Int = 0
    var downloads: Int = 0
    var rating: Double = 0
    var numReviews: Int = 0
    var formats: [String] = []
    var collections: [String] = []
    var description: String = ""
    var subtitleURLs: [String] = []
}

enum DownloadStatus: Equatable {
    case preparing
    case downloading
    case completed
    case failed(String)
    case cancelled
}

struct DownloadTaskItem: Identifiable {
    let id = UUID()
    var title: String
    var fileName: String
    var sourceURL: URL
    var destinationURL: URL?
    var totalBytes: Int64 = 0
    var downloadedBytes: Int64 = 0
    var speedBytesPerSec: Double = 0
    var threadCount: Int = 8
    var status: DownloadStatus = .preparing

    var progress: Double {
        guard totalBytes > 0 else { return 0 }
        return min(1.0, Double(downloadedBytes) / Double(totalBytes))
    }
}
