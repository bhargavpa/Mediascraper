package com.vaultindex.tv.data

import kotlinx.serialization.Serializable

enum class MediaScope(val label: String, val solrFilter: String?) {
  ALL("All Media", null),
  MOVIES("Movies & Video", "mediatype:(movies)"),
  AUDIO("Audio & Lossless", "mediatype:(audio OR etree)"),
  TEXTS("Books & Texts", "mediatype:(texts)"),
  SOFTWARE("Software & ISOs", "mediatype:(software)"),
}

enum class SortMode(val label: String) {
  COMPOSITE("Composite Rank"),
  TITLE_MATCH("Title Match First"),
  QUALITY("Best Format Quality"),
  DOWNLOADS("Most Downloaded"),
  RATING("Highest Rated"),
  SIZE("Largest Size"),
  YEAR_DESC("Year (Newest)"),
}

enum class PlayerEngine(val label: String, val packageName: String?) {
  LIBVLC("LibVLC Built-in (Stremio Engine · DTS/TrueHD/MKV)", null),
  EXOPLAYER("ExoPlayer Built-in (Media3)", null),
  VLC("VLC for Android", "org.videolan.vlc"),
  MPV("mpv-android", "is.xyz.mpv"),
  KODI("Kodi", "org.xbmc.kodi"),
  MX_FREE("MX Player", "com.mxtech.videoplayer.ad"),
  MX_PRO("MX Player Pro", "com.mxtech.videoplayer.pro"),
  NOVA("Nova Video Player", "org.courville.nova"),
  JUST_PLAYER("Just (Video) Player", "com.brouken.player"),
  SYSTEM_CHOOSER("Ask Every Time (System Chooser)", null),
}

enum class AudioPassthroughMode(val label: String, val description: String) {
  AUTO_PASSTHROUGH(
    "Auto HDMI Passthrough",
    "Uses bitstream passthrough (AC3/EAC3/DTS/Atmos) when TV/AVR reports support; PCM otherwise.",
  ),
  FORCE_PASSTHROUGH(
    "Force Bitstream Passthrough",
    "Advertises AC3/EAC3/DTS/DTS-HD/TrueHD capabilities directly to AudioTrack (ideal for strict STBs).",
  ),
  PCM_STEREO(
    "PCM Stereo Downmix",
    "Safest compatibility mode for built-in TV speakers or older optical/Bluetooth receivers.",
  ),
}

enum class FileCategory(val label: String) {
  VIDEO("Video"),
  AUDIO("Audio"),
  SUBTITLES("Subtitles"),
  IMAGES("Images"),
  DOCS_ARCHIVES("Docs & Archives"),
  METADATA("Metadata & Torrents"),
}

enum class FileSourceFilter(val label: String) {
  ALL("All"),
  ORIGINAL("Original"),
  DERIVATIVE("Derivative"),
}

@Serializable
data class ScoreBreakdown(
  val total: Double = 0.0,
  val match: Double = 0.0,
  val quality: Double = 0.0,
  val popularity: Double = 0.0,
)

@Serializable
data class ArchiveItem(
  val identifier: String,
  val title: String,
  val mediatype: String = "other",
  val creator: String = "",
  val description: String = "",
  val year: Int = 0,
  val downloads: Long = 0,
  val itemSize: Long = 0,
  val avgRating: Double = 0.0,
  val numReviews: Int = 0,
  val formats: List<String> = emptyList(),
  val contentFormats: List<String> = emptyList(),
  val collections: List<String> = emptyList(),
  val score: ScoreBreakdown = ScoreBreakdown(),
) {
  val thumbnailUrl: String
    get() = "https://archive.org/services/img/${identifier}"
}

@Serializable
data class ArchiveFile(
  val name: String,
  val format: String,
  val source: String,
  val sizeBytes: Long,
  val width: Int = 0,
  val height: Int = 0,
  val durationSec: Int = -1,
  val durationLabel: String = "",
  val bitrate: String = "",
  val md5: String = "",
  val category: FileCategory = FileCategory.DOCS_ARCHIVES,
  val downloadUrl: String,
  val title: String = "",
)

@Serializable
data class BucketTrack(
  val id: String,
  val title: String,
  val url: String,
  val durationSec: Int = -1,
  val format: String = "Stream",
  val category: FileCategory = FileCategory.VIDEO,
  val identifier: String = "",
  val logoUrl: String = "",
  val subtitleUrls: List<String> = emptyList(),
)

@Serializable
data class StreamBucket(
  val id: String,
  val name: String,
  val slug: String,
  val tracks: List<BucketTrack> = emptyList(),
)

@Serializable
data class TvSettings(
  val defaultPlayer: PlayerEngine = PlayerEngine.LIBVLC,
  val passthroughMode: AudioPassthroughMode = AudioPassthroughMode.AUTO_PASSTHROUGH,
  val preferredLanM3u8Url: String = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8",
  val deepScrapeEnabled: Boolean = false,
  val useStreamBoosterProxy: Boolean = true,
)

data class SearchResponse(
  val numFound: Long,
  val items: List<ArchiveItem>,
  val latencyMs: Long,
)
