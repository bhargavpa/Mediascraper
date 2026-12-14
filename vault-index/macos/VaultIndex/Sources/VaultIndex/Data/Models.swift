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

    var androidRawValue: String {
        switch self {
        case .video: return "VIDEO"
        case .audio: return "AUDIO"
        case .subtitles: return "SUBTITLES"
        case .images: return "IMAGES"
        case .docsArchives: return "DOCS_ARCHIVES"
        case .metadata: return "METADATA"
        }
    }

    init(from decoder: Decoder) throws {
        let raw = (try? decoder.singleValueContainer().decode(String.self)) ?? "docsArchives"
        switch raw.lowercased() {
        case "video": self = .video
        case "audio": self = .audio
        case "subtitles": self = .subtitles
        case "images": self = .images
        case "docsarchives", "docs_archives": self = .docsArchives
        case "metadata": self = .metadata
        default: self = .docsArchives
        }
    }
}

enum FileSourceFilter: String, CaseIterable, Identifiable, Codable {
    case all, original, derivative
    var id: String { rawValue }
    var label: String {
        switch self {
        case .all: return "All Sources"
        case .original: return "Original Only"
        case .derivative: return "Derivatives Only"
        }
    }
}

enum FolderTypeFilter: String, CaseIterable, Identifiable {
    case all, video, audio, other
    var id: String { rawValue }
    var label: String {
        switch self {
        case .all: return "All Types"
        case .video: return "Video"
        case .audio: return "Audio"
        case .other: return "Other"
        }
    }
}

