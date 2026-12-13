package com.vaultindex.tv.data

import java.net.InetAddress
import java.net.ServerSocket
import okhttp3.Request
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class ArchiveRepositoryTest {

  @Test
  fun pickBestPlayableFilePrefersHigherResolutionOriginalOverSmaller() {
    val smaller = ArchiveFile(
      name = "Nosferatu-smaller2.mp4",
      format = "MPEG4",
      source = "original",
      sizeBytes = 501_000_000L,
      width = 320,
      height = 240,
      category = FileCategory.VIDEO,
      downloadUrl = "https://archive.org/download/Nosferatu1922/Nosferatu-smaller2.mp4",
    )
    val full = ArchiveFile(
      name = "Nosferatu.mpeg4",
      format = "MPEG4",
      source = "original",
      sizeBytes = 1_800_000_000L,
      width = 640,
      height = 480,
      category = FileCategory.VIDEO,
      downloadUrl = "https://archive.org/download/Nosferatu1922/Nosferatu.mpeg4",
    )
    val best = ArchiveRepository.pickBestPlayableFile(listOf(smaller, full))
    assertEquals("Nosferatu.mpeg4", best?.name)
  }

  @Test
  fun m3u8RoundTripPreservesTitleDurationAndUrl() {
    val bucket = StreamBucket(
      id = "b1",
      name = "Silent Classics",
      slug = "silent-classics",
      tracks = listOf(
        BucketTrack(
          id = "t1",
          title = "Nosferatu (1922)",
          url = "https://archive.org/download/Nosferatu1922/Nosferatu.mpeg4",
          durationSec = 5514,
          format = "MPEG4",
          category = FileCategory.VIDEO,
        ),
      ),
    )
    val text = ArchiveRepository.buildM3u8Text(bucket, iptvExtended = false)
    assertTrue(text.startsWith("#EXTM3U"))
    assertTrue(text.contains("#EXTINF:5514,Nosferatu (1922)"))

    val parsed = ArchiveRepository.parseM3u(text)
    assertEquals(1, parsed.size)
    assertEquals("Nosferatu (1922)", parsed[0].title)
    assertEquals(5514, parsed[0].durationSec)
    assertEquals("https://archive.org/download/Nosferatu1922/Nosferatu.mpeg4", parsed[0].url)
  }

  @Test
  fun streamProxyServesLocalM3u8AndRangeChunksWithReadAheadCache() {
    val payload = ByteArray(1_400_000) { i -> ((i * 31) and 0xFF).toByte() }
    val upstream = ServerSocket(0, 16, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
    val serverThread = thread(isDaemon = true) {
      while (!upstream.isClosed) {
        try {
          upstream.accept().use { sock ->
            val reader = sock.getInputStream().bufferedReader()
            val reqLine = reader.readLine() ?: return@use
            var rangeLine: String? = null
            while (true) {
              val h = reader.readLine() ?: break
              if (h.isEmpty()) break
              if (h.startsWith("Range:", ignoreCase = true)) rangeLine = h.substringAfter(':').trim()
            }
            val method = reqLine.substringBefore(' ')
            val out = sock.getOutputStream()
            if (rangeLine != null && rangeLine.startsWith("bytes=")) {
              val spec = rangeLine.removePrefix("bytes=")
              val s = spec.substringBefore('-').toInt()
              val eStr = spec.substringAfter('-')
              val e = if (eStr.isEmpty()) payload.size - 1 else eStr.toInt().coerceAtMost(payload.size - 1)
              val len = e - s + 1
              out.write(
                ("HTTP/1.1 206 Partial Content\r\nContent-Type: video/x-matroska\r\nAccept-Ranges: bytes\r\n" +
                  "Content-Range: bytes $s-$e/${payload.size}\r\nContent-Length: $len\r\nConnection: close\r\n\r\n").toByteArray(),
              )
              if (method != "HEAD") out.write(payload, s, len)
            } else {
              out.write(
                ("HTTP/1.1 200 OK\r\nContent-Type: video/x-matroska\r\nAccept-Ranges: bytes\r\n" +
                  "Content-Length: ${payload.size}\r\nConnection: close\r\n\r\n").toByteArray(),
              )
              if (method != "HEAD") out.write(payload)
            }
            out.flush()
          }
        } catch (_: Exception) {
          break
        }
      }
    }

    try {
      val remoteUrl = "http://127.0.0.1:${upstream.localPort}/hon3y/song.mkv"
      val proxied = StreamProxyServer.localStreamUrl(remoteUrl)
      assertTrue(proxied.contains("/stream/song.mkv?u="))

      val req1 = Request.Builder().url(proxied).header("Range", "bytes=500000-749999").build()
      StreamProxyServer.streamingHttpClient.newCall(req1).execute().use { resp ->
        assertEquals(206, resp.code)
        val got = resp.body!!.bytes()
        assertArrayEquals(payload.copyOfRange(500_000, 750_000), got)
      }

      // Second read inside pre-cached chunk should hit RAM LRU
      val hitsBefore = StreamProxyServer.cacheHits.get()
      val req2 = Request.Builder().url(proxied).header("Range", "bytes=600000-610000").build()
      StreamProxyServer.streamingHttpClient.newCall(req2).execute().use { resp ->
        assertEquals(206, resp.code)
        assertArrayEquals(payload.copyOfRange(600_000, 610_001), resp.body!!.bytes())
      }
      assertTrue(StreamProxyServer.cacheHits.get() > hitsBefore)

      val m3u8Url = StreamProxyServer.publishLocalPlaylist("test-dolby", "#EXTM3U\n$remoteUrl\n")
      val reqM3u = Request.Builder().url(m3u8Url).build()
      StreamProxyServer.streamingHttpClient.newCall(reqM3u).execute().use { resp ->
        assertEquals(200, resp.code)
        assertTrue(resp.body!!.string().contains("#EXTM3U"))
      }
    } finally {
      upstream.close()
      serverThread.interrupt()
    }
  }

  @Test
  fun classifiesIsoDiscAndPrefersDirectContainerFirst() {
    assertEquals(FileCategory.VIDEO, ArchiveRepository.classifyFileCategory("ConcertDVD.iso", "ISO Image"))
    assertEquals(FileCategory.VIDEO, ArchiveRepository.classifyFileCategory("VTS_01_1.VOB", "DVD Video"))
    assertEquals(FileCategory.VIDEO, ArchiveRepository.classifyFileCategory("00000.m2ts", "Unknown"))
    assertTrue(ArchiveRepository.isDiscImageName("Movie.BluRay.ISO"))

    val isoFile = ArchiveFile(
      name = "Movie_BDMV.iso",
      format = "ISO Image",
      source = "original",
      sizeBytes = 25_000_000_000L,
      category = FileCategory.VIDEO,
      downloadUrl = "https://archive.org/download/sample/Movie_BDMV.iso",
    )
    val mkvFile = ArchiveFile(
      name = "Movie.mkv",
      format = "Matroska",
      source = "original",
      sizeBytes = 6_000_000_000L,
      width = 1920,
      height = 1080,
      category = FileCategory.VIDEO,
      downloadUrl = "https://archive.org/download/sample/Movie.mkv",
    )
    assertEquals("Movie.mkv", ArchiveRepository.pickBestPlayableFile(listOf(isoFile, mkvFile))?.name)
    assertEquals("Movie_BDMV.iso", ArchiveRepository.pickBestPlayableFile(listOf(isoFile))?.name)
  }
}
