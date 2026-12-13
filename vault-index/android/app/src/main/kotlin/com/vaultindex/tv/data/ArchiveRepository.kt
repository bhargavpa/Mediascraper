package com.vaultindex.tv.data

import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request

object ArchiveRepository {

  private const val SEARCH_CACHE_TTL_MS = 10 * 60 * 1000L

  private data class SearchCacheKey(
    val query: String,
    val scope: MediaScope,
    val deepScrape: Boolean,
    val codecPreset: SearchCodecPreset = SearchCodecPreset.ANY,
    val eraFilter: SearchEraFilter = SearchEraFilter.ALL,
  )
  private data class CachedSearch(val numFound: Long, val items: List<ArchiveItem>, val cachedAtMs: Long)

  private val json = Json { ignoreUnknownKeys = true; isLenient = true }
  private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var cacheRoot: File? = null

  fun initCache(cacheDir: File) {
    cacheRoot = cacheDir
  }

  val httpClient: OkHttpClient by lazy {
    val dispatcher = Dispatcher().apply {
      maxRequests = 32
      maxRequestsPerHost = 12
    }
    OkHttpClient.Builder()
      .dispatcher(dispatcher)
      .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
      .apply {
        val dir = cacheRoot?.let { File(it, "archive_http_cache") }
        if (dir != null) {
          cache(Cache(dir, 24L * 1024L * 1024L))
        }
      }
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .followRedirects(true)
      .followSslRedirects(true)
      .connectionSpecs(
        listOf(
          ConnectionSpec.MODERN_TLS,
          ConnectionSpec.COMPATIBLE_TLS,
          ConnectionSpec.CLEARTEXT,
        ),
      )
      .build()
  }

  private val metadataCache = ConcurrentHashMap<String, List<ArchiveFile>>()
  private val metadataInflight = ConcurrentHashMap<String, CompletableDeferred<List<ArchiveFile>>>()
  private val searchCache = ConcurrentHashMap<SearchCacheKey, CachedSearch>()

  private val hqVideoFormats = setOf(
    "Matroska", "h.264 HD", "h.264", "MPEG4", "MPEG2", "MPEG-TS", "QuickTime",
    "AVI", "WebM", "Motion JPEG", "Apple ProRes", "DV", "Cinepack",
    "DVD Video", "DVD", "Blu-ray", "ISO Image",
  )

  fun isDiscImageName(name: String): Boolean {
    val clean = name.substringBefore('?').lowercase(Locale.ROOT)
    return clean.endsWith(".iso") || clean.endsWith(".img")
  }

  private val losslessAudioFormats = setOf(
    "24bit Flac", "FLAC", "Flac", "WAVE", "Shorten", "SHN", "Apple Lossless", "AIFF", "APE", "WavPack",
  )

  private val stdAudioFormats = setOf(
    "VBR MP3", "MP3", "128Kbps MP3", "64Kbps MP3", "Ogg Vorbis", "AAC", "M4A", "Opus",
  )

  private val subtitleFormats = setOf(
    "SubRip", "WebVTT", "Closed Caption Text", "SubViewer", "SubStation Alpha",
  )

  private val metadataFormats = setOf(
    "Metadata", "Archive BitTorrent", "Item Tile", "Thumbnail", "Animated GIF",
    "Columbia Peaks", "Essentia High GGauss", "Essentia Low GGauss",
    "Essentia High GZ", "Essentia Low GZ", "Flac FingerPrint", "Checksums",
    "Spectrogram", "JPEG Thumb", "Single Page Processed JPEG",
    "Cloth Cover Detection Log", "OCR Page Index", "Page Numbers JSON", "Scandata",
    "Single Page Processed JP2 ZIP", "Djvu XML", "Video Index", "ASR", "JSON", "Unknown",
  )

  private val trustedCollections = setOf(
    "feature_films", "opensource_movies", "prelinger", "film_noir",
    "animationandcartoons", "classic_tv", "moviesandfilms", "silent_films",
    "etree", "audio_music", "librivoxaudio", "opensource_audio", "netlabels",
    "78rpm", "radioprograms", "nasa", "smithsonian", "gutenberg", "americana",
  )

