package com.vaultindex.tv.data

import com.vaultindex.tv.ui.FolderSearchMatch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class WireFolderSearchMatch(
  val folderId: String,
  val folderName: String,
  val folderPath: String,
  val track: BucketTrack,
)

@Serializable
private data class WireSearchParseResponse(
  val numFound: Long = 0L,
  val items: List<ArchiveItem> = emptyList(),
)

/**
 * JNI bridge to the Rust native engine (`libvault_core.so`).
 * Safely degrades to `isAvailable = false` under JVM host unit tests where Android `.so` is absent.
 */
object RustVaultCore {

  val isAvailable: Boolean by lazy {
    try {
      System.loadLibrary("vault_core")
      true
    } catch (_: Throwable) {
      false
    }
  }

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
  }

  private external fun nativeInitState(statePath: String, curatedJson: String, seedVersion: Int): String
  private external fun nativeSaveState(statePath: String, stateJson: String): Boolean
  private external fun nativeFolderCountsJson(): String
  private external fun nativeSearchFoldersJson(
    rootFolderId: String,
    query: String,
    typeFilter: String,
    sourceFilter: String,
    audioFilter: String,
  ): String
  private external fun nativeParseSearchDocsJson(rawJson: String, query: String): String
  private external fun nativeParseMetadataFilesJson(rawJson: String, identifier: String): String
  private external fun nativeParseM3uJson(rawText: String): String
  private external fun nativeStartProxy(): Int
  private external fun nativePrewarmProxy(url: String)
  private external fun nativePublishPlaylist(slug: String, m3u8: String)
  private external fun nativeClearProxyCache()
  private external fun nativeProxyStats(): LongArray

  fun initState(statePath: String, curatedJson: String, seedVersion: Int): PersistedVaultState? {
    if (!isAvailable) return null
    val raw = runCatching { nativeInitState(statePath, curatedJson, seedVersion) }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    return runCatching { json.decodeFromString<PersistedVaultState>(raw) }.getOrNull()
  }

  fun saveState(statePath: String, state: PersistedVaultState): Boolean {
    if (!isAvailable) return false
    val encoded = runCatching { json.encodeToString(PersistedVaultState.serializer(), state) }.getOrNull() ?: return false
    return runCatching { nativeSaveState(statePath, encoded) }.getOrDefault(false)
  }

  fun folderSubtreeCounts(): Map<String, Int>? {
    if (!isAvailable) return null
    val raw = runCatching { nativeFolderCountsJson() }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    return runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrNull()
  }

  fun searchFolders(
    foldersById: Map<String, MediaFolder>,
    rootFolderId: String?,
    query: String,
    typeFilter: FolderTypeFilter,
    sourceFilter: FileSourceFilter,
    audioFilter: FolderAudioCodecFilter,
  ): List<FolderSearchMatch>? {
    if (!isAvailable) return null
    val raw = runCatching {
      nativeSearchFoldersJson(
        rootFolderId = rootFolderId.orEmpty(),
        query = query,
        typeFilter = typeFilter.name,
        sourceFilter = sourceFilter.name,
        audioFilter = audioFilter.name,
      )
    }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    val wires = runCatching { json.decodeFromString<List<WireFolderSearchMatch>>(raw) }.getOrNull() ?: return null
    return wires.mapNotNull { w ->
      val folder = foldersById[w.folderId] ?: return@mapNotNull null
      FolderSearchMatch(folder = folder, folderPath = w.folderPath, track = w.track)
    }
  }

  fun parseSearchDocs(rawJson: String, query: String): Pair<Long, List<ArchiveItem>>? {
    if (!isAvailable) return null
    val raw = runCatching { nativeParseSearchDocsJson(rawJson, query) }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    val parsed = runCatching { json.decodeFromString<WireSearchParseResponse>(raw) }.getOrNull() ?: return null
    return parsed.numFound to parsed.items
  }

  fun parseMetadataFiles(rawJson: String, identifier: String): Result<List<ArchiveFile>>? {
    if (!isAvailable) return null
    val raw = runCatching { nativeParseMetadataFilesJson(rawJson, identifier) }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    if (raw.startsWith("__ERR__:")) {
      return Result.failure(IllegalStateException(raw.removePrefix("__ERR__:")))
    }
    val parsed = runCatching { json.decodeFromString<List<ArchiveFile>>(raw) }.getOrNull() ?: return null
    return Result.success(parsed)
  }

  fun parseM3u(rawText: String): List<BucketTrack>? {
    if (!isAvailable) return null
    val raw = runCatching { nativeParseM3uJson(rawText) }.getOrNull().orEmpty()
    if (raw.isBlank()) return null
    return runCatching { json.decodeFromString<List<BucketTrack>>(raw) }.getOrNull()
  }

  fun startProxy(): Int {
    if (!isAvailable) return 0
    return runCatching { nativeStartProxy() }.getOrDefault(0)
  }

  fun prewarmProxy(url: String) {
    if (!isAvailable) return
    runCatching { nativePrewarmProxy(url) }
  }

  fun publishPlaylist(slug: String, m3u8: String) {
    if (!isAvailable) return
    runCatching { nativePublishPlaylist(slug, m3u8) }
  }

  fun clearProxyCache() {
    if (!isAvailable) return
    runCatching { nativeClearProxyCache() }
  }

  fun proxyStats(): Pair<Long, Long> {
    if (!isAvailable) return 0L to 0L
    val arr = runCatching { nativeProxyStats() }.getOrNull()
    return if (arr != null && arr.size >= 2) arr[0] to arr[1] else 0L to 0L
  }
}
