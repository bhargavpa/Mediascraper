package com.vaultindex.tv.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request

data class ResolvedStreamTarget(
  val originalUrl: String,
  val resolvedUrl: String,
  val contentLength: Long,
  val contentType: String,
  val supportsRanges: Boolean,
  val resolvedAtMs: Long,
)

private data class ChunkKey(val url: String, val chunkIndex: Long)

object StreamProxyServer {

  private const val CHUNK_SIZE = 512 * 1024 // 512 KB chunks for fast first-byte + parallel read-ahead
  private const val READ_AHEAD_CHUNKS = 4   // 2 MB parallel pipeline ahead of current playback cursor
  private const val MAX_CACHE_BYTES = 24 * 1024 * 1024 // 24 MB safe LRU ceiling for Google TV RAM
  private const val TARGET_TTL_MS = 25 * 60 * 1000L

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val streamingHttpClient: OkHttpClient by lazy {
    val dispatcher = Dispatcher().apply {
      maxRequests = 32
      maxRequestsPerHost = 12
    }
    OkHttpClient.Builder()
      .dispatcher(dispatcher)
      .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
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

  private val targetCache = ConcurrentHashMap<String, ResolvedStreamTarget>()
  private val targetInflight = ConcurrentHashMap<String, CompletableDeferred<ResolvedStreamTarget>>()
  private val chunkInflight = ConcurrentHashMap<ChunkKey, CompletableDeferred<ByteArray?>>()
  private val localPlaylists = ConcurrentHashMap<String, String>()

  private val lruMap = LinkedHashMap<ChunkKey, ByteArray>(64, 0.75f, true)
  private var currentCacheBytes = 0L

  private fun lruGet(key: ChunkKey): ByteArray? = synchronized(lruMap) {
    lruMap[key]
  }

  private fun lruPut(key: ChunkKey, value: ByteArray) = synchronized(lruMap) {
    lruMap.remove(key)?.let { old -> currentCacheBytes -= old.size }
    lruMap[key] = value
    currentCacheBytes += value.size
    val it = lruMap.entries.iterator()
    while (currentCacheBytes > MAX_CACHE_BYTES && it.hasNext()) {
      val eldest = it.next()
      currentCacheBytes -= eldest.value.size
      it.remove()
    }
  }

  val cacheHits = AtomicLong(0L)
  val bytesFetched = AtomicLong(0L)

  @Volatile
  private var serverSocket: ServerSocket? = null

  @Volatile
  private var boundPort: Int = -1

  fun totalCacheHits(): Long = if (RustVaultCore.isAvailable) RustVaultCore.proxyStats().first else cacheHits.get()

  fun ensureStarted(): Int {
    if (RustVaultCore.isAvailable) {
      if (boundPort > 0) return boundPort
      val rustPort = RustVaultCore.startProxy()
      if (rustPort > 0) {
        boundPort = rustPort
        return rustPort
      }
    }
    if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
    synchronized(this) {
      if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
      val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
      val sock = ServerSocket(0, 64, loopback)
      serverSocket = sock
      boundPort = sock.localPort
      scope.launch { acceptLoop(sock) }
      return boundPort
    }
  }

  fun localStreamUrl(remoteUrl: String): String {
    if (boundPort > 0 && remoteUrl.startsWith("http://127.0.0.1:$boundPort/")) return remoteUrl
    val port = ensureStarted()
    val rawName = remoteUrl.substringBefore('?').substringAfterLast('/', "stream.mp4")
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .ifBlank { "stream.mp4" }
    val enc = URLEncoder.encode(remoteUrl, "UTF-8")
    return "http://127.0.0.1:$port/stream/$rawName?u=$enc"
  }

  fun publishLocalPlaylist(slug: String, m3u8Content: String): String {
    val port = ensureStarted()
    val cleanSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "-").ifBlank { "bucket" }
    if (RustVaultCore.isAvailable) {
      RustVaultCore.publishPlaylist(cleanSlug, m3u8Content)
    } else {
      localPlaylists[cleanSlug] = m3u8Content
    }
    return "http://127.0.0.1:$port/playlist/$cleanSlug.m3u8"
  }

  fun clearMemoryCache() {
    if (RustVaultCore.isAvailable) {
      RustVaultCore.clearProxyCache()
    }
    synchronized(lruMap) {
      lruMap.clear()
      currentCacheBytes = 0L
    }
    targetCache.clear()
  }