  fun getCachedItemFiles(identifier: String): List<ArchiveFile>? = metadataCache[identifier]

  fun loadCachedStarterSearch(query: String, scope: MediaScope): SearchResponse? {
    val file = cacheRoot?.let { File(it, "last_search_${scope.name}.json") } ?: return null
    if (!file.exists()) return null
    return runCatching {
      val items = json.decodeFromString<List<ArchiveItem>>(file.readText(Charsets.UTF_8))
      if (items.isEmpty()) null else SearchResponse(items.size.toLong(), items, 1L)
    }.getOrNull()
  }

  private fun saveLastSearchToDisk(scope: MediaScope, items: List<ArchiveItem>) {
    val dir = cacheRoot ?: return
    bgScope.launch {
      runCatching {
        File(dir, "last_search_${scope.name}.json").writeText(
          json.encodeToString(items.take(40)),
          Charsets.UTF_8,
        )
      }
    }
  }

  fun prefetchItemBestStream(identifier: String) {
    bgScope.launch {
      runCatching {
        val files = fetchItemFiles(identifier)
        val best = pickBestPlayableFile(files)
        if (best != null) {
          StreamProxyServer.prewarmInBackground(best.downloadUrl)
        }
      }
    }
  }

  suspend fun search(
    rawQuery: String,
    scope: MediaScope,
    sortMode: SortMode,
    deepScrape: Boolean,
    codecPreset: SearchCodecPreset = SearchCodecPreset.ANY,
    eraFilter: SearchEraFilter = SearchEraFilter.ALL,
    forceRefresh: Boolean = false,
  ): SearchResponse = withContext(Dispatchers.IO) {
    val startNs = System.nanoTime()
    val trimmed = rawQuery.trim()
    val directId = extractArchiveIdentifier(trimmed)

    if (directId != null) {
      val files = fetchItemFiles(directId)
      val item = fetchSingleItemSummary(directId, files)
      val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
      return@withContext SearchResponse(
        numFound = 1,
        items = listOf(item),
        latencyMs = ms,
      )
    }

    val cacheKey = SearchCacheKey(trimmed.lowercase(Locale.ROOT), scope, deepScrape, codecPreset, eraFilter)
    if (!forceRefresh) {
      val cached = searchCache[cacheKey]
      if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < SEARCH_CACHE_TTL_MS) {
        val sorted = sortItems(cached.items, sortMode)
        val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        return@withContext SearchResponse(cached.numFound, sorted, ms)
      }
    }

    val tokens = tokenizeQuery(trimmed)
    val nonYearTokens = tokens.filter { !Regex("^(18|19|20)\\d{2}$").matches(it) }
    val yearTokens = tokens.filter { Regex("^(18|19|20)\\d{2}$").matches(it) }
    val titleTokens = nonYearTokens.ifEmpty { tokens }
    val scopeBaseFilter = scope.solrFilter?.let { " AND $it" } ?: ""
    val eraSolr = eraFilter.solrDateFilter?.let { " AND $it" } ?: ""
    val codecSolr = codecPreset.solrBoost?.let { " AND $it" } ?: ""
    val scopeFilter = "$scopeBaseFilter$eraSolr$codecSolr"