enum FolderAudioCodecFilter: String, CaseIterable, Identifiable {
    case all, surround51Plus, atmosTrueHD, dts, dolby, flacPcm
    var id: String { rawValue }
    var label: String {
        switch self {
        case .all: return "All Audio"
        case .surround51Plus: return "5.1 / 7.1+"
        case .atmosTrueHD: return "Atmos / TrueHD"
        case .dts: return "DTS / DTS-HD"
        case .dolby: return "Dolby DD+ / AC3"
        case .flacPcm: return "FLAC / PCM / WAV"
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
    var contentFormats: [String] = []
    var collections: [String] = []
    var score: ScoreBreakdown = ScoreBreakdown()

    var id: String { identifier }
    var thumbnailURL: URL? { URL(string: "https://archive.org/services/img/\(identifier)") }

    var isOriginalPreferred: Bool {
        let lowerFmt = formats.map { $0.lowercased() }
        let lowerTitle = title.lowercased()
        let origMarkers = ["matroska", "24bit flac", "flac", "wave", "iso image", "blu-ray", "dvd video", "mpeg-ts", "apple prores"]
        if lowerFmt.contains(where: { f in origMarkers.contains(where: { f.contains($0) }) }) { return true }
        return lowerTitle.contains("remux") || lowerTitle.contains("untouched") || lowerTitle.contains("iso") || lowerTitle.contains("flac")
    }

    var discBadge: String? {
        ArchiveRepository.detectDiscKind(name: title, format: formats.joined(separator: " "))
    }

    init(
        identifier: String,
        title: String,
        mediatype: String = "other",
        creator: String = "",
        description: String = "",
        year: Int = 0,
        downloads: Int = 0,
        itemSize: Int = 0,
        avgRating: Double = 0,
        numReviews: Int = 0,
        formats: [String] = [],
        contentFormats: [String] = [],
        collections: [String] = [],
        score: ScoreBreakdown = ScoreBreakdown()
    ) {
        self.identifier = identifier
        self.title = title
        self.mediatype = mediatype
        self.creator = creator
        self.description = description
        self.year = year
        self.downloads = downloads
        self.itemSize = itemSize
        self.avgRating = avgRating
        self.numReviews = numReviews
        self.formats = formats
        self.contentFormats = contentFormats
        self.collections = collections
        self.score = score
    }

    enum CodingKeys: String, CodingKey {
        case identifier, title, mediatype, creator, description, year, downloads, itemSize, avgRating, numReviews, formats, contentFormats, collections, score
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        identifier = try c.decode(String.self, forKey: .identifier)
        title = (try? c.decode(String.self, forKey: .title)) ?? identifier
        mediatype = (try? c.decode(String.self, forKey: .mediatype)) ?? "other"
        creator = (try? c.decode(String.self, forKey: .creator)) ?? ""
        description = (try? c.decode(String.self, forKey: .description)) ?? ""
        year = (try? c.decode(Int.self, forKey: .year)) ?? 0
        downloads = (try? c.decode(Int.self, forKey: .downloads)) ?? 0
        itemSize = (try? c.decode(Int.self, forKey: .itemSize)) ?? 0
        avgRating = (try? c.decode(Double.self, forKey: .avgRating)) ?? 0
        numReviews = (try? c.decode(Int.self, forKey: .numReviews)) ?? 0
        formats = (try? c.decode([String].self, forKey: .formats)) ?? []
        contentFormats = (try? c.decode([String].self, forKey: .contentFormats)) ?? []
        collections = (try? c.decode([String].self, forKey: .collections)) ?? []
        score = (try? c.decode(ScoreBreakdown.self, forKey: .score)) ?? ScoreBreakdown()
    }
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
    var discBadge: String? {
        ArchiveRepository.detectDiscKind(name: name, format: format)
    }
}

struct BucketTrack: Codable, Identifiable, Hashable {
    var id: String
    var title: String
    var url: String
    var durationSec: Int = -1
    var format: String = "Stream"
    var category: FileCategory = .video
    var source: String = ""
    var identifier: String = ""
    var logoURL: String = ""
    var subtitleURLs: [String] = []

    var discBadge: String? {
        ArchiveRepository.detectDiscKind(name: "\(title) \(url)", format: format)
    }

    init(
        id: String,
        title: String,
        url: String,
        durationSec: Int = -1,
        format: String = "Stream",
        category: FileCategory = .video,
        source: String = "",
        identifier: String = "",
        logoURL: String = "",
        subtitleURLs: [String] = []
    ) {
        self.id = id
        self.title = title
        self.url = url
        self.durationSec = durationSec
        self.format = format
        self.category = category
        self.source = source
        self.identifier = identifier
        self.logoURL = logoURL
        self.subtitleURLs = subtitleURLs
    }

    enum CodingKeys: String, CodingKey {
        case id, title, url, durationSec, format, category, source, identifier
        case logoURL, logoUrl
        case subtitleURLs, subtitleUrls
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = (try? c.decode(String.self, forKey: .id)) ?? "t_\(UUID().uuidString)"
        title = (try? c.decode(String.self, forKey: .title)) ?? "Stream"
        url = try c.decode(String.self, forKey: .url)
        durationSec = (try? c.decode(Int.self, forKey: .durationSec)) ?? -1
        format = (try? c.decode(String.self, forKey: .format)) ?? "Stream"
        category = (try? c.decode(FileCategory.self, forKey: .category)) ?? .video
        source = (try? c.decode(String.self, forKey: .source)) ?? ""
        identifier = (try? c.decode(String.self, forKey: .identifier)) ?? ""
        logoURL = (try? c.decode(String.self, forKey: .logoURL))
            ?? (try? c.decode(String.self, forKey: .logoUrl))
            ?? ""
        subtitleURLs = (try? c.decode([String].self, forKey: .subtitleURLs))
            ?? (try? c.decode([String].self, forKey: .subtitleUrls))
            ?? []
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(title, forKey: .title)
        try c.encode(url, forKey: .url)
        try c.encode(durationSec, forKey: .durationSec)
        try c.encode(format, forKey: .format)
        try c.encode(category, forKey: .category)
        try c.encode(source, forKey: .source)
        try c.encode(identifier, forKey: .identifier)
        try c.encode(logoURL, forKey: .logoURL)
        try c.encode(subtitleURLs, forKey: .subtitleURLs)
    }
}

struct StreamBucket: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var slug: String
    var tracks: [BucketTrack] = []
}

struct MediaFolder: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var parentId: String? = nil
    var tracks: [BucketTrack] = []
}

struct FolderSearchMatch: Identifiable, Hashable {
    let folder: MediaFolder
    let folderPath: String
    let track: BucketTrack
    var id: String { "\(folder.id)::\(track.id)" }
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
