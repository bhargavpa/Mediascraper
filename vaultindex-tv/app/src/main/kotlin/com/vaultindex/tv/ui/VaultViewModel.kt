package com.vaultindex.tv.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vaultindex.tv.data.ArchiveFile
import com.vaultindex.tv.data.ArchiveItem
import com.vaultindex.tv.data.ArchiveRepository
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.BucketTrack
import com.vaultindex.tv.data.FileCategory
import com.vaultindex.tv.data.MediaScope
import com.vaultindex.tv.data.PersistedVaultState
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.SortMode
import com.vaultindex.tv.data.StreamBucket
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.data.TvSettings
import com.vaultindex.tv.data.VaultStorage
import com.vaultindex.tv.player.ExternalPlayerLauncher
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TvNavSection(val label: String) {
  SEARCH("Search & Rank"),
  BUCKETS("Buckets & M3U8"),
  FAVORITES("Favorites"),
  SETTINGS("Players & Audio"),
}

data class TvUiState(
  val navSection: TvNavSection = TvNavSection.SEARCH,
  val query: String = "",
  val scope: MediaScope = MediaScope.ALL,
  val sortMode: SortMode = SortMode.COMPOSITE,
  val searching: Boolean = false,
  val hasSearched: Boolean = false,
  val numFound: Long = 0L,
  val latencyMs: Long = 0L,
  val searchError: String? = null,
  val results: List<ArchiveItem> = emptyList(),
  val selectedItem: ArchiveItem? = null,
  val loadingFiles: Boolean = false,
  val filesError: String? = null,
  val itemFiles: List<ArchiveFile> = emptyList(),
  val selectedFileCategory: FileCategory? = null,
  val persisted: PersistedVaultState = PersistedVaultState(),
  val statusBanner: String? = null,
  val exportedM3u8Path: String? = null,
) {
  val activeBucket: StreamBucket
    get() = persisted.buckets.find { it.id == persisted.activeBucketId } ?: persisted.buckets.first()
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {

  private val storage = VaultStorage(application.applicationContext)
  private val _ui = MutableStateFlow(TvUiState(persisted = storage.load()))
  val ui: StateFlow<TvUiState> = _ui.asStateFlow()

  private var searchJob: Job? = null
  private var prefetchJob: Job? = null

  fun clearSearch() {
    searchJob?.cancel()
    _ui.update {
      it.copy(
        query = "",
        searching = false,
        hasSearched = false,
        searchError = null,
        results = emptyList(),
        numFound = 0L,
      )
    }
  }

  fun clearRecentSearches() {
    val st = _ui.value.persisted
    savePersisted(st.copy(recentSearches = emptyList()), "Cleared recent searches")
  }

  private fun recordRecentSearch(q: String) {
    val clean = q.trim()
    if (clean.isEmpty()) return
    val st = _ui.value.persisted
    val updated = (listOf(clean) + st.recentSearches.filterNot { it.equals(clean, ignoreCase = true) }).take(12)
    if (updated != st.recentSearches) {
      savePersisted(st.copy(recentSearches = updated), null)
    }
  }

  fun prefetchOnFocus(item: ArchiveItem) {
    prefetchJob?.cancel()
    prefetchJob = viewModelScope.launch {
      delay(260)
      ArchiveRepository.prefetchItemBestStream(item.identifier)
    }
  }

  fun setSection(section: TvNavSection) {
    _ui.update { it.copy(navSection = section, selectedItem = null, statusBanner = null) }
  }

  fun updateQuery(q: String) {
    _ui.update { it.copy(query = q) }
  }

  fun setScope(scope: MediaScope) {
    _ui.update { it.copy(scope = scope) }
    val curQ = _ui.value.query.trim()
    if (curQ.isNotEmpty()) runSearch(curQ)
  }

  fun setSort(sort: SortMode) {
    _ui.update { st ->
      st.copy(
        sortMode = sort,
        results = ArchiveRepository.sortItems(st.results, sort),
      )
    }
  }

  fun runSearch(queryText: String = _ui.value.query) {
    val q = queryText.trim()
    if (q.isEmpty()) return
    searchJob?.cancel()
    recordRecentSearch(q)
    _ui.update {
      it.copy(
        query = q,
        searching = true,
        hasSearched = true,
        searchError = null,
        selectedItem = null,
        navSection = TvNavSection.SEARCH,
      )
    }
    searchJob = viewModelScope.launch {
      runCatching {
        ArchiveRepository.search(
          rawQuery = q,
          scope = _ui.value.scope,
          sortMode = _ui.value.sortMode,
          deepScrape = _ui.value.persisted.settings.deepScrapeEnabled,
        )
      }.onSuccess { resp ->
        _ui.update {
          it.copy(
            searching = false,
            numFound = resp.numFound,
            latencyMs = resp.latencyMs,
            results = resp.items,
            searchError = null,
          )
        }
      }.onFailure { err ->
        _ui.update {
          it.copy(
            searching = false,
            searchError = err.message ?: "Network error querying Archive.org",
          )
        }
      }
    }
  }

  fun openItemDetail(item: ArchiveItem) {
    val instantCached = ArchiveRepository.getCachedItemFiles(item.identifier)
    if (instantCached != null) {
      ArchiveRepository.pickBestPlayableFile(instantCached)?.let {
        StreamProxyServer.prewarmInBackground(it.downloadUrl)
      }
      _ui.update {
        it.copy(
          selectedItem = item,
          loadingFiles = false,
          filesError = null,
          itemFiles = instantCached,
          selectedFileCategory = null,
        )
      }
      return
    }
    _ui.update {
      it.copy(
        selectedItem = item,
        loadingFiles = true,
        filesError = null,
        itemFiles = emptyList(),
        selectedFileCategory = null,
      )
    }
    viewModelScope.launch {
      runCatching { ArchiveRepository.fetchItemFiles(item.identifier) }
        .onSuccess { files ->
          ArchiveRepository.pickBestPlayableFile(files)?.let {
            StreamProxyServer.prewarmInBackground(it.downloadUrl)
          }
          _ui.update { it.copy(loadingFiles = false, itemFiles = files) }
        }
        .onFailure { err ->
          _ui.update { it.copy(loadingFiles = false, filesError = err.message ?: "Failed loading files") }
        }
    }
  }

  fun closeItemDetail() {
    _ui.update { it.copy(selectedItem = null) }
  }

  fun setFileCategoryFilter(cat: FileCategory?) {
    _ui.update { it.copy(selectedFileCategory = cat) }
  }

  fun playBestForItem(context: Context, item: ArchiveItem, overrideEngine: PlayerEngine? = null) {
    viewModelScope.launch {
      val cached = ArchiveRepository.getCachedItemFiles(item.identifier)
      if (cached == null) {
        _ui.update { it.copy(statusBanner = "Resolving best stream for ${item.title}…") }
      }
      runCatching { cached ?: ArchiveRepository.fetchItemFiles(item.identifier) }
        .onSuccess { files ->
          val best = ArchiveRepository.pickBestPlayableFile(files)
          if (best == null) {
            _ui.update { it.copy(statusBanner = "No playable video/audio stream found in ${item.identifier}") }
          } else {
            _ui.update { it.copy(statusBanner = null) }
            val subs = ArchiveRepository.pickSubtitleUrls(files)
            val settings = _ui.value.persisted.settings
            val engine = overrideEngine ?: settings.defaultPlayer
            ExternalPlayerLauncher.launch(
              context = context,
              engine = engine,
              url = best.downloadUrl,
              title = item.title,
              isAudio = best.category == FileCategory.AUDIO,
              passthroughMode = settings.passthroughMode,
              subtitleUrls = subs,
              useStreamProxy = settings.useStreamBoosterProxy,
            )
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Error: ${err.message}") }
        }
    }
  }

  fun playFile(context: Context, file: ArchiveFile, titlePrefix: String, overrideEngine: PlayerEngine? = null) {
    val subs = ArchiveRepository.pickSubtitleUrls(_ui.value.itemFiles)
    val settings = _ui.value.persisted.settings
    val engine = overrideEngine ?: settings.defaultPlayer
    val displayTitle = if (file.title.isNotBlank()) "$titlePrefix — ${file.title}" else "$titlePrefix — ${file.name}"
    ExternalPlayerLauncher.launch(
      context = context,
      engine = engine,
      url = file.downloadUrl,
      title = displayTitle,
      isAudio = file.category == FileCategory.AUDIO,
      passthroughMode = settings.passthroughMode,
      subtitleUrls = subs,
      useStreamProxy = settings.useStreamBoosterProxy,
    )
  }

  fun quickAddItemBestToBucket(item: ArchiveItem) {
    viewModelScope.launch {
      _ui.update { it.copy(statusBanner = "Adding best stream from ${item.title}…") }
      runCatching { ArchiveRepository.fetchItemFiles(item.identifier) }
        .onSuccess { files ->
          val best = ArchiveRepository.pickBestPlayableFile(files)
          if (best == null) {
            _ui.update { it.copy(statusBanner = "No playable stream found in ${item.title}") }
          } else {
            val subs = ArchiveRepository.pickSubtitleUrls(files)
            addTracksToActiveBucket(
              listOf(
                BucketTrack(
                  id = "t_${System.nanoTime()}",
                  title = "${item.title} — ${best.name.substringAfterLast('/').substringBeforeLast('.')}",
                  url = best.downloadUrl,
                  durationSec = best.durationSec,
                  format = best.format,
                  category = best.category,
                  identifier = item.identifier,
                  logoUrl = item.thumbnailUrl,
                  subtitleUrls = subs,
                ),
              ),
            )
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Failed: ${err.message}") }
        }
    }
  }

  fun addFileToActiveBucket(file: ArchiveFile, item: ArchiveItem) {
    val subs = ArchiveRepository.pickSubtitleUrls(_ui.value.itemFiles)
    addTracksToActiveBucket(
      listOf(
        BucketTrack(
          id = "t_${System.nanoTime()}",
          title = if (file.title.isNotBlank()) "${item.title} — ${file.title}" else "${item.title} — ${file.name.substringAfterLast('/')}",
          url = file.downloadUrl,
          durationSec = file.durationSec,
          format = file.format,
          category = file.category,
          identifier = item.identifier,
          logoUrl = item.thumbnailUrl,
          subtitleUrls = subs,
        ),
      ),
    )
  }

  fun addAllPlayableToActiveBucket(item: ArchiveItem) {
    val playable = _ui.value.itemFiles.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true)
    }
    val originals = playable.filter { it.source == "original" }.ifEmpty { playable }
    val subs = ArchiveRepository.pickSubtitleUrls(_ui.value.itemFiles)
    val tracks = originals.mapIndexed { idx, f ->
      BucketTrack(
        id = "t_${System.nanoTime()}_$idx",
        title = if (f.title.isNotBlank()) "${item.title} — ${f.title}" else "${item.title} — ${f.name.substringAfterLast('/')}",
        url = f.downloadUrl,
        durationSec = f.durationSec,
        format = f.format,
        category = f.category,
        identifier = item.identifier,
        logoUrl = item.thumbnailUrl,
        subtitleUrls = subs,
      )
    }
    addTracksToActiveBucket(tracks)
  }

  private fun addTracksToActiveBucket(newTracks: List<BucketTrack>) {
    if (newTracks.isEmpty()) return
    val st = _ui.value.persisted
    val active = _ui.value.activeBucket
    val existingUrls = active.tracks.map { it.url }.toSet()
    val filtered = newTracks.filter { it.url !in existingUrls }
    if (filtered.isEmpty()) {
      _ui.update { it.copy(statusBanner = "Already in \"${active.name}\"") }
      return
    }
    val updatedBuckets = st.buckets.map { b ->
      if (b.id == active.id) b.copy(tracks = b.tracks + filtered) else b
    }
    savePersisted(st.copy(buckets = updatedBuckets), "Added ${filtered.size} stream(s) to \"${active.name}\"")
  }

  fun createBucket(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    val st = _ui.value.persisted
    val nb = StreamBucket(
      id = "b_${System.currentTimeMillis()}",
      name = clean,
      slug = VaultStorage.slugify(clean),
    )
    savePersisted(st.copy(buckets = st.buckets + nb, activeBucketId = nb.id), "Created bucket \"$clean\"")
  }

  fun selectBucket(bucketId: String) {
    val st = _ui.value.persisted
    savePersisted(st.copy(activeBucketId = bucketId), null)
  }

  fun removeBucketTrack(trackId: String) {
    val st = _ui.value.persisted
    val active = _ui.value.activeBucket
    val updated = st.buckets.map { b ->
      if (b.id == active.id) b.copy(tracks = b.tracks.filterNot { it.id == trackId }) else b
    }
    savePersisted(st.copy(buckets = updated), null)
  }

  fun moveBucketTrack(trackId: String, delta: Int) {
    val st = _ui.value.persisted
    val active = _ui.value.activeBucket
    val list = active.tracks.toMutableList()
    val idx = list.indexOfFirst { it.id == trackId }
    val target = idx + delta
    if (idx < 0 || target !in list.indices) return
    val tmp = list[idx]
    list[idx] = list[target]
    list[target] = tmp
    val updated = st.buckets.map { b -> if (b.id == active.id) b.copy(tracks = list) else b }
    savePersisted(st.copy(buckets = updated), null)
  }

  fun playBucketTrack(context: Context, trackIndex: Int, overrideEngine: PlayerEngine? = null) {
    val tracks = _ui.value.activeBucket.tracks
    val t = tracks.getOrNull(trackIndex) ?: return
    val settings = _ui.value.persisted.settings
    val engine = overrideEngine ?: settings.defaultPlayer
    StreamProxyServer.prewarmInBackground(t.url)
    ExternalPlayerLauncher.launch(
      context = context,
      engine = engine,
      url = t.url,
      title = t.title,
      isAudio = t.category == FileCategory.AUDIO,
      passthroughMode = settings.passthroughMode,
      subtitleUrls = t.subtitleUrls,
      queueTracks = tracks,
      queueStartIndex = trackIndex,
      useStreamProxy = settings.useStreamBoosterProxy,
    )
  }

  fun importM3uFromUrl(url: String) {
    val clean = url.trim()
    if (clean.isEmpty()) return
    _ui.update { it.copy(statusBanner = "Importing M3U/M3U8 from $clean…") }
    viewModelScope.launch {
      runCatching { ArchiveRepository.importM3uFromUrl(clean) }
        .onSuccess { tracks ->
          if (tracks.isEmpty()) {
            _ui.update { it.copy(statusBanner = "No stream links found in playlist URL") }
          } else {
            val st = _ui.value.persisted
            savePersisted(
              st.copy(settings = st.settings.copy(preferredLanM3u8Url = clean)),
              null,
            )
            addTracksToActiveBucket(tracks)
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Import failed: ${err.message}") }
        }
    }
  }

  fun exportActiveBucketM3u8(): File {
    val file: File = storage.exportBucketToFile(_ui.value.activeBucket, iptvExtended = false)
    _ui.update {
      it.copy(
        exportedM3u8Path = file.absolutePath,
        statusBanner = "Saved M3U8 playlist to ${file.absolutePath}",
      )
    }
    return file
  }

  fun toggleFavorite(item: ArchiveItem) {
    val st = _ui.value.persisted
    val exists = st.favorites.any { it.identifier == item.identifier }
    val updated = if (exists) {
      st.favorites.filterNot { it.identifier == item.identifier }
    } else {
      listOf(item) + st.favorites
    }
    savePersisted(
      st.copy(favorites = updated),
      if (exists) "Removed from Favorites" else "Saved to Favorites",
    )
  }

  fun updateSettings(transform: (TvSettings) -> TvSettings) {
    val st = _ui.value.persisted
    savePersisted(st.copy(settings = transform(st.settings)), "Settings updated")
  }

  private fun savePersisted(next: PersistedVaultState, banner: String?) {
    _ui.update { it.copy(persisted = next, statusBanner = banner ?: it.statusBanner) }
    viewModelScope.launch(Dispatchers.IO) {
      storage.save(next)
    }
  }
}
