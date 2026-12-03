package com.vaultindex.tv.data

import android.content.Context
import java.io.File
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedVaultState(
  val buckets: List<StreamBucket> = listOf(
    StreamBucket(id = "default", name = "My TV Bucket", slug = "my-tv-bucket"),
  ),
  val activeBucketId: String = "default",
  val favorites: List<ArchiveItem> = emptyList(),
  val recentSearches: List<String> = emptyList(),
  val resumePositionsMs: Map<String, Long> = emptyMap(),
  val settings: TvSettings = TvSettings(),
)

class VaultStorage(private val context: Context) {

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
    encodeDefaults = true
  }

  private val ioLock = Any()

  private val stateFile: File
    get() = File(context.filesDir, "vaultindex_tv_state.json")

  fun load(): PersistedVaultState {
    return runCatching {
      if (!stateFile.exists()) return PersistedVaultState()
      val parsed = json.decodeFromString<PersistedVaultState>(stateFile.readText(Charsets.UTF_8))
      if (parsed.buckets.isEmpty()) {
        parsed.copy(
          buckets = listOf(StreamBucket(id = "default", name = "My TV Bucket", slug = "my-tv-bucket")),
          activeBucketId = "default",
        )
      } else {
        parsed
      }
    }.getOrElse { PersistedVaultState() }
  }

  fun save(state: PersistedVaultState) {
    val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return
    synchronized(ioLock) {
      runCatching {
        val tmp = File(context.filesDir, "vaultindex_tv_state.json.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        tmp.renameTo(stateFile)
      }
    }
  }

  fun exportBucketToFile(bucket: StreamBucket, iptvExtended: Boolean = false): File {
    val dir = File(context.filesDir, "playlists").apply { mkdirs() }
    val slug = bucket.slug.ifBlank { slugify(bucket.name) }
    val outFile = File(dir, "$slug.m3u8")
    outFile.writeText(ArchiveRepository.buildM3u8Text(bucket, iptvExtended), Charsets.UTF_8)
    return outFile
  }

  companion object {
    fun slugify(name: String): String {
      val s = name.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9_-]+"), "-")
        .trim('-', '_')
        .take(64)
      return s.ifBlank { "tv-bucket" }
    }
  }
}