    val queries = mutableListOf<Pair<String, String?>>()
    if (titleTokens.isEmpty() || hasAdvancedOperators(trimmed)) {
      queries += ("($trimmed)$scopeFilter" to "downloads desc")
      if (deepScrape) queries += ("($trimmed)$scopeFilter" to null)
    } else {
      val titleAnd = titleTokens.joinToString(" AND ") { escapeSolr(it) }
      val allAnd = tokens.joinToString(" AND ") { escapeSolr(it) }
      val phrase = if (titleTokens.size > 1) "\"${titleTokens.joinToString(" ")}\"" else escapeSolr(titleTokens[0])
      val yearFilter = if (yearTokens.isNotEmpty()) {
        " AND (${yearTokens.joinToString(" AND ") { y -> "title:$y OR year:$y" }})"
      } else {
        ""
      }
      val rowsCount = if (deepScrape) 65 else 36
      queries += ("title:($titleAnd)$yearFilter$scopeFilter" to "downloads desc")
      queries += ("(title:($phrase)^14 OR title:($titleAnd)^9 OR identifier:($titleAnd)^6 OR creator:($titleAnd)^3 OR ($allAnd))$yearFilter$scopeFilter" to null)
      if (deepScrape) {
        queries += ("($titleAnd)$yearFilter$scopeFilter" to "downloads desc")
      }
      val merged = LinkedHashMap<String, ArchiveItem>()
      var maxFound = 0L

      val jobs = queries.map { (q, sort) ->
        async {
          runCatching { executeAdvancedSearch(q, rowsCount, sort, includeDescription = deepScrape, scoreQuery = trimmed) }.getOrNull()
        }
      }
      jobs.awaitAll().forEach { res ->
        if (res != null) {
          maxFound = max(maxFound, res.first)
          res.second.forEach { doc ->
            if (!merged.containsKey(doc.identifier)) {
              merged[doc.identifier] = if (doc.score.total > 0.0) doc else scoreItem(doc, trimmed)
            }
          }
        }
      }

      if (merged.isEmpty()) {
        val fallback = executeAdvancedSearch("($trimmed)$scopeBaseFilter$eraSolr", 32, "downloads desc", includeDescription = deepScrape, scoreQuery = trimmed)
        maxFound = max(maxFound, fallback.first)
        fallback.second.forEach { doc ->
          merged[doc.identifier] = if (doc.score.total > 0.0) doc else scoreItem(doc, trimmed)
        }
      }

      val rankedList = merged.values.toList()
      val totalFound = maxFound.coerceAtLeast(rankedList.size.toLong())
      searchCache[cacheKey] = CachedSearch(totalFound, rankedList, System.currentTimeMillis())
      if (rankedList.isNotEmpty()) saveLastSearchToDisk(scope, rankedList)

      val sorted = sortItems(rankedList, sortMode)
      val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
      return@withContext SearchResponse(totalFound, sorted, ms)
    }

    val merged = LinkedHashMap<String, ArchiveItem>()
    var maxFound = 0L
    queries.map { (q, sort) ->
      async { runCatching { executeAdvancedSearch(q, if (deepScrape) 50 else 36, sort, includeDescription = deepScrape, scoreQuery = trimmed) }.getOrNull() }
    }.awaitAll().forEach { res ->
      if (res != null) {
        maxFound = max(maxFound, res.first)
        res.second.forEach { doc ->
          if (!merged.containsKey(doc.identifier)) {
            merged[doc.identifier] = if (doc.score.total > 0.0) doc else scoreItem(doc, trimmed)
          }
        }
      }
    }
    val rankedList = merged.values.toList()
    val totalFound = maxFound.coerceAtLeast(rankedList.size.toLong())
    searchCache[cacheKey] = CachedSearch(totalFound, rankedList, System.currentTimeMillis())
    if (rankedList.isNotEmpty()) saveLastSearchToDisk(scope, rankedList)

