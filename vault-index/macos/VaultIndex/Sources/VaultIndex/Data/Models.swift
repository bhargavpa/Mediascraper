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
