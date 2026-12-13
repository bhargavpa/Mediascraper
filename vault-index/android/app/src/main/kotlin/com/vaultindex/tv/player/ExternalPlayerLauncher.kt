package com.vaultindex.tv.player

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Parcelable
import android.widget.Toast
import com.vaultindex.tv.data.ArchiveRepository
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.BucketTrack
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.StreamProxyServer
import java.util.Locale

object ExternalPlayerLauncher {

  fun isDiscImageUrl(url: String): Boolean = ArchiveRepository.isDiscImageName(url)

  fun isInstalled(context: Context, engine: PlayerEngine): Boolean {
    val pkg = engine.packageName ?: return true
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(pkg, 0)
      }
      true
    } catch (_: Exception) {
      false
    }
  }

  fun launch(
    context: Context,
    engine: PlayerEngine,
    url: String,
    title: String,
    isAudio: Boolean,
    passthroughMode: AudioPassthroughMode,
    subtitleUrls: List<String> = emptyList(),
    queueTracks: List<BucketTrack> = emptyList(),
    queueStartIndex: Int = 0,
    useStreamProxy: Boolean = true,
  ) {
    val resolvedEngine = if (engine == PlayerEngine.EXOPLAYER && isDiscImageUrl(url)) {
      PlayerEngine.LIBVLC
    } else {
      engine
    }
    if (resolvedEngine == PlayerEngine.LIBVLC || resolvedEngine == PlayerEngine.EXOPLAYER) {
      val intent = Intent(context, PlayerActivity::class.java).apply {
        putExtra(PlayerActivity.EXTRA_URL, url)
        putExtra(PlayerActivity.EXTRA_TITLE, title)
        putExtra(PlayerActivity.EXTRA_IS_AUDIO, isAudio)
        putExtra(PlayerActivity.EXTRA_ENGINE, resolvedEngine.name)
        putExtra(PlayerActivity.EXTRA_USE_PROXY, useStreamProxy)
        putExtra(PlayerActivity.EXTRA_PASSTHROUGH_MODE, passthroughMode.name)
        putStringArrayListExtra(PlayerActivity.EXTRA_SUBTITLES, ArrayList(subtitleUrls))
        if (queueTracks.isNotEmpty()) {
          val qKey = VaultMediaCore.registerQueue(
            urls = queueTracks.map { it.url },
            titles = queueTracks.map { it.title },
          )
          putExtra(VaultMediaCore.EXTRA_QUEUE_KEY, qKey)
          putExtra(PlayerActivity.EXTRA_QUEUE_INDEX, queueStartIndex.coerceIn(0, queueTracks.lastIndex))
        }
      }
      context.startActivity(intent)
      return
    }

    val fastUrl = StreamProxyServer.getCachedTarget(url)?.resolvedUrl ?: url
    val mime = inferMimeType(fastUrl, isAudio, resolvedEngine)
    val uri = Uri.parse(fastUrl)

    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, mime)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      putExtra("title", title)
      putExtra("android.intent.extra.TITLE", title)
      if (subtitleUrls.isNotEmpty()) {
        val subUris = subtitleUrls.map { Uri.parse(it) }.toTypedArray<Parcelable>()
        putExtra("subtitles_location", subtitleUrls.first())
        putExtra("subs", subUris)
        putExtra("subs.enable", subUris)
      }
      if (resolvedEngine == PlayerEngine.VLC) {
        putExtra("from_start", false)
      }
    }

    if (resolvedEngine == PlayerEngine.SYSTEM_CHOOSER) {
      val chooser = Intent.createChooser(viewIntent, "Play with…").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      launchSafely(context, chooser)
      return
    }

    val pkg = resolvedEngine.packageName
    if (pkg != null && isInstalled(context, resolvedEngine)) {
      viewIntent.setPackage(pkg)
      if (launchSafely(context, viewIntent)) return
    }

    // Fallback to system chooser if requested external app is not installed
    Toast.makeText(
      context,
      "${resolvedEngine.label} not found on device — opening player chooser",
      Toast.LENGTH_SHORT,
    ).show()
    viewIntent.setPackage(null)
    val chooser = Intent.createChooser(viewIntent, "Choose player for $title").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    launchSafely(context, chooser)
  }

  private fun launchSafely(context: Context, intent: Intent): Boolean {
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      Toast.makeText(context, "No compatible player app found on this TV", Toast.LENGTH_SHORT).show()
      false
    }
  }

  private fun inferMimeType(url: String, isAudio: Boolean, engine: PlayerEngine): String {
    val clean = url.substringBefore('?').lowercase(Locale.ROOT)
    return when {
      clean.endsWith(".iso") || clean.endsWith(".img") -> {
        if (engine == PlayerEngine.VLC) "application/x-iso9660-image" else "video/*"
      }
      clean.endsWith(".mp4") || clean.endsWith(".m4v") || clean.endsWith(".mpeg4") -> "video/mp4"
      clean.endsWith(".mkv") -> "video/x-matroska"
      clean.endsWith(".webm") -> "video/webm"
      clean.endsWith(".avi") -> "video/x-msvideo"
      clean.endsWith(".mov") -> "video/quicktime"
      clean.endsWith(".ogv") -> "video/ogg"
      clean.endsWith(".ts") || clean.endsWith(".m2ts") || clean.endsWith(".mts") -> "video/mp2t"
      clean.endsWith(".vob") || clean.endsWith(".mpg") || clean.endsWith(".mpeg") -> "video/mpeg"
      clean.endsWith(".m3u8") -> "application/x-mpegURL"
      clean.endsWith(".flac") -> "audio/flac"
      clean.endsWith(".mp3") -> "audio/mpeg"
      clean.endsWith(".ogg") || clean.endsWith(".oga") -> "audio/ogg"
      clean.endsWith(".wav") -> "audio/wav"
      clean.endsWith(".m4a") || clean.endsWith(".aac") -> "audio/mp4"
      isAudio -> "audio/*"
      else -> "video/*"
    }
  }
}