  fun getCachedTarget(originalUrl: String): ResolvedStreamTarget? {
    val cached = targetCache[originalUrl] ?: return null
    if (System.currentTimeMillis() - cached.resolvedAtMs > TARGET_TTL_MS) {
      targetCache.remove(originalUrl)
      return null
    }
    return cached
  }

  suspend fun resolveTarget(originalUrl: String): ResolvedStreamTarget {
    getCachedTarget(originalUrl)?.let { return it }

    val existing = targetInflight[originalUrl]
    if (existing != null) return existing.await()

    val deferred = CompletableDeferred<ResolvedStreamTarget>()
    val prev = targetInflight.putIfAbsent(originalUrl, deferred)
    if (prev != null) return prev.await()

    try {
      val resolved = probeRemoteTarget(originalUrl)
      targetCache[originalUrl] = resolved
      deferred.complete(resolved)
      return resolved
    } catch (t: Throwable) {
      deferred.completeExceptionally(t)
      throw t
    } finally {
      targetInflight.remove(originalUrl)
    }
  }

  fun prewarmInBackground(originalUrl: String) {
    if (originalUrl.isBlank() || originalUrl.startsWith("http://127.0.0.1:")) return
    if (RustVaultCore.isAvailable) {
      RustVaultCore.prewarmProxy(originalUrl)
      return
    }
    scope.launch {
      runCatching {
        val target = resolveTarget(originalUrl)
        if (target.supportsRanges && target.contentLength > 0L) {
          // Warm head chunk (index 0) and tail probe chunk so MKV/MP4 Cues & moov load instantly
          launch { fetchChunk(target, 0L) }
          if (target.contentLength > CHUNK_SIZE * 2L) {
            val lastIdx = (target.contentLength - 1L) / CHUNK_SIZE
            launch { fetchChunk(target, lastIdx) }
          }
        }
      }
    }
  }

  private fun canonicalArchiveDownloadUrl(url: String): String? {
    val idx = url.indexOf("/items/")
    if (idx < 0 || !url.contains("archive.org/", ignoreCase = true)) return null
    if (url.startsWith("https://archive.org/download/", ignoreCase = true)) return null
    val tail = url.substring(idx + "/items/".length).trimStart('/')
    if (tail.isBlank()) return null
    return "https://archive.org/download/$tail"
  }

  private fun probeRemoteTarget(originalUrl: String): ResolvedStreamTarget {
    val primary = probeSingleUrl(originalUrl, originalUrl)
    if (primary != null && primary.contentLength > 0L) return primary

    val fallbackUrl = canonicalArchiveDownloadUrl(originalUrl)
    if (fallbackUrl != null) {
      val secondary = probeSingleUrl(originalUrl, fallbackUrl)
      if (secondary != null) return secondary
    }

    return primary ?: ResolvedStreamTarget(
      originalUrl = originalUrl,
      resolvedUrl = originalUrl,
      contentLength = -1L,
      contentType = resolveMime(null, originalUrl),
      supportsRanges = false,
      resolvedAtMs = System.currentTimeMillis(),
    )
  }

