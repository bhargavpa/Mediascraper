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
import com.vaultindex.tv.data.FileSourceFilter
import com.vaultindex.tv.data.FolderAudioCodecFilter
import com.vaultindex.tv.data.FolderTypeFilter
import com.vaultindex.tv.data.MediaFolder
import com.vaultindex.tv.data.MediaScope
import com.vaultindex.tv.data.PersistedVaultState
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.RustVaultCore
import com.vaultindex.tv.data.SearchCodecPreset
import com.vaultindex.tv.data.SearchEraFilter
import com.vaultindex.tv.data.SortMode
import com.vaultindex.tv.data.StreamBucket
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.data.TvSettings
import com.vaultindex.tv.data.VaultStorage
import com.vaultindex.tv.data.VaultViewMode
import com.vaultindex.tv.player.ExternalPlayerLauncher
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FolderSearchMatch(
  val folder: MediaFolder,
  val folderPath: String,
  val track: BucketTrack,
)

enum class TvNavSection(val label: String) {
  SEARCH("Search & Rank"),
  BUCKETS("Buckets & M3U8"),
  FOLDERS("Folders"),
  FAVORITES("Favorites"),
  SETTINGS("Players & Audio"),
}

data class TvUiState(
  val navSection: TvNavSection = TvNavSection.SEARCH,
  val query: String = "",
  val scope: MediaScope = MediaScope.ALL,
  val sortMode: SortMode = SortMode.COMPOSITE,
  val codecPreset: SearchCodecPreset = SearchCodecPreset.ANY,
  val eraFilter: SearchEraFilter = SearchEraFilter.ALL,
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
  val currentFolderId: String? = null,
  val folderQuery: String = "",
  val folderTypeFilter: FolderTypeFilter = FolderTypeFilter.ALL,
  val folderSourceFilter: FileSourceFilter = FileSourceFilter.ALL,
  val folderAudioFilter: FolderAudioCodecFilter = FolderAudioCodecFilter.ALL,
  val folderSearchMatches: List<FolderSearchMatch> = emptyList(),
  val folderSubtreeCounts: Map<String, Int> = emptyMap(),
  val isInitializing: Boolean = true,
  val persisted: PersistedVaultState = PersistedVaultState(),
  val statusBanner: String? = null,
  val exportedM3u8Path: String? = null,
) {
  val activeBucket: StreamBucket
    get() = persisted.buckets.find { it.id == persisted.activeBucketId } ?: persisted.buckets.first()

  val currentFolder: MediaFolder?
    get() = currentFolderId?.let { id -> persisted.folders.find { it.id == id } }

  val folderFilteringActive: Boolean
    get() = folderQuery.isNotBlank() ||
      folderTypeFilter != FolderTypeFilter.ALL ||
      folderSourceFilter != FileSourceFilter.ALL ||
      folderAudioFilter != FolderAudioCodecFilter.ALL

  val activeSearchFilterCount: Int
    get() = listOf(
      scope != MediaScope.ALL,
      sortMode != SortMode.COMPOSITE,
      codecPreset != SearchCodecPreset.ANY,
      eraFilter != SearchEraFilter.ALL,
      persisted.settings.deepScrapeEnabled,
    ).count { it }
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {

  private val storage = VaultStorage(application.applicationContext)
  private val _ui = MutableStateFlow(TvUiState())
  val ui: StateFlow<TvUiState> = _ui.asStateFlow()

  private var searchJob: Job? = null
  private var prefetchJob: Job? = null
  private var folderSearchJob: Job? = null

  init {
    viewModelScope.launch(Dispatchers.IO) {
      val prevVersion = storage.load().curatedSeedVersion
      val loaded = storage.initAndSeed()
      val counts = computeFolderCounts(loaded.folders)
      val seededNow = prevVersion < VaultStorage.CURATED_SEED_VERSION && loaded.folders.isNotEmpty()
      val totalTracks = loaded.folders.sumOf { it.tracks.size }
      _ui.update { st ->
        st.copy(
          persisted = loaded,
          folderSubtreeCounts = counts,
          isInitializing = false,
          statusBanner = if (seededNow) "Loaded $totalTracks tracks via Rust core into Video Songs & Audio Songs" else st.statusBanner,
        )
      }
    }
  }

  private fun computeFolderCounts(folders: List<MediaFolder>): Map<String, Int> {
    RustVaultCore.folderSubtreeCounts()?.let { return it }
    val out = HashMap<String, Int>(folders.size)
    val byId = folders.associateBy { it.id }
    val children = folders.groupBy { it.parentId }
    for (f in folders) {
      var total = 0
      val seen = HashSet<String>()
      val q = ArrayDeque<String>()
      q.add(f.id)
      while (q.isNotEmpty()) {
        val cid = q.removeFirst()
        if (!seen.add(cid)) continue
        total += byId[cid]?.tracks?.size ?: 0
        children[cid]?.forEach { q.add(it.id) }
      }
      out[f.id] = total
    }
    return out
  }

  fun updateFolderQuery(q: String) {
    _ui.update { it.copy(folderQuery = q) }
    refreshFolderSearch(debounceMs = 90L)
  }

  fun setFolderTypeFilter(f: FolderTypeFilter) {
    _ui.update { it.copy(folderTypeFilter = f) }
    refreshFolderSearch(debounceMs = 0L)
  }

  fun setFolderSourceFilter(f: FileSourceFilter) {
    _ui.update { it.copy(folderSourceFilter = f) }
    refreshFolderSearch(debounceMs = 0L)
  }

  fun setFolderAudioFilter(f: FolderAudioCodecFilter) {
    _ui.update { it.copy(folderAudioFilter = f) }
    refreshFolderSearch(debounceMs = 0L)
  }

  fun clearFolderFilters() {
    folderSearchJob?.cancel()
    _ui.update {
      it.copy(
        folderQuery = "",
        folderTypeFilter = FolderTypeFilter.ALL,
        folderSourceFilter = FileSourceFilter.ALL,
        folderAudioFilter = FolderAudioCodecFilter.ALL,
        folderSearchMatches = emptyList(),
      )
    }
  }

  private fun refreshFolderSearch(debounceMs: Long = 0L) {
    folderSearchJob?.cancel()
    val snap = _ui.value
    if (!snap.folderFilteringActive) {
      if (snap.folderSearchMatches.isNotEmpty()) {
        _ui.update { it.copy(folderSearchMatches = emptyList()) }
      }
      return
    }
    folderSearchJob = viewModelScope.launch(Dispatchers.Default) {
      if (debounceMs > 0L) delay(debounceMs)
      val cur = _ui.value
      val foldersById = cur.persisted.folders.associateBy { it.id }
      val matches = RustVaultCore.searchFolders(
        foldersById = foldersById,
        rootFolderId = cur.currentFolderId,
        query = cur.folderQuery,
        typeFilter = cur.folderTypeFilter,
        sourceFilter = cur.folderSourceFilter,
        audioFilter = cur.folderAudioFilter,
      ) ?: searchFolderTracks(
        rootFolderId = cur.currentFolderId,
        query = cur.folderQuery,
        typeFilter = cur.folderTypeFilter,
        sourceFilter = cur.folderSourceFilter,
        audioFilter = cur.folderAudioFilter,
      )
      _ui.update { it.copy(folderSearchMatches = matches) }
    }
  }

  fun syncCuratedCatalogFolders() {
    viewModelScope.launch(Dispatchers.IO) {
      val curated = storage.loadCuratedFoldersAsset()
      if (curated.isNotEmpty()) {
        var latestSaved: PersistedVaultState? = null
        val totalTracks = curated.sumOf { it.tracks.size }
        _ui.update { st ->
          val merged = storage.mergeCuratedFolders(st.persisted, curated)
          latestSaved = merged
          st.copy(
            persisted = merged,
            statusBanner = "Synced $totalTracks Excel tracks into Video Songs & Audio Songs folders",
          )
        }
        latestSaved?.let { storage.save(it) }
      }
    }
  }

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

  fun setCodecPreset(preset: SearchCodecPreset) {
    _ui.update { it.copy(codecPreset = preset) }
    val curQ = _ui.value.query.trim()
    if (curQ.isNotEmpty()) runSearch(curQ)
  }

  fun setEraFilter(era: SearchEraFilter) {
    _ui.update { it.copy(eraFilter = era) }
    val curQ = _ui.value.query.trim()
    if (curQ.isNotEmpty()) runSearch(curQ)
  }

  fun resetSearchFilters() {
    _ui.update {
      it.copy(
        scope = MediaScope.ALL,
        sortMode = SortMode.COMPOSITE,
        codecPreset = SearchCodecPreset.ANY,
        eraFilter = SearchEraFilter.ALL,
      )
    }
    val curQ = _ui.value.query.trim()
    if (curQ.isNotEmpty()) runSearch(curQ)
  }

  fun runSearch(queryText: String = _ui.value.query) {
    val rawTrimmed = queryText.trim()
    val stNow = _ui.value
    val q = if (rawTrimmed.isNotEmpty()) {
      rawTrimmed
    } else {
      when (stNow.codecPreset) {
        SearchCodecPreset.SURROUND -> "dolby atmos dts"
        SearchCodecPreset.UHD_MKV -> "4k mkv bluray"
        SearchCodecPreset.LOSSLESS -> "24bit flac lossless"
        SearchCodecPreset.ANY -> if (stNow.eraFilter != SearchEraFilter.ALL) "concert" else ""
      }
    }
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
          codecPreset = _ui.value.codecPreset,
          eraFilter = _ui.value.eraFilter,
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
      _ui.update { it.copy(statusBanner = "Adding streams from ${item.title}…") }
      runCatching { ArchiveRepository.fetchItemFiles(item.identifier) }
        .onSuccess { files ->
          val tracks = itemGroupTracks(item, files, includeAllPlayable = true)
          if (tracks.isEmpty()) {
            _ui.update { it.copy(statusBanner = "No playable stream found in ${item.title}") }
          } else {
            addTracksToActiveBucket(tracks)
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Failed: ${err.message}") }
        }
    }
  }

  private fun itemGroupTracks(
    item: ArchiveItem,
    files: List<ArchiveFile>,
    includeAllPlayable: Boolean,
  ): List<BucketTrack> {
    val subs = ArchiveRepository.pickSubtitleUrls(files)
    if (!includeAllPlayable) {
      val best = ArchiveRepository.pickBestPlayableFile(files) ?: return emptyList()
      return listOf(fileToTrack(best, item, subs, "t_${System.nanoTime()}", shortBaseName = true))
    }
    val playable = files.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true)
    }
    val nonDisc = playable.filter { !ArchiveRepository.isDiscImageName(it.name) }.ifEmpty { playable }
    val originals = nonDisc.filter { it.source.equals("original", ignoreCase = true) }.ifEmpty { nonDisc }
    return originals.mapIndexed { idx, f ->
      fileToTrack(f, item, subs, "t_${System.nanoTime()}_$idx")
    }
  }

  fun addFileToActiveBucket(file: ArchiveFile, item: ArchiveItem) {
    val subs = ArchiveRepository.pickSubtitleUrls(_ui.value.itemFiles)
    addTracksToActiveBucket(
      listOf(fileToTrack(file, item, subs, "t_${System.nanoTime()}")),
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
      fileToTrack(f, item, subs, "t_${System.nanoTime()}_$idx")
    }
    addTracksToActiveBucket(tracks)
  }

  private fun fileToTrack(
    file: ArchiveFile,
    item: ArchiveItem,
    subs: List<String>,
    id: String,
    shortBaseName: Boolean = false,
  ): BucketTrack {
    val rawName = file.name.substringAfterLast('/')
    val cleanName = if (shortBaseName) rawName.substringBeforeLast('.') else rawName
    val title = if (file.title.isNotBlank() && !shortBaseName) {
      "${item.title} — ${file.title}"
    } else {
      "${item.title} — $cleanName"
    }
    return BucketTrack(
      id = id,
      title = title,
      url = file.downloadUrl,
      durationSec = file.durationSec,
      format = file.format,
      category = file.category,
      source = file.source,
      identifier = item.identifier,
      logoUrl = item.thumbnailUrl,
      subtitleUrls = subs,
    )
  }

  fun addTrackToActiveBucket(track: BucketTrack) {
    addTracksToActiveBucket(listOf(track))
  }

  fun addTracksToActiveBucket(newTracks: List<BucketTrack>) {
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

  // ---- Hierarchical Folders ----

  fun folderTotalTrackCount(folderId: String): Int {
    val all = _ui.value.persisted.folders
    val visited = mutableSetOf<String>()
    val queue = ArrayDeque<String>()
    queue.add(folderId)
    var total = 0
    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      if (!visited.add(cur)) continue
      val f = all.find { it.id == cur } ?: continue
      total += f.tracks.size
      all.forEach { child -> if (child.parentId == cur) queue.add(child.id) }
    }
    return total
  }

  fun folderPath(folderId: String?): List<MediaFolder> {
    if (folderId == null) return emptyList()
    val byId = _ui.value.persisted.folders.associateBy { it.id }
    val chain = mutableListOf<MediaFolder>()
    val seen = mutableSetOf<String>()
    var cur: String? = folderId
    while (cur != null && seen.add(cur)) {
      val f = byId[cur] ?: break
      chain.add(f)
      cur = f.parentId
    }
    return chain.reversed()
  }

  fun folderFullPathLabel(folderId: String): String {
    val path = folderPath(folderId)
    return if (path.isEmpty()) "Folder" else path.joinToString(" / ") { it.name }
  }

  fun flattenedFolders(): List<Pair<MediaFolder, Int>> {
    val all = _ui.value.persisted.folders
    val childrenByParent = all.groupBy { it.parentId }
    val out = mutableListOf<Pair<MediaFolder, Int>>()
    val visited = mutableSetOf<String>()
    fun walk(parentId: String?, depth: Int) {
      val kids = childrenByParent[parentId].orEmpty()
      for (f in kids) {
        if (!visited.add(f.id)) continue
        out.add(f to depth)
        walk(f.id, depth + 1)
      }
    }
    walk(null, 0)
    // Orphan safety
    for (f in all) {
      if (visited.add(f.id)) out.add(f to 0)
    }
    return out
  }

  fun openFolder(folderId: String?) {
    _ui.update { it.copy(currentFolderId = folderId) }
    refreshFolderSearch(debounceMs = 0L)
  }

  fun navigateFolderUp() {
    val cur = _ui.value.currentFolder
    _ui.update { it.copy(currentFolderId = cur?.parentId) }
  }

  fun createFolder(name: String, parentId: String? = _ui.value.currentFolderId): MediaFolder? {
    val clean = name.trim()
    if (clean.isEmpty()) return null
    val st = _ui.value.persisted
    // If a sibling with the exact same name exists under this parent, reuse it
    val existing = st.folders.find { it.parentId == parentId && it.name.equals(clean, ignoreCase = true) }
    if (existing != null) {
      savePersisted(st.copy(activeFolderId = existing.id), "Opened existing folder \"${existing.name}\"")
      return existing
    }
    val nf = MediaFolder(
      id = "f_${System.nanoTime()}",
      name = clean,
      parentId = parentId,
    )
    savePersisted(
      st.copy(folders = st.folders + nf, activeFolderId = nf.id),
      "Created folder \"$clean\"",
    )
    return nf
  }

  fun renameFolder(folderId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    val st = _ui.value.persisted
    val updated = st.folders.map { if (it.id == folderId) it.copy(name = clean) else it }
    savePersisted(st.copy(folders = updated), "Renamed folder to \"$clean\"")
  }

  fun deleteFolder(folderId: String) {
    val st = _ui.value.persisted
    val toDelete = mutableSetOf(folderId)
    var added = true
    while (added) {
      added = false
      for (f in st.folders) {
        if (f.parentId in toDelete && toDelete.add(f.id)) added = true
      }
    }
    val remaining = st.folders.filterNot { it.id in toDelete }
    val curId = _ui.value.currentFolderId
    if (curId in toDelete) {
      _ui.update { it.copy(currentFolderId = null) }
    }
    savePersisted(
      st.copy(
        folders = remaining,
        activeFolderId = if (st.activeFolderId in toDelete) null else st.activeFolderId,
      ),
      "Deleted folder",
    )
  }

  fun addFilesToFolder(files: List<ArchiveFile>, item: ArchiveItem, folderId: String) {
    val playable = files.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true)
    }
    val targetFiles = playable.ifEmpty { files }
    if (targetFiles.isEmpty()) {
      _ui.update { it.copy(statusBanner = "No matching files to add") }
      return
    }
    val subs = ArchiveRepository.pickSubtitleUrls(_ui.value.itemFiles)
    val tracks = targetFiles.mapIndexed { idx, f ->
      fileToTrack(f, item, subs, "t_${System.nanoTime()}_$idx")
    }
    addTracksToFolder(tracks, folderId)
  }

  fun quickAddItemBestToFolder(
    item: ArchiveItem,
    folderId: String,
    includeAllPlayable: Boolean = true,
    createAlbumSubfolder: Boolean = false,
  ) {
    viewModelScope.launch {
      _ui.update { it.copy(statusBanner = "Loading streams from ${item.title}…") }
      runCatching { ArchiveRepository.fetchItemFiles(item.identifier) }
        .onSuccess { files ->
          val tracks = itemGroupTracks(item, files, includeAllPlayable = includeAllPlayable)
          if (tracks.isEmpty()) {
            _ui.update { it.copy(statusBanner = "No playable streams found in ${item.title}") }
          } else {
            val destFolderId = if (createAlbumSubfolder && tracks.size > 1) {
              val existing = _ui.value.persisted.folders.find {
                it.parentId == folderId && it.name.equals(item.title.trim(), ignoreCase = true)
              }
              existing?.id ?: createFolder(item.title, folderId)?.id ?: folderId
            } else {
              folderId
            }
            addTracksToFolder(tracks, destFolderId)
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Failed: ${err.message}") }
        }
    }
  }

  private fun addTracksToFolder(newTracks: List<BucketTrack>, folderId: String) {
    if (newTracks.isEmpty()) return
    val st = _ui.value.persisted
    val target = st.folders.find { it.id == folderId } ?: return
    val existingUrls = target.tracks.map { it.url }.toSet()
    val filtered = newTracks.filter { it.url !in existingUrls }
    val label = folderFullPathLabel(folderId)
    if (filtered.isEmpty()) {
      _ui.update { it.copy(statusBanner = "Already in \"$label\"") }
      return
    }
    val updatedFolders = st.folders.map { f ->
      if (f.id == folderId) f.copy(tracks = f.tracks + filtered) else f
    }
    savePersisted(
      st.copy(folders = updatedFolders, activeFolderId = folderId),
      "Added ${filtered.size} stream(s) to \"$label\"",
    )
  }

  fun removeFolderTrack(folderId: String, trackId: String) {
    val st = _ui.value.persisted
    val updated = st.folders.map { f ->
      if (f.id == folderId) f.copy(tracks = f.tracks.filterNot { it.id == trackId }) else f
    }
    savePersisted(st.copy(folders = updated), null)
  }

  fun moveFolderTrack(folderId: String, trackId: String, delta: Int) {
    val st = _ui.value.persisted
    val folder = st.folders.find { it.id == folderId } ?: return
    val list = folder.tracks.toMutableList()
    val idx = list.indexOfFirst { it.id == trackId }
    val target = idx + delta
    if (idx < 0 || target !in list.indices) return
    val tmp = list[idx]
    list[idx] = list[target]
    list[target] = tmp
    val updated = st.folders.map { f -> if (f.id == folderId) f.copy(tracks = list) else f }
    savePersisted(st.copy(folders = updated), null)
  }

  fun searchFolderTracks(
    rootFolderId: String?,
    query: String,
    typeFilter: FolderTypeFilter,
    sourceFilter: FileSourceFilter,
    audioFilter: FolderAudioCodecFilter,
  ): List<FolderSearchMatch> {
    val all = _ui.value.persisted.folders
    val scopedFolders: List<MediaFolder> = if (rootFolderId == null) {
      all
    } else {
      val ids = mutableSetOf<String>()
      val queue = ArrayDeque<String>()
      queue.add(rootFolderId)
      while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        if (!ids.add(cur)) continue
        all.forEach { if (it.parentId == cur) queue.add(it.id) }
      }
      all.filter { it.id in ids }
    }

    val tokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotBlank() }
    val out = ArrayList<FolderSearchMatch>()

    for (folder in scopedFolders) {
      if (folder.tracks.isEmpty()) continue
      val pathLabel = folderFullPathLabel(folder.id)
      for (t in folder.tracks) {
        if (!matchesTypeFilter(t, typeFilter)) continue
        if (!matchesSourceFilter(t, sourceFilter)) continue
        if (!matchesAudioFilter(t, audioFilter)) continue
        if (tokens.isNotEmpty()) {
          val haystack = buildString {
            append(t.title).append(' ')
            append(t.format).append(' ')
            append(t.identifier).append(' ')
            append(t.source).append(' ')
            append(pathLabel)
          }.lowercase(Locale.ROOT)
          if (!tokens.all { tok -> haystack.contains(tok) }) continue
        }
        out.add(FolderSearchMatch(folder = folder, folderPath = pathLabel, track = t))
      }
    }
    return out
  }

  private fun matchesTypeFilter(t: BucketTrack, f: FolderTypeFilter): Boolean = when (f) {
    FolderTypeFilter.ALL -> true
    FolderTypeFilter.VIDEO -> t.category == FileCategory.VIDEO
    FolderTypeFilter.AUDIO -> t.category == FileCategory.AUDIO
    FolderTypeFilter.OTHER -> t.category != FileCategory.VIDEO && t.category != FileCategory.AUDIO
  }

  private fun matchesSourceFilter(t: BucketTrack, f: FileSourceFilter): Boolean = when (f) {
    FileSourceFilter.ALL -> true
    FileSourceFilter.ORIGINAL -> t.source.equals("original", ignoreCase = true)
    FileSourceFilter.DERIVATIVE -> !t.source.equals("original", ignoreCase = true)
  }

  private fun matchesAudioFilter(t: BucketTrack, f: FolderAudioCodecFilter): Boolean {
    if (f == FolderAudioCodecFilter.ALL) return true
    val text = "${t.format} ${t.title}".lowercase(Locale.ROOT)
    return when (f) {
      FolderAudioCodecFilter.ALL -> true
      FolderAudioCodecFilter.SURROUND_51_PLUS ->
        "5.1" in text || "7.1" in text || "6ch" in text || "8ch" in text || "5ch" in text ||
          "surround" in text || "atmos" in text || "dts" in text || "truehd" in text ||
          "dd+" in text || "eac3" in text || "ac3" in text || "dolby" in text
      FolderAudioCodecFilter.ATMOS_TRUEHD -> "atmos" in text || "truehd" in text
      FolderAudioCodecFilter.DTS -> "dts" in text
      FolderAudioCodecFilter.DOLBY -> "dolby" in text || "dd+" in text || "ac3" in text || "eac3" in text
      FolderAudioCodecFilter.FLAC_PCM -> "flac" in text || "pcm" in text || "lpcm" in text || "wav" in text
    }
  }

  fun playFolderTrack(context: Context, folderId: String, trackIndex: Int, overrideEngine: PlayerEngine? = null) {
    val tracks = _ui.value.persisted.folders.find { it.id == folderId }?.tracks ?: return
    playTracks(context, tracks, trackIndex, overrideEngine)
  }

  fun playTracks(
    context: Context,
    tracks: List<BucketTrack>,
    trackIndex: Int,
    overrideEngine: PlayerEngine? = null,
  ) {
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

  fun importM3uToFolder(url: String, folderId: String) {
    val clean = url.trim()
    if (clean.isEmpty()) return
    _ui.update { it.copy(statusBanner = "Importing M3U/M3U8 into folder…") }
    viewModelScope.launch {
      runCatching { ArchiveRepository.importM3uFromUrl(clean) }
        .onSuccess { tracks ->
          if (tracks.isEmpty()) {
            _ui.update { it.copy(statusBanner = "No stream links found in playlist URL") }
          } else {
            addTracksToFolder(tracks, folderId)
          }
        }
        .onFailure { err ->
          _ui.update { it.copy(statusBanner = "Import failed: ${err.message}") }
        }
    }
  }

  fun exportFolderM3u8(folderId: String): File? {
    val folder = _ui.value.persisted.folders.find { it.id == folderId } ?: return null
    val slug = VaultStorage.slugify(folderFullPathLabel(folderId))
    val file = storage.exportTracksToFile(slug, folder.name, folder.tracks, iptvExtended = false)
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

  fun setViewMode(mode: VaultViewMode) {
    val st = _ui.value.persisted
    if (st.settings.viewMode == mode) return
    savePersisted(st.copy(settings = st.settings.copy(viewMode = mode)), null)
  }

  fun exportVaultBackup() {
    val st = _ui.value.persisted
    viewModelScope.launch(Dispatchers.IO) {
      val exported = storage.exportBackup(st)
      val tracksCount = st.buckets.sumOf { it.tracks.size }
      _ui.update {
        it.copy(
          statusBanner = if (exported != null) {
            "Backup saved ($tracksCount bucket items, ${st.folders.size} folders, ${st.favorites.size} favs): ${exported.absolutePath}"
          } else {
            "Failed writing vaultindex_backup.json"
          },
        )
      }
    }
  }

  fun importVaultBackup() {
    viewModelScope.launch(Dispatchers.IO) {
      val imported = storage.importBackup()
      if (imported == null) {
        _ui.update {
          it.copy(statusBanner = "No vaultindex_backup.json found in app external files")
        }
        return@launch
      }
      val counts = computeFolderCounts(imported.folders)
      val tracksCount = imported.buckets.sumOf { it.tracks.size }
      _ui.update {
        it.copy(
          persisted = imported,
          currentFolderId = imported.activeFolderId,
          folderSubtreeCounts = counts,
          statusBanner = "Synced $tracksCount bucket items, ${imported.folders.size} folders & ${imported.favorites.size} favs!",
        )
      }
    }
  }

  private fun savePersisted(next: PersistedVaultState, banner: String?) {
    _ui.update { it.copy(persisted = next, statusBanner = banner ?: it.statusBanner) }
    viewModelScope.launch(Dispatchers.IO) {
      storage.save(next)
      val counts = computeFolderCounts(next.folders)
      _ui.update { it.copy(folderSubtreeCounts = counts) }
      if (_ui.value.folderFilteringActive) {
        refreshFolderSearch(debounceMs = 0L)
      }
    }
  }
}
