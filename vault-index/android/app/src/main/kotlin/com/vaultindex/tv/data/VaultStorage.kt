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
  val folders: List<MediaFolder> = emptyList(),
  val activeFolderId: String? = null,
  val curatedSeedVersion: Int = 0,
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

  fun initAndSeed(): PersistedVaultState {
    cachedState?.let {
      if (it.curatedSeedVersion >= CURATED_SEED_VERSION) return it
    }
    if (RustVaultCore.isAvailable) {
      val existing = cachedState ?: runCatching {
        if (!stateFile.exists()) null
        else json.decodeFromString<PersistedVaultState>(stateFile.readText(Charsets.UTF_8))
      }.getOrNull()
      val curatedRaw = if (existing == null || existing.curatedSeedVersion < CURATED_SEED_VERSION) {
        readCuratedAssetRaw()
      } else {
        ""
      }
      val rustLoaded = RustVaultCore.initState(stateFile.absolutePath, curatedRaw, CURATED_SEED_VERSION)
      if (rustLoaded != null) {
        cachedState = rustLoaded
        return rustLoaded
      }
    }
    val base = load()
    return if (base.curatedSeedVersion < CURATED_SEED_VERSION) {
      val curated = loadCuratedFoldersAsset()
      val merged = mergeCuratedFolders(base, curated)
      save(merged)
      merged
    } else {
      base
    }
  }

  private fun readCuratedAssetRaw(): String {
    return runCatching {
      context.assets.open("curated_folders.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrDefault("")
  }

  fun load(): PersistedVaultState {
    cachedState?.let { return it }
    if (RustVaultCore.isAvailable) {
      val rustLoaded = RustVaultCore.initState(stateFile.absolutePath, "", CURATED_SEED_VERSION)
      if (rustLoaded != null) {
        cachedState = rustLoaded
        return rustLoaded
      }
    }
    return synchronized(ioLock) {
      cachedState?.let { return@synchronized it }
      val loaded = runCatching {
        if (!stateFile.exists()) return@runCatching PersistedVaultState()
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
      cachedState = loaded
      loaded
    }
  }

  fun save(state: PersistedVaultState) {
    cachedState = state
    if (RustVaultCore.isAvailable && RustVaultCore.saveState(stateFile.absolutePath, state)) {
      return
    }
    val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return
    synchronized(ioLock) {
      runCatching {
        val tmp = File(context.filesDir, "vaultindex_tv_state.json.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        tmp.renameTo(stateFile)
      }
    }
  }

  fun loadCuratedFoldersAsset(): List<MediaFolder> {
    return runCatching {
      context.assets.open("curated_folders.json").bufferedReader(Charsets.UTF_8).use { reader ->
        json.decodeFromString<List<MediaFolder>>(reader.readText())
      }
    }.getOrElse { emptyList() }
  }

  fun mergeCuratedFolders(state: PersistedVaultState, curated: List<MediaFolder>): PersistedVaultState {
    if (curated.isEmpty()) return state
    val curatedIds = curated.map { it.id }.toSet()
    val customFolders = state.folders.filterNot { it.id in curatedIds || it.id.startsWith("curated_") }
    return state.copy(
      folders = curated + customFolders,
      curatedSeedVersion = CURATED_SEED_VERSION,
    )
  }

  fun exportBucketToFile(bucket: StreamBucket, iptvExtended: Boolean = false): File {
    return exportTracksToFile(bucket.slug.ifBlank { slugify(bucket.name) }, bucket.name, bucket.tracks, iptvExtended)
  }

  fun backupFile(): File? {
    val dir = context.getExternalFilesDir(null) ?: return null
    if (!dir.exists()) dir.mkdirs()
    return File(dir, "vaultindex_backup.json")
  }

  fun exportBackup(state: PersistedVaultState): File? {
    val target = backupFile() ?: return null
    val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return null
    return synchronized(ioLock) {
      runCatching {
        val tmp = File(target.parentFile, "vaultindex_backup.json.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
          target.writeText(encoded, Charsets.UTF_8)
          tmp.delete()
        }
        target
      }.getOrNull()
    }
  }

  fun importBackup(): PersistedVaultState? {
    val src = backupFile() ?: return null
    if (!src.exists()) return null
    val parsed = runCatching {
      json.decodeFromString<PersistedVaultState>(src.readText(Charsets.UTF_8))
    }.getOrNull() ?: return null
    val normalized = if (parsed.buckets.isEmpty()) {
      parsed.copy(
        buckets = listOf(StreamBucket(id = "default", name = "My TV Bucket", slug = "my-tv-bucket")),
        activeBucketId = "default",
      )
    } else {
      parsed
    }
    save(normalized)
    return normalized
  }

  fun exportTracksToFile(slugBase: String, name: String, tracks: List<BucketTrack>, iptvExtended: Boolean = false): File {
    val dir = File(context.filesDir, "playlists").apply { mkdirs() }
    val slug = slugBase.ifBlank { slugify(name) }
    val outFile = File(dir, "$slug.m3u8")
    val bucket = StreamBucket(id = "export", name = name, slug = slug, tracks = tracks)
    outFile.writeText(ArchiveRepository.buildM3u8Text(bucket, iptvExtended), Charsets.UTF_8)
    return outFile
  }

  companion object {
    const val CURATED_SEED_VERSION = 2

    @Volatile
    private var cachedState: PersistedVaultState? = null

    fun slugify(name: String): String {
      val s = name.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9_-]+"), "-")
        .trim('-', '_')
        .take(64)
      return s.ifBlank { "tv-bucket" }
    }
  }
}