  private fun probeSingleUrl(originalUrl: String, targetUrl: String): ResolvedStreamTarget? {
    val headReq = Request.Builder()
      .url(targetUrl)
      .head()
      .header("User-Agent", "VaultIndexTV/2.3")
      .build()

    runCatching {
      streamingHttpClient.newCall(headReq).execute().use { resp ->
        if (resp.isSuccessful) {
          val finalUrl = resp.request.url.toString()
          val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
          val acceptRanges = resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
          val ct = resolveMime(resp.header("Content-Type"), finalUrl)
          if (len > 0L) {
            return ResolvedStreamTarget(
              originalUrl = originalUrl,
              resolvedUrl = finalUrl,
              contentLength = len,
              contentType = ct,
              supportsRanges = acceptRanges || finalUrl.contains("archive.org"),
              resolvedAtMs = System.currentTimeMillis(),
            )
          }
        }
      }
    }

    // Fallback: 1-byte Range probe handles servers that reject HEAD or omit Content-Length on HEAD
    val rangeReq = Request.Builder()
      .url(targetUrl)
      .header("Range", "bytes=0-0")
      .header("User-Agent", "VaultIndexTV/2.3")
      .build()

    return runCatching {
      streamingHttpClient.newCall(rangeReq).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val finalUrl = resp.request.url.toString()
        val contentRange = resp.header("Content-Range").orEmpty()
        val totalFromCr = contentRange.substringAfter('/', "").toLongOrNull()
        val len = totalFromCr ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
        val supportsRange = resp.code == 206 || resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
        val ct = resolveMime(resp.header("Content-Type"), finalUrl)
        ResolvedStreamTarget(
          originalUrl = originalUrl,
          resolvedUrl = finalUrl,
          contentLength = len,
          contentType = ct,
          supportsRanges = supportsRange && len > 0L,
          resolvedAtMs = System.currentTimeMillis(),
        )
      }
    }.getOrNull()
  }

  private fun acceptLoop(sock: ServerSocket) {
    while (!sock.isClosed) {
      try {
        val client = sock.accept()
        scope.launch { handleClient(client) }
      } catch (_: IOException) {
        break
      }
    }
  }

  private suspend fun handleClient(socket: Socket) {
    try {
      handleClientInternal(socket)
    } catch (_: IOException) {
      // Expected when player aborts or seeks mid-stream
    } catch (_: Throwable) {
      // Keep proxy acceptor healthy on malformed requests
    }
  }

  private suspend fun handleClientInternal(socket: Socket) {
    socket.use { sock ->
      sock.tcpNoDelay = true
      sock.soTimeout = 30_000
      val input = BufferedInputStream(sock.getInputStream(), 8192)
      val output = BufferedOutputStream(sock.getOutputStream(), 65536)

      val requestLines = readHttpHeaderLines(input)
      if (requestLines.isEmpty()) return

      val parts = requestLines[0].split(' ')
      if (parts.size < 2) return
      val method = parts[0].uppercase(Locale.ROOT)
      val pathAndQuery = parts[1]

      if (pathAndQuery.startsWith("/playlist/")) {
        val slug = pathAndQuery.removePrefix("/playlist/").substringBefore(".m3u8").substringBefore('?')
        val m3u8 = localPlaylists[slug]
        if (m3u8 == null) {
          writeSimpleResponse(output, "404 Not Found", "text/plain", "Playlist not found".toByteArray())
        } else {
          writeSimpleResponse(output, "200 OK", "application/vnd.apple.mpegurl; charset=utf-8", m3u8.toByteArray(Charsets.UTF_8))
        }
        return
      }

      if (!pathAndQuery.startsWith("/stream")) {
        writeSimpleResponse(output, "404 Not Found", "text/plain", "Not found".toByteArray())
        return
      }

      val query = pathAndQuery.substringAfter('?', "")
      val encodedRemote = query.split('&')
        .firstOrNull { it.startsWith("u=") }
        ?.substring(2)
        ?.let { URLDecoder.decode(it, "UTF-8") }

      if (encodedRemote.isNullOrBlank()) {
        writeSimpleResponse(output, "400 Bad Request", "text/plain", "Missing ?u= parameter".toByteArray())
        return
      }

      var rangeHeader: String? = null
      for (i in 1 until requestLines.size) {
        val line = requestLines[i]
        if (line.startsWith("Range:", ignoreCase = true)) {
          rangeHeader = line.substringAfter(':').trim()
        }
      }

      val target = try {
        resolveTarget(encodedRemote)
      } catch (e: Exception) {
        writeSimpleResponse(output, "502 Bad Gateway", "text/plain", (e.message ?: "Upstream error").toByteArray())
        return
      }

      if (!target.supportsRanges || target.contentLength <= 0L) {
        streamDirectPassthrough(target, method, output)
        return
      }

      val total = target.contentLength
      val parsedRange = parseRangeHeader(rangeHeader, total)
      val isPartial = parsedRange != null
      val start = parsedRange?.first ?: 0L
      val end = parsedRange?.second ?: (total - 1L)
      if (start > end || start < 0L || end >= total) {
        val hdr = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.flush()
        return
      }

      val contentLen = end - start + 1L
      val statusLine = if (isPartial) "206 Partial Content" else "200 OK"
      val headers = buildString {
        append("HTTP/1.1 ").append(statusLine).append("\r\n")
        append("Content-Type: ").append(target.contentType).append("\r\n")
        append("Accept-Ranges: bytes\r\n")
        append("Content-Length: ").append(contentLen).append("\r\n")
        if (isPartial) {
          append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
        }
        append("Connection: close\r\n\r\n")
      }
      output.write(headers.toByteArray(Charsets.US_ASCII))
      output.flush()

      if (method == "HEAD") return

      // Distinguish tiny header/tail probes vs real playback cursor so probes don't trigger excessive read-ahead
      val isSmallProbe = isPartial && contentLen <= 64 * 1024L
      var cursor = start
      while (cursor <= end) {
        val chunkIdx = cursor / CHUNK_SIZE
        val chunkOffset = (cursor % CHUNK_SIZE).toInt()

        if (!isSmallProbe) {
          val maxChunkIdx = (total - 1L) / CHUNK_SIZE
          for (ahead in 1..READ_AHEAD_CHUNKS) {
            val nextIdx = chunkIdx + ahead
            if (nextIdx <= maxChunkIdx) {
              val key = ChunkKey(target.resolvedUrl, nextIdx)
              if (lruGet(key) == null && !chunkInflight.containsKey(key)) {
                scope.launch { runCatching { fetchChunk(target, nextIdx) } }
              }
            }
          }
        }

        val chunkBytes = fetchChunk(target, chunkIdx)
          ?: throw IOException("Failed to fetch chunk $chunkIdx for ${target.resolvedUrl}")

        val availableInChunk = chunkBytes.size - chunkOffset
        if (availableInChunk <= 0) break
        val toWrite = min(availableInChunk.toLong(), end - cursor + 1L).toInt()
        output.write(chunkBytes, chunkOffset, toWrite)
        cursor += toWrite
      }
      output.flush()
    }
  }

  private suspend fun fetchChunk(target: ResolvedStreamTarget, chunkIdx: Long, allowRefresh: Boolean = true): ByteArray? {
    val key = ChunkKey(target.resolvedUrl, chunkIdx)
    lruGet(key)?.let { cached ->
      cacheHits.incrementAndGet()
      return cached
    }

    val existing = chunkInflight[key]
    if (existing != null) return existing.await()

    val deferred = CompletableDeferred<ByteArray?>()
    val prev = chunkInflight.putIfAbsent(key, deferred)
    if (prev != null) return prev.await()

    try {
      val chunkStart = chunkIdx * CHUNK_SIZE
      if (chunkStart >= target.contentLength) {
        deferred.complete(ByteArray(0))
        return ByteArray(0)
      }
      val chunkEnd = min(target.contentLength - 1L, chunkStart + CHUNK_SIZE - 1L)
      var activeTarget = target
      var bytes: ByteArray? = null

      for (attempt in 0..1) {
        val req = Request.Builder()
          .url(activeTarget.resolvedUrl)
          .header("Range", "bytes=$chunkStart-$chunkEnd")
          .header("User-Agent", "VaultIndexTV/2.0")
          .build()

        val codeAndBytes = streamingHttpClient.newCall(req).execute().use { resp ->
          if (resp.isSuccessful) {
            resp.code to (resp.body?.bytes() ?: ByteArray(0))
          } else {
            resp.code to null
          }
        }
        val b = codeAndBytes.second
        if (b != null) {
          bytes = b
          break
        }
        val code = codeAndBytes.first
        if (allowRefresh && attempt == 0 && (code == 403 || code == 404 || code == 410)) {
          targetCache.remove(activeTarget.originalUrl)
          activeTarget = probeRemoteTarget(activeTarget.originalUrl)
          targetCache[activeTarget.originalUrl] = activeTarget
        } else {
          throw IOException("Range HTTP $code")
        }
      }

      val finalBytes = bytes ?: throw IOException("Empty chunk")
      bytesFetched.addAndGet(finalBytes.size.toLong())
      if (finalBytes.isNotEmpty()) {
        lruPut(ChunkKey(activeTarget.resolvedUrl, chunkIdx), finalBytes)
        if (activeTarget.resolvedUrl != target.resolvedUrl) {
          lruPut(key, finalBytes)
        }
      }
      deferred.complete(finalBytes)
      return finalBytes
    } catch (t: Throwable) {
      deferred.complete(null)
      return null
    } finally {
      chunkInflight.remove(key)
    }
  }

  private fun streamDirectPassthrough(
    target: ResolvedStreamTarget,
    method: String,
    output: BufferedOutputStream,
  ) {
    val req = Request.Builder()
      .url(target.resolvedUrl)
      .apply { if (method == "HEAD") head() }
      .header("User-Agent", "VaultIndexTV/2.0")
      .build()

    streamingHttpClient.newCall(req).execute().use { resp ->
      val len = resp.header("Content-Length")?.toLongOrNull()
      val hdr = buildString {
        append("HTTP/1.1 ").append(resp.code).append(' ').append(resp.message.ifBlank { "OK" }).append("\r\n")
        append("Content-Type: ").append(target.contentType).append("\r\n")
        if (len != null && len >= 0L) append("Content-Length: ").append(len).append("\r\n")
        append("Connection: close\r\n\r\n")
      }
      output.write(hdr.toByteArray(Charsets.US_ASCII))
      output.flush()
      if (method == "HEAD") return
      val bodyStream = resp.body?.byteStream() ?: return
      val buf = ByteArray(64 * 1024)
      while (true) {
        val n = bodyStream.read(buf)
        if (n < 0) break
        output.write(buf, 0, n)
      }
      output.flush()
    }
  }

  private fun parseRangeHeader(header: String?, totalLength: Long): Pair<Long, Long>? {
    if (header.isNullOrBlank()) return null
    val spec = header.trim().removePrefix("bytes=").substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startStr = spec.substring(0, dash).trim()
    val endStr = spec.substring(dash + 1).trim()
    return if (startStr.isEmpty()) {
      val suffixLen = endStr.toLongOrNull() ?: return null
      val start = (totalLength - suffixLen).coerceAtLeast(0L)
      start to (totalLength - 1L)
    } else {
      val start = startStr.toLongOrNull() ?: return null
      val end = if (endStr.isEmpty()) totalLength - 1L else min(endStr.toLongOrNull() ?: (totalLength - 1L), totalLength - 1L)
      start to end
    }
  }

  private fun readHttpHeaderLines(input: BufferedInputStream): List<String> {
    val lines = mutableListOf<String>()
    val sb = StringBuilder()
    while (true) {
      val b = input.read()
      if (b < 0) break
      if (b == '\n'.code) {
        val line = sb.toString().trimEnd('\r')
        sb.setLength(0)
        if (line.isEmpty()) break
        lines += line
        if (lines.size > 64) break
      } else {
        sb.append(b.toChar())
      }
    }
    return lines
  }

  private fun writeSimpleResponse(output: BufferedOutputStream, status: String, mime: String, body: ByteArray) {
    val hdr = "HTTP/1.1 $status\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
    output.write(hdr.toByteArray(Charsets.US_ASCII))
    output.write(body)
    output.flush()
  }

  private fun resolveMime(upstreamCt: String?, url: String): String {
    val cleanUrl = url.substringBefore('?').lowercase(Locale.ROOT)
    val inferred = when {
      cleanUrl.endsWith(".mkv") -> "video/x-matroska"
      cleanUrl.endsWith(".mp4") || cleanUrl.endsWith(".m4v") || cleanUrl.endsWith(".mpeg4") -> "video/mp4"
      cleanUrl.endsWith(".webm") -> "video/webm"
      cleanUrl.endsWith(".avi") -> "video/x-msvideo"
      cleanUrl.endsWith(".mov") -> "video/quicktime"
      cleanUrl.endsWith(".ts") -> "video/mp2t"
      cleanUrl.endsWith(".flac") -> "audio/flac"
      cleanUrl.endsWith(".mp3") -> "audio/mpeg"
      cleanUrl.endsWith(".wav") -> "audio/wav"
      cleanUrl.endsWith(".ogg") || cleanUrl.endsWith(".oga") -> "audio/ogg"
      cleanUrl.endsWith(".m4a") || cleanUrl.endsWith(".aac") -> "audio/mp4"
      cleanUrl.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
      else -> null
    }
    if (inferred != null && (upstreamCt.isNullOrBlank() || upstreamCt.startsWith("application/octet-stream"))) {
      return inferred
    }
    return upstreamCt ?: inferred ?: "application/octet-stream"
  }
}