    val sorted = sortItems(rankedList, sortMode)
    val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
    SearchResponse(totalFound, sorted, ms)
  }

  private fun executeAdvancedSearch(
    q: String,
    rows: Int,
    sort: String?,
    includeDescription: Boolean = false,
    scoreQuery: String = q,
  ): Pair<Long, List<ArchiveItem>> {
    val fields = buildList {
      addAll(
        listOf(
          "identifier", "title", "mediatype", "downloads", "format",
          "item_size", "year", "creator", "collection", "avg_rating", "num_reviews",
        ),
      )
      if (includeDescription) add("description")
    }
    val sb = StringBuilder("https://archive.org/advancedsearch.php?q=")
    sb.append(urlEncode(q))
    fields.forEach { sb.append("&fl[]=").append(urlEncode(it)) }
    if (!sort.isNullOrBlank()) sb.append("&sort[]=").append(urlEncode(sort))
    sb.append("&rows=").append(rows).append("&output=json")

    val req = Request.Builder()
      .url(sb.toString())
      .header("User-Agent", "VaultIndexTV/1.0")
      .build()

    var lastException: IOException? = null
    for (attempt in 1..3) {
      try {
        val body = httpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) throw IOException("Archive.org HTTP ${resp.code}")
          resp.body?.string() ?: throw IOException("Empty Archive.org response")
        }

        RustVaultCore.parseSearchDocs(body, scoreQuery)?.let { return it }

        val root = json.parseToJsonElement(body).jsonObject
        val responseObj = root["response"]?.jsonObject ?: return 0L to emptyList()
        val numFound = responseObj["numFound"]?.jsonPrimitive?.longOrNull ?: 0L
        val docsArr = responseObj["docs"]?.jsonArray ?: JsonArray(emptyList())

        val items = docsArr.mapNotNull { el ->
          val obj = el.jsonObject
          val id = obj.str("identifier").takeIf { it.isNotBlank() } ?: return@mapNotNull null
          val formats = obj.strList("format")
          ArchiveItem(
            identifier = id,
            title = obj.str("title").ifBlank { id },
            mediatype = obj.str("mediatype").ifBlank { "other" },
            creator = obj.str("creator"),
            description = stripHtml(obj.str("description")),
            year = obj.str("year").take(4).toIntOrNull() ?: 0,
            downloads = obj["downloads"]?.jsonPrimitive?.longOrNull ?: 0L,
            itemSize = obj["item_size"]?.jsonPrimitive?.longOrNull ?: 0L,
            avgRating = obj["avg_rating"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            numReviews = obj["num_reviews"]?.jsonPrimitive?.longOrNull?.toInt() ?: 0,
            formats = formats,
            contentFormats = formats.filter { !metadataFormats.contains(it) },
            collections = obj.strList("collection"),
          )
        }
        return numFound to items
      } catch (e: IOException) {
        lastException = e
        if (attempt < 3) {
          Thread.sleep(attempt * 1500L) // 1.5s, 3s backoff
        }
      }
    }
    throw lastException ?: IOException("Archive.org search failed after retries")
  }

  private fun fetchSingleItemSummary(id: String, files: List<ArchiveFile>): ArchiveItem {
    val req = Request.Builder()
      .url("https://archive.org/metadata/${urlEncode(id)}/metadata")
      .header("User-Agent", "VaultIndexTV/1.0")
      .build()
    val body = httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) throw IOException("Metadata HTTP ${resp.code}")
      resp.body?.string() ?: "{}"
    }
    val obj = runCatching { json.parseToJsonElement(body).jsonObject["result"]?.jsonObject }.getOrNull()
    val formats = files.map { it.format }.distinct()
    return ArchiveItem(
      identifier = id,
      title = obj?.str("title")?.ifBlank { id } ?: id,
      mediatype = obj?.str("mediatype")?.ifBlank { "movies" } ?: "movies",
      creator = obj?.str("creator") ?: "",
      description = stripHtml(obj?.str("description") ?: ""),
      year = obj?.str("year")?.take(4)?.toIntOrNull() ?: 0,
      formats = formats,
      contentFormats = formats.filter { !metadataFormats.contains(it) },
      collections = obj?.strList("collection") ?: emptyList(),
      score = ScoreBreakdown(95.0, 45.0, 22.0, 28.0),
    )
  }

  suspend fun fetchItemFiles(identifier: String): List<ArchiveFile> = withContext(Dispatchers.IO) {
    metadataCache[identifier]?.let { return@withContext it }

    val existing = metadataInflight[identifier]
    if (existing != null) return@withContext existing.await()

    val deferred = CompletableDeferred<List<ArchiveFile>>()
    val prev = metadataInflight.putIfAbsent(identifier, deferred)
    if (prev != null) return@withContext prev.await()

    try {
      val req = Request.Builder()
        .url("https://archive.org/metadata/${urlEncode(identifier)}")
        .header("User-Agent", "VaultIndexTV/2.0")
        .build()

      val body = httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) throw IOException("Metadata HTTP ${resp.code}")
        resp.body?.string() ?: throw IOException("Empty metadata response")
      }

      RustVaultCore.parseMetadataFiles(body, identifier)?.let { rustRes ->
        val parsed = rustRes.getOrThrow()
        metadataCache[identifier] = parsed
        deferred.complete(parsed)
        return@withContext parsed
      }

      val root = json.parseToJsonElement(body).jsonObject
      if (root["is_dark"]?.jsonPrimitive?.contentOrNull == "true") {
        throw IOException("Item is unavailable/dark on Archive.org")
      }

      val filesArr = root["files"]?.jsonArray ?: JsonArray(emptyList())
      val parsed = filesArr.mapNotNull { el ->
        val obj = el.jsonObject
        val name = obj.str("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val format = obj.str("format").ifBlank { "Unknown" }
        val source = obj.str("source").ifBlank { "unknown" }
        val sizeBytes = obj.str("size").toLongOrNull() ?: obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
        val width = obj.str("width").toIntOrNull() ?: 0
        val height = obj.str("height").toIntOrNull() ?: 0
        val rawLen = obj.str("length")
        val durSec = parseDurationToSeconds(rawLen)
        val durLabel = formatDuration(durSec)
        val category = classifyFileCategory(name, format)
        ArchiveFile(
          name = name,
          format = format,
          source = source,
          sizeBytes = sizeBytes,
          width = width,
          height = height,
          durationSec = durSec,
          durationLabel = durLabel,
          bitrate = obj.str("bitrate").let { if (it.isNotBlank()) "$it kbps" else "" },
          md5 = obj.str("md5"),
          category = category,
          downloadUrl = buildDownloadUrl(identifier, name),
          title = obj.str("title"),
        )
      }
      metadataCache[identifier] = parsed
      deferred.complete(parsed)
      parsed
    } catch (t: Throwable) {
      deferred.completeExceptionally(t)
      throw t
    } finally {
      metadataInflight.remove(identifier)
    }
  }

  fun pickBestPlayableFile(files: List<ArchiveFile>): ArchiveFile? {
    val candidates = files.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true) &&
        it.sizeBytes > 0L
    }
    if (candidates.isEmpty()) return null
    return candidates.maxByOrNull { f ->
      var s = 0.0
      if (f.source == "original") s += 35.0
      if (isDiscImageName(f.name)) {
        // Disc images need libdvdnav/libbluray or VLC/Kodi; prefer direct video containers when present
        s -= 18.0
      } else if (Regex("\\.(mp4|mpeg4|mkv|webm|m4v|mov|avi|mpg|mpeg|vob|m2ts|mts|ts|flac|mp3|ogg|oga|m4a|wav)$", RegexOption.IGNORE_CASE).containsMatchIn(f.name)) {
        s += 28.0
      }
      if (hqVideoFormats.contains(f.format) || losslessAudioFormats.contains(f.format)) s += 20.0
      if (f.format in setOf("Matroska", "h.264 HD", "MPEG4", "24bit Flac", "Flac", "FLAC")) s += 16.0
      if (f.width > 0 && f.height > 0) s += min(35.0, (f.width * f.height) / 10_000.0)
      if (Regex("smaller|512kb|64kb|_low", RegexOption.IGNORE_CASE).containsMatchIn(f.name)) s -= 25.0
      s += min(14.0, log10((f.sizeBytes + 1).toDouble()) * 1.4)
      s
    }
  }

  fun pickSubtitleUrls(files: List<ArchiveFile>): List<String> =
    files.filter {
      it.category == FileCategory.SUBTITLES &&
        Regex("\\.(srt|vtt|ass|ssa)$", RegexOption.IGNORE_CASE).containsMatchIn(it.name)
    }.map { it.downloadUrl }

  suspend fun importM3uFromUrl(url: String): List<BucketTrack> = withContext(Dispatchers.IO) {
    val req = Request.Builder().url(url).header("User-Agent", "VaultIndexTV/1.0").build()
    val body = httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) throw IOException("Playlist HTTP ${resp.code}")
      resp.body?.string() ?: throw IOException("Empty playlist")
    }
    parseM3u(body)
  }

  fun parseM3u(text: String): List<BucketTrack> {
    RustVaultCore.parseM3u(text)?.let { return it }
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val tracks = mutableListOf<BucketTrack>()
    var pendingTitle = ""
    var pendingDur = -1
    var pendingLogo = ""

    for (line in lines) {
      if (line.startsWith("#EXTINF:", ignoreCase = true)) {
        val after = line.substring(8)
        val commaIdx = after.indexOf(',')
        val metaPart = if (commaIdx >= 0) after.substring(0, commaIdx) else after
        pendingTitle = if (commaIdx >= 0) after.substring(commaIdx + 1).trim() else ""
        pendingDur = metaPart.split(' ', limit = 2).firstOrNull()?.toIntOrNull() ?: -1
        val logoMatch = Regex("""tvg-logo="([^"]+)"""").find(metaPart)
        pendingLogo = logoMatch?.groupValues?.getOrNull(1).orEmpty()
      } else if (!line.startsWith("#")) {
        val fallback = line.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
        val title = pendingTitle.ifBlank { fallback.ifBlank { "Stream ${tracks.size + 1}" } }
        val isAudio = Regex("\\.(mp3|flac|ogg|oga|wav|m4a|opus)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(line)
        val extFmt = line.substringBefore('?').substringAfterLast('.', "").uppercase(Locale.ROOT)
          .takeIf { it in setOf("MKV", "MP4", "M4V", "WEBM", "AVI", "MOV", "M3U8", "FLAC", "WAV", "MP3", "OGG", "M4A", "OPUS") }
        tracks += BucketTrack(
          id = "t_${System.nanoTime()}_${tracks.size}",
          title = title,
          url = line,
          durationSec = pendingDur,
          format = extFmt ?: if (isAudio) "Audio" else "Video",
          category = if (isAudio) FileCategory.AUDIO else FileCategory.VIDEO,
          logoUrl = pendingLogo,
        )
        pendingTitle = ""
        pendingDur = -1
        pendingLogo = ""
      }
    }
    return tracks
  }

  fun buildM3u8Text(bucket: StreamBucket, iptvExtended: Boolean = false): String {
    val sb = StringBuilder("#EXTM3U\n#PLAYLIST:${bucket.name.replace('\n', ' ')}\n")
    for (t in bucket.tracks) {
      val cleanTitle = t.title.replace('\n', ' ').replace('\r', ' ').trim()
      if (iptvExtended) {
        val logo = if (t.logoUrl.isNotBlank()) """ tvg-logo="${t.logoUrl}"""" else ""
        val grp = """ group-title="${bucket.name.replace('"', '\'')}""""
        sb.append("#EXTINF:${t.durationSec}$logo$grp,$cleanTitle\n")
      } else {
        sb.append("#EXTINF:${t.durationSec},$cleanTitle\n")
      }
      sb.append(t.url).append('\n')
    }
    return sb.toString()
  }

  fun sortItems(items: List<ArchiveItem>, mode: SortMode): List<ArchiveItem> =
    when (mode) {
      SortMode.TITLE_MATCH -> items.sortedWith(compareByDescending<ArchiveItem> { it.score.match }.thenByDescending { it.score.total })
      SortMode.QUALITY -> items.sortedWith(compareByDescending<ArchiveItem> { it.score.quality }.thenByDescending { it.score.total })
      SortMode.DOWNLOADS -> items.sortedWith(compareByDescending<ArchiveItem> { it.downloads }.thenByDescending { it.score.total })
      SortMode.RATING -> items.sortedWith(compareByDescending<ArchiveItem> { it.avgRating }.thenByDescending { it.numReviews }.thenByDescending { it.downloads })
      SortMode.SIZE -> items.sortedWith(compareByDescending<ArchiveItem> { it.itemSize }.thenByDescending { it.score.total })
      SortMode.YEAR_DESC -> items.sortedWith(compareByDescending<ArchiveItem> { it.year }.thenByDescending { it.score.total })
      SortMode.COMPOSITE -> items.sortedWith(compareByDescending<ArchiveItem> { it.score.total }.thenByDescending { it.downloads })
    }

  private fun scoreItem(doc: ArchiveItem, query: String): ArchiveItem {
    val tokens = tokenizeQuery(query)
    val nonYear = tokens.filter { !Regex("^(18|19|20)\\d{2}$").matches(it) }
    val yearTokens = tokens.filter { Regex("^(18|19|20)\\d{2}$").matches(it) }

    val titleLow = doc.title.lowercase(Locale.ROOT)
    val idLow = doc.identifier.lowercase(Locale.ROOT)
    val creatorLow = doc.creator.lowercase(Locale.ROOT)
    val descLow = doc.description.lowercase(Locale.ROOT)

    var matchPts = 0.0
    val checkTokens = nonYear.ifEmpty { tokens }
    val cleanQuery = nonYear.joinToString(" ")
    val cleanTitle = titleLow.replace(Regex("[^a-z0-9]+"), " ").trim()

    if (checkTokens.isEmpty()) {
      matchPts = 36.0
    } else {
      val titleHits = checkTokens.count { titleLow.contains(it) }
      val idHits = checkTokens.count { idLow.contains(it) }
      val creatorHits = checkTokens.count { creatorLow.contains(it) }
      val descHits = checkTokens.count { descLow.contains(it) }
      val ratio = titleHits.toDouble() / checkTokens.size

      matchPts += when {
        cleanQuery.isNotBlank() && cleanTitle == cleanQuery -> 40.0
        cleanQuery.isNotBlank() && cleanTitle.startsWith(cleanQuery) -> 35.0
        cleanQuery.isNotBlank() && cleanTitle.contains(cleanQuery) -> 32.0
        ratio == 1.0 -> 27.0
        else -> ratio * 20.0
      }
      if (ratio == 1.0 && cleanTitle.length <= max(cleanQuery.length + 18, 36)) matchPts += 3.0
      matchPts += min(5.0, (idHits.toDouble() / checkTokens.size) * 5.0)
      matchPts += min(6.0, (creatorHits.toDouble() / checkTokens.size) * 6.0)
      if (titleHits == 0) matchPts += min(8.0, (descHits.toDouble() / checkTokens.size) * 8.0)
      if (yearTokens.isNotEmpty() && doc.year.toString() in yearTokens) matchPts += 5.0
    }
    matchPts = min(45.0, matchPts)

    var qualityPts = 0.0
    val hasHqVideo = doc.formats.any { hqVideoFormats.contains(it) }
    val hasLossless = doc.formats.any { losslessAudioFormats.contains(it) }
    val hasStdAudio = doc.formats.any { stdAudioFormats.contains(it) }
    val hasSubs = doc.formats.any { subtitleFormats.contains(it) }

    qualityPts += when {
      hasHqVideo || hasLossless -> 12.0
      hasStdAudio || doc.contentFormats.isNotEmpty() -> 7.0
      else -> 0.0
    }
    if (doc.formats.any { it in setOf("Matroska", "24bit Flac", "Flac", "FLAC", "h.264 HD") }) qualityPts += 4.0
    if (hasSubs) qualityPts += 3.0
    qualityPts += min(6.0, doc.contentFormats.size * 1.1)
    if (doc.itemSize in 1 until 40_000 && doc.mediatype in setOf("movies", "audio")) {
      qualityPts = max(0.0, qualityPts - 6.0)
    }
    qualityPts = min(25.0, qualityPts)

    var popPts = 0.0
    if (doc.downloads > 0) popPts += min(20.0, log10((doc.downloads + 1).toDouble()) * 3.35)
    if (doc.avgRating > 0.0 && doc.numReviews > 0) {
      popPts += (doc.avgRating / 5.0) * min(1.0, doc.numReviews / 5.0) * 6.0
    }
    if (doc.collections.any { trustedCollections.contains(it.lowercase(Locale.ROOT)) }) popPts += 4.0
    popPts = min(30.0, popPts)

    val total = ((matchPts + qualityPts + popPts) * 10.0).roundToInt() / 10.0
    val breakdown = ScoreBreakdown(
      total = total,
      match = (matchPts * 10.0).roundToInt() / 10.0,
      quality = (qualityPts * 10.0).roundToInt() / 10.0,
      popularity = (popPts * 10.0).roundToInt() / 10.0,
    )
    return doc.copy(score = breakdown)
  }

  fun classifyFileCategory(name: String, format: String): FileCategory {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    if (subtitleFormats.contains(format) || ext in setOf("srt", "vtt", "ass", "ssa", "sub")) {
      return FileCategory.SUBTITLES
    }
    if (hqVideoFormats.contains(format) || ext in setOf("mp4", "mpeg4", "mkv", "avi", "mov", "ogv", "webm", "mpg", "mpeg", "m4v", "flv", "wmv", "vob", "m2ts", "mts", "ts", "iso", "img")) {
      return FileCategory.VIDEO
    }
    if (losslessAudioFormats.contains(format) || stdAudioFormats.contains(format) || ext in setOf("flac", "mp3", "ogg", "oga", "wav", "m4a", "aac", "shn", "ape", "opus", "aiff", "dts", "dtshd", "ac3", "eac3", "mka")) {
      return FileCategory.AUDIO
    }
    if (ext in setOf("jpg", "jpeg", "png", "webp", "gif", "tif", "tiff", "bmp", "jp2") || format.contains("JPEG") || format.contains("PNG")) {
      return FileCategory.IMAGES
    }
    if (metadataFormats.contains(format) || ext in setOf("xml", "sqlite", "torrent", "mrc")) {
      return FileCategory.METADATA
    }
    return FileCategory.DOCS_ARCHIVES
  }

  private fun buildDownloadUrl(identifier: String, fileName: String): String {
    val safePath = fileName.split('/').joinToString("/") { seg ->
      URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
    }
    return "https://archive.org/download/${URLEncoder.encode(identifier, "UTF-8").replace("+", "%20")}/$safePath"
  }

  private fun extractArchiveIdentifier(input: String): String? {
    val m = Regex("archive\\.org/(?:details|metadata|download)/([^/?#\\s]+)", RegexOption.IGNORE_CASE).find(input)
    if (m != null) return m.groupValues[1]
    if (input.startsWith("id:", ignoreCase = true)) return input.substring(3).trim()
    return null
  }

  private fun tokenizeQuery(q: String): List<String> =
    q.replace(Regex("[\"'()]"), " ")
      .replace(Regex("\\b(AND|OR|NOT)\\b", RegexOption.IGNORE_CASE), " ")
      .lowercase(Locale.ROOT)
      .split(Regex("[^a-z0-9]+"))
      .filter { it.length >= 2 }
      .distinct()

  private fun hasAdvancedOperators(q: String): Boolean =
    Regex("[:()\"]|\\b(AND|OR|NOT)\\b").containsMatchIn(q)

  private fun escapeSolr(token: String): String =
    token.replace(Regex("([+\\-&|!(){}\\[\\]^\"~*?:\\\\/])"), "\\\\$1")

  private fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8")

  private fun stripHtml(raw: String): String =
    raw.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

  private fun parseDurationToSeconds(len: String): Int {
    if (len.isBlank()) return -1
    val str = len.trim()
    if (str.contains(':')) {
      val parts = str.split(':').mapNotNull { it.toDoubleOrNull() }
      return when (parts.size) {
        3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).roundToInt()
        2 -> (parts[0] * 60 + parts[1]).roundToInt()
        else -> -1
      }
    }
    val num = str.toDoubleOrNull() ?: return -1
    return if (num > 0) num.roundToInt() else -1
  }

  private fun formatDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
  }

  private fun JsonObject.str(key: String): String {
    val el: JsonElement = this[key] ?: return ""
    return when (el) {
      is JsonPrimitive -> el.contentOrNull.orEmpty()
      is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", ")
      else -> ""
    }
  }

  private fun JsonObject.strList(key: String): List<String> {
    val el: JsonElement = this[key] ?: return emptyList()
    return when (el) {
      is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() }
      is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
      else -> emptyList()
    }
  }
}
