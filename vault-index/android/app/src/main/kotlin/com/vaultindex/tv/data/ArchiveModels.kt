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
  val source: String = "",
  val identifier: String = "",
  val logoUrl: String = "",
  val subtitleUrls: List<String> = emptyList(),
)

enum class FolderTypeFilter(val label: String) {
  ALL("All Types"),
  VIDEO("Video"),
  AUDIO("Audio"),
  OTHER("Other"),
}

enum class FolderAudioCodecFilter(val label: String) {
  ALL("All Audio"),
  SURROUND_51_PLUS("5.1 / 7.1+"),
  ATMOS_TRUEHD("Atmos / TrueHD"),
  DTS("DTS / DTS-HD"),
  DOLBY("Dolby DD+ / AC3"),
  FLAC_PCM("FLAC / PCM / WAV"),
}

enum class SearchCodecPreset(val label: String, val solrBoost: String?) {
  ANY("Any Format", null),
  SURROUND("Atmos / DTS / 5.1", "(atmos OR dts OR dolby OR \"5.1\" OR \"7.1\" OR ac3 OR eac3)"),
  UHD_MKV("4K / HEVC / MKV", "(matroska OR mkv OR hevc OR 2160p OR 4k OR bluray)"),
  LOSSLESS("FLAC / WAV / 24-bit", "(flac OR \"24bit\" OR lossless OR wav OR alac)"),
}

enum class SearchEraFilter(val label: String, val solrDateFilter: String?) {
  ALL("All Years", null),
  Y2020_PLUS("2020+", "year:[2020 TO 2099]"),
  Y2010S("2010s", "year:[2010 TO 2019]"),
  Y2000S("2000s", "year:[2000 TO 2009]"),
  CLASSIC("Classic (<2000)", "year:[1850 TO 1999]"),
}

@Serializable
data class StreamBucket(
  val id: String,
  val name: String,
  val slug: String,
  val tracks: List<BucketTrack> = emptyList(),
)

@Serializable
data class MediaFolder(
  val id: String,
  val name: String,
  val parentId: String? = null,
  val tracks: List<BucketTrack> = emptyList(),
)

enum class AppThemeMode(val label: String) {
  DARK("Cinema Obsidian (Dark)"),
  LIGHT("Warm Paper (Light)"),
  SYSTEM("Follow System"),
}

enum class VaultViewMode(val label: String) {
  GRID("Grid"),
  LIST("List"),
  DETAILED_LIST("Detailed List"),
}

@Serializable
data class TvSettings(
  val defaultPlayer: PlayerEngine = PlayerEngine.LIBVLC,
  val passthroughMode: AudioPassthroughMode = AudioPassthroughMode.AUTO_PASSTHROUGH,
  val preferredLanM3u8Url: String = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8",
  val deepScrapeEnabled: Boolean = false,
  val useStreamBoosterProxy: Boolean = true,
  val themeMode: AppThemeMode = AppThemeMode.DARK,
  val dynamicColor: Boolean = false,
  val viewMode: VaultViewMode = VaultViewMode.GRID,
)

data class SearchResponse(
  val numFound: Long,
  val items: List<ArchiveItem>,
  val latencyMs: Long,
)
