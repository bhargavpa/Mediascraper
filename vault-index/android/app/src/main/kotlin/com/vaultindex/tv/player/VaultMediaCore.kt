package com.vaultindex.tv.player

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.StreamProxyServer
import java.util.Locale
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

data class VaultPlayerControls(
  val togglePlay: () -> Unit = {},
  val play: () -> Unit = {},
  val pause: () -> Unit = {},
  val seekDelta: (Long) -> Unit = {},
  val seekToMs: (Long) -> Unit = {},
  val cycleAudio: () -> Unit = {},
  val toggleSubs: () -> Unit = {},
  val navigateDisc: (Int) -> Unit = {},
  val selectTitle: (Int) -> Unit = {},
  val selectChapter: (Int) -> Unit = {},
  val positionMs: () -> Long = { 0L },
)

data class VaultPlayerSession(
  val queueUrls: List<String>,
  val queueTitles: List<String>,
  val startIndex: Int,
  val subtitleUrls: List<String>,
  val isAudio: Boolean,
  val useProxy: Boolean,
  val initialEngine: PlayerEngine,
  val initialPassthroughMode: AudioPassthroughMode,
)

@OptIn(UnstableApi::class)
object VaultMediaCore {
  const val EXTRA_URL = "url"
  const val EXTRA_TITLE = "title"
  const val EXTRA_IS_AUDIO = "is_audio"
  const val EXTRA_ENGINE = "player_engine"
  const val EXTRA_USE_PROXY = "use_stream_proxy"
  const val EXTRA_PASSTHROUGH_MODE = "passthrough_mode"
  const val EXTRA_SUBTITLES = "subtitles"
  const val EXTRA_QUEUE_URLS = "queue_urls"
  const val EXTRA_QUEUE_TITLES = "queue_titles"
  const val EXTRA_QUEUE_INDEX = "queue_index"
  const val EXTRA_QUEUE_KEY = "queue_key"

  private val queueLock = Any()
  private val inMemoryQueues = object : LinkedHashMap<String, Pair<List<String>, List<String>>>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<List<String>, List<String>>>?): Boolean = size > 8
  }
  private var queueSeq = 0L

  fun registerQueue(urls: List<String>, titles: List<String>): String = synchronized(queueLock) {
    queueSeq += 1L
    val key = "q_${System.currentTimeMillis()}_$queueSeq"
    inMemoryQueues[key] = urls.toList() to titles.toList()
    key
  }

  fun parseSession(intent: Intent): VaultPlayerSession? {
    val streamUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
    if (streamUrl.isBlank()) return null
    val streamTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Archive Stream" }
    val isAudio = intent.getBooleanExtra(EXTRA_IS_AUDIO, false)
    val subUrls = intent.getStringArrayListExtra(EXTRA_SUBTITLES) ?: arrayListOf()
    val queueKey = intent.getStringExtra(EXTRA_QUEUE_KEY)
    val inMem = if (!queueKey.isNullOrBlank()) synchronized(queueLock) { inMemoryQueues[queueKey] } else null
    val queueUrls = inMem?.first?.ifEmpty { null }
      ?: intent.getStringArrayListExtra(EXTRA_QUEUE_URLS)?.ifEmpty { null }
      ?: arrayListOf(streamUrl)
    val queueTitles = inMem?.second?.ifEmpty { null }
      ?: intent.getStringArrayListExtra(EXTRA_QUEUE_TITLES)?.ifEmpty { null }
      ?: arrayListOf(streamTitle)
    val startIndex = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0).coerceIn(0, (queueUrls.size - 1).coerceAtLeast(0))
    val useProxy = intent.getBooleanExtra(EXTRA_USE_PROXY, true)

    val initialEngine = runCatching {
      PlayerEngine.valueOf(intent.getStringExtra(EXTRA_ENGINE).orEmpty())
    }.getOrDefault(PlayerEngine.LIBVLC).let {
      if (it == PlayerEngine.EXOPLAYER) PlayerEngine.EXOPLAYER else PlayerEngine.LIBVLC
    }

    val initialMode = runCatching {
      AudioPassthroughMode.valueOf(intent.getStringExtra(EXTRA_PASSTHROUGH_MODE).orEmpty())
    }.getOrDefault(AudioPassthroughMode.AUTO_PASSTHROUGH)

    return VaultPlayerSession(
      queueUrls = queueUrls,
      queueTitles = queueTitles,
      startIndex = startIndex,
      subtitleUrls = subUrls,
      isAudio = isAudio,
      useProxy = useProxy,
      initialEngine = initialEngine,
      initialPassthroughMode = initialMode,
    )
  }

  fun buildDigitalEncodings(): IntArray = buildList {
    add(AudioFormat.ENCODING_PCM_16BIT)
    add(AudioFormat.ENCODING_AC3)
    add(AudioFormat.ENCODING_E_AC3)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      add(AudioFormat.ENCODING_DTS)
      add(AudioFormat.ENCODING_DTS_HD)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      add(AudioFormat.ENCODING_E_AC3_JOC)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      add(AudioFormat.ENCODING_DOLBY_TRUEHD)
    }
  }.toIntArray()

  private val dvFallbackMediaCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
    val primary = MediaCodecSelector.DEFAULT.getDecoderInfos(
      mimeType,
      requiresSecureDecoder,
      requiresTunnelingDecoder,
    )
    if (primary.isEmpty() && mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)) {
      // Fallback to HEVC/HDR10 hardware decoder when a TV stick lacks a native Dolby Vision decoder
      MediaCodecSelector.DEFAULT.getDecoderInfos(
        MimeTypes.VIDEO_H265,
        requiresSecureDecoder,
        requiresTunnelingDecoder,
      )
    } else {
      primary
    }
  }

  fun hasSurroundPassthroughSink(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    val digitalEncodings = setOf(
      AudioFormat.ENCODING_AC3,
      AudioFormat.ENCODING_E_AC3,
      AudioFormat.ENCODING_DTS,
      AudioFormat.ENCODING_DTS_HD,
    ) + buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add(AudioFormat.ENCODING_E_AC3_JOC)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(AudioFormat.ENCODING_DOLBY_TRUEHD)
    }
    return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
      val isHdmiOrOptical = dev.type == AudioDeviceInfo.TYPE_HDMI ||
        dev.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
        dev.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_HDMI_EARC)
      isHdmiOrOptical && dev.encodings.any { it in digitalEncodings }
    }
  }

  fun selectExoAudioTrack(player: ExoPlayer?, flatTrackIndex: Int) {
    val p = player ?: return
    var cursor = 0
    for (g in p.currentTracks.groups) {
      if (g.type == C.TRACK_TYPE_AUDIO) {
        for (i in 0 until g.length) {
          if (cursor == flatTrackIndex) {
            p.trackSelectionParameters = p.trackSelectionParameters
              .buildUpon()
              .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
              .build()
            return
          }
          cursor++
        }
      }
    }
  }

  fun cycleExoAudioTrack(context: Context, player: ExoPlayer?) {
    val p = player ?: return
    val entries = mutableListOf<Triple<androidx.media3.common.TrackGroup, Int, String>>()
    var selectedFlatIdx = -1
    var cursor = 0
    for (g in p.currentTracks.groups) {
      if (g.type == C.TRACK_TYPE_AUDIO) {
        for (i in 0 until g.length) {
          if (g.isTrackSelected(i)) selectedFlatIdx = cursor
          val fmt = g.getTrackFormat(i)
          val lang = fmt.language?.uppercase(Locale.ROOT).orEmpty()
          val mime = fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.ROOT).orEmpty()
          val ch = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
          val lbl = listOfNotNull(
            fmt.label?.takeIf { it.isNotBlank() } ?: lang.takeIf { it.isNotBlank() },
            mime.takeIf { it.isNotBlank() },
            ch.takeIf { it.isNotBlank() },
          ).joinToString(" · ").ifBlank { "Track ${cursor + 1}" }
          entries.add(Triple(g.mediaTrackGroup, i, lbl))
          cursor++
        }
      }
    }
    if (entries.size <= 1) {
      val msg = entries.firstOrNull()?.third ?: "No selectable audio tracks found"
      Toast.makeText(context, "Audio: $msg", Toast.LENGTH_SHORT).show()
      return
    }
    val nextIdx = (selectedFlatIdx + 1) % entries.size
    val (group, trackInGroup, label) = entries[nextIdx]
    p.trackSelectionParameters = p.trackSelectionParameters
      .buildUpon()
      .setOverrideForType(TrackSelectionOverride(group, trackInGroup))
      .build()
    Toast.makeText(context, "Audio: $label", Toast.LENGTH_SHORT).show()
  }

  fun buildExoPlayer(context: Context, passthroughMode: AudioPassthroughMode): ExoPlayer {
    val renderersFactory = object : DefaultRenderersFactory(context) {
      override fun buildAudioSink(
        ctx: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
      ): AudioSink {
        val builder = DefaultAudioSink.Builder(ctx)
          .setEnableFloatOutput(enableFloatOutput)
          .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)

        when (passthroughMode) {
          AudioPassthroughMode.AUTO_PASSTHROUGH -> Unit
          AudioPassthroughMode.FORCE_PASSTHROUGH -> {
            @Suppress("DEPRECATION")
            builder.setAudioCapabilities(AudioCapabilities(buildDigitalEncodings(), 8))
          }
          AudioPassthroughMode.PCM_STEREO -> {
            @Suppress("DEPRECATION")
            builder.setAudioCapabilities(AudioCapabilities(intArrayOf(AudioFormat.ENCODING_PCM_16BIT), 2))
          }
        }
        return builder.build()
      }
    }
      .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
      .setEnableDecoderFallback(true)
      .setMediaCodecSelector(dvFallbackMediaCodecSelector)

    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    val dataSourceFactory = OkHttpDataSource.Factory(StreamProxyServer.streamingHttpClient)
      .setUserAgent("VaultIndex/2.3")

    val audioAttrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    return ExoPlayer.Builder(context, renderersFactory)
      .setLoadControl(loadControl)
      .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
      .setAudioAttributes(audioAttrs, true)
      .setHandleAudioBecomingNoisy(true)
      .setSeekBackIncrementMs(15_000L)
      .setSeekForwardIncrementMs(15_000L)
      .build().apply {
        trackSelectionParameters = trackSelectionParameters
          .buildUpon()
          .setMaxAudioChannelCount(8)
          .build()
      }
  }

  fun createLibVlc(context: Context, passthroughMode: AudioPassthroughMode): LibVLC {
    val spdifEnabled = when (passthroughMode) {
      AudioPassthroughMode.PCM_STEREO -> false
      AudioPassthroughMode.FORCE_PASSTHROUGH -> true
      AudioPassthroughMode.AUTO_PASSTHROUGH -> hasSurroundPassthroughSink(context)
    }
    val args = arrayListOf(
      "--drop-late-frames",
      "--skip-frames",
      "--http-reconnect",
      "--network-caching=3500",
      "--file-caching=2500",
      "--live-caching=2500",
      "--avcodec-threads=4",
      "--avcodec-hw=any",
      "--aout=android_audiotrack",
      "--audio-time-stretch",
      if (spdifEnabled) "--spdif" else "--no-spdif",
    )
    return LibVLC(context, args).apply {
      setUserAgent("VaultIndex", "VaultIndex/2.3")
    }
  }

  fun formatVlcAudioLabel(vlcPlayer: MediaPlayer): String {
    val curId = vlcPlayer.audioTrack
    val tracks = vlcPlayer.audioTracks?.toList().orEmpty().filter { it.id >= 0 }
    val name = tracks.firstOrNull { it.id == curId }?.name
      ?: tracks.firstOrNull()?.name.orEmpty()
    val pt = if (vlcPlayer.canDoPassthrough()) "Passthrough Ready" else ""
    return listOf(name, pt).filter { it.isNotBlank() }.joinToString(" · ")
  }

  fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
  }

  @Composable
  fun LibVlcSurface(
    context: Context,
    rawUrl: String,
    subtitleUrls: List<String>,
    useProxy: Boolean,
    passthroughMode: AudioPassthroughMode,
    aspectIndex: Int,
    subtitlesEnabled: Boolean,
    savedPositionMs: Long,
    onBindPlayer: (MediaPlayer?) -> Unit,
    onStateUpdate: (playing: Boolean, bufPct: Float, posMs: Long, durMs: Long, audioLabel: String) -> Unit,
    onError: (String) -> Unit,
    onEnded: () -> Unit,
    onControlsReady: (VaultPlayerControls) -> Unit,
    onSavePosition: (String, Long) -> Unit,
  ) {
    val libVlc = remember(passthroughMode) { createLibVlc(context, passthroughMode) }
    val vlcDigitalOut = remember(passthroughMode, context) {
      when (passthroughMode) {
        AudioPassthroughMode.PCM_STEREO -> false
        AudioPassthroughMode.FORCE_PASSTHROUGH -> true
        AudioPassthroughMode.AUTO_PASSTHROUGH -> hasSurroundPassthroughSink(context)
      }
    }
    val vlcPlayer = remember(libVlc) {
      MediaPlayer(libVlc).apply {
        setAudioDigitalOutputEnabled(vlcDigitalOut)
        if (passthroughMode == AudioPassthroughMode.FORCE_PASSTHROUGH) {
          forceAudioDigitalEncodings(buildDigitalEncodings())
        }
      }
    }

    var pendingSeekMs by remember(rawUrl) { mutableLongStateOf(savedPositionMs) }
    var currentPos by remember { mutableLongStateOf(0L) }
    var currentDur by remember { mutableLongStateOf(0L) }
    var lastBufPct by remember { mutableFloatStateOf(0f) }
    val latestRawUrl by rememberUpdatedState(rawUrl)

    val scaleType = when (aspectIndex) {
      1 -> MediaPlayer.ScaleType.SURFACE_FILL
      2 -> MediaPlayer.ScaleType.SURFACE_16_9
      else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
    }

    LaunchedEffect(vlcPlayer, scaleType) {
      vlcPlayer.videoScale = scaleType
    }

    DisposableEffect(libVlc, vlcPlayer) {
      onBindPlayer(vlcPlayer)
      val listener = MediaPlayer.EventListener { ev ->
        when (ev.type) {
          MediaPlayer.Event.Opening -> {
            lastBufPct = 0f
            onStateUpdate(false, 0f, currentPos, currentDur, "")
          }
          MediaPlayer.Event.Buffering -> {
            lastBufPct = ev.buffering
            onStateUpdate(vlcPlayer.isPlaying, lastBufPct, currentPos, currentDur, "")
          }
          MediaPlayer.Event.Playing -> {
            if (pendingSeekMs > 3000L && vlcPlayer.isSeekable) {
              val jump = pendingSeekMs
              pendingSeekMs = 0L
              vlcPlayer.setTime(jump, true)
            }
            val label = formatVlcAudioLabel(vlcPlayer)
            onStateUpdate(true, 100f, vlcPlayer.time.coerceAtLeast(0L), vlcPlayer.length.coerceAtLeast(0L), label)
          }
          MediaPlayer.Event.Paused -> {
            onStateUpdate(false, 100f, vlcPlayer.time.coerceAtLeast(0L), vlcPlayer.length.coerceAtLeast(0L), "")
          }
          MediaPlayer.Event.TimeChanged -> {
            currentPos = ev.timeChanged.coerceAtLeast(0L)
            currentDur = vlcPlayer.length.coerceAtLeast(0L)
            onStateUpdate(vlcPlayer.isPlaying, lastBufPct, currentPos, currentDur, "")
          }
          MediaPlayer.Event.LengthChanged -> {
            currentDur = ev.lengthChanged.coerceAtLeast(0L)
            onStateUpdate(vlcPlayer.isPlaying, lastBufPct, currentPos, currentDur, "")
          }
          MediaPlayer.Event.ESAdded,
          MediaPlayer.Event.ESSelected -> {
            onStateUpdate(vlcPlayer.isPlaying, lastBufPct, currentPos, currentDur, formatVlcAudioLabel(vlcPlayer))
          }
          MediaPlayer.Event.EndReached -> onEnded()
          MediaPlayer.Event.EncounteredError -> {
            onError("LibVLC playback failed on this stream — try switching to ExoPlayer or external VLC/MPV.")
          }
        }
      }
      vlcPlayer.setEventListener(listener)

      onControlsReady(
        VaultPlayerControls(
          togglePlay = { if (vlcPlayer.isPlaying) vlcPlayer.pause() else vlcPlayer.play() },
          play = { vlcPlayer.play() },
          pause = { vlcPlayer.pause() },
          seekDelta = { delta ->
            val len = vlcPlayer.length
            val target = (vlcPlayer.time + delta).coerceAtLeast(0L)
            val clamped = if (len > 0L) target.coerceAtMost((len - 500L).coerceAtLeast(0L)) else target
            vlcPlayer.setTime(clamped, true)
            currentPos = clamped
          },
          seekToMs = { targetMs ->
            val len = vlcPlayer.length
            val clamped = if (len > 0L) targetMs.coerceIn(0L, (len - 500L).coerceAtLeast(0L)) else targetMs.coerceAtLeast(0L)
            vlcPlayer.setTime(clamped, true)
            currentPos = clamped
          },
          cycleAudio = {
            val tracks = vlcPlayer.audioTracks?.toList().orEmpty().filter { it.id >= 0 }
            if (tracks.isEmpty()) {
              Toast.makeText(context, "No selectable audio tracks found", Toast.LENGTH_SHORT).show()
            } else {
              val curId = vlcPlayer.audioTrack
              val idx = tracks.indexOfFirst { it.id == curId }
              val next = tracks[(idx + 1) % tracks.size]
              vlcPlayer.setAudioTrack(next.id)
              Toast.makeText(context, "Audio: ${next.name}", Toast.LENGTH_SHORT).show()
            }
          },
          toggleSubs = {
            val tracks = vlcPlayer.spuTracks?.toList().orEmpty()
            if (tracks.isEmpty()) {
              Toast.makeText(context, "No subtitle tracks", Toast.LENGTH_SHORT).show()
            } else {
              val curId = vlcPlayer.spuTrack
              val idx = tracks.indexOfFirst { it.id == curId }
              val next = tracks[(idx + 1) % tracks.size]
              vlcPlayer.setSpuTrack(next.id)
              Toast.makeText(context, "Subs: ${next.name}", Toast.LENGTH_SHORT).show()
            }
          },
          navigateDisc = { direction -> runCatching { vlcPlayer.navigate(direction) } },
          selectTitle = { titleIndex -> runCatching { vlcPlayer.title = titleIndex } },
          selectChapter = { chapterIndex -> runCatching { vlcPlayer.chapter = chapterIndex } },
          positionMs = { vlcPlayer.time.coerceAtLeast(0L) },
        ),
      )

      onDispose {
        onBindPlayer(null)
        onSavePosition(latestRawUrl, vlcPlayer.time.coerceAtLeast(0L))
        vlcPlayer.setEventListener(null)
        vlcPlayer.stop()
        vlcPlayer.detachViews()
        vlcPlayer.release()
        libVlc.release()
      }
    }

    LaunchedEffect(vlcPlayer, rawUrl, useProxy) {
      if (rawUrl.isBlank()) return@LaunchedEffect
      val playbackUrl = if (useProxy) StreamProxyServer.localStreamUrl(rawUrl) else rawUrl
      val media = Media(libVlc, Uri.parse(playbackUrl)).apply {
        setHWDecoderEnabled(true, false)
        addOption(":network-caching=3500")
        if (subtitlesEnabled) {
          subtitleUrls.forEach { sUrl ->
            addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, sUrl))
          }
        }
      }
      vlcPlayer.media = media
      media.release()
      vlcPlayer.play()
    }

    key(vlcPlayer) {
      AndroidView(
        factory = { ctx ->
          VLCVideoLayout(ctx).apply {
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
              if (r > l && b > t && (r - l != oldR - oldL || b - t != oldB - oldT)) {
                vlcPlayer.updateVideoSurfaces()
              }
            }
            vlcPlayer.attachViews(this, null, true, false)
            post {
              if (width > 0 && height > 0) {
                vlcPlayer.updateVideoSurfaces()
              }
            }
          }
        },
        update = { _ ->
          vlcPlayer.videoScale = scaleType
        },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }

  @Composable
  fun ExoPlayerSurface(
    context: Context,
    queueUrls: List<String>,
    queueTitles: List<String>,
    currentIndex: Int,
    subtitleUrls: List<String>,
    useProxy: Boolean,
    passthroughMode: AudioPassthroughMode,
    aspectIndex: Int,
    subtitlesEnabled: Boolean,
    getSavedPosition: (String) -> Long,
    onIndexChanged: (Int) -> Unit,
    onBindPlayer: (ExoPlayer?) -> Unit,
    onStateUpdate: (playing: Boolean, buffering: Boolean, posMs: Long, durMs: Long, audioLabel: String) -> Unit,
    onFallbackToLibVlc: (String) -> Unit,
    onControlsReady: (VaultPlayerControls) -> Unit,
    onSavePosition: (String, Long) -> Unit,
  ) {
    val resizeMode = when (aspectIndex) {
      1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
      2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
      else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    val player = remember(passthroughMode, useProxy) {
      buildExoPlayer(context, passthroughMode).also { p ->
        val mediaItems = queueUrls.mapIndexed { idx, rawUrl ->
          val title = queueTitles.getOrElse(idx) { "Stream ${idx + 1}" }
          val effectiveUrl = if (useProxy) StreamProxyServer.localStreamUrl(rawUrl) else rawUrl
          val subConfigs = subtitleUrls.mapIndexed { sIdx, sUrl ->
            val mime = if (sUrl.endsWith(".vtt", ignoreCase = true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sUrl))
              .setMimeType(mime)
              .setLanguage("en")
              .setLabel("Subtitle ${sIdx + 1}")
              .setSelectionFlags(if (sIdx == 0) C.SELECTION_FLAG_DEFAULT else 0)
              .build()
          }
          MediaItem.Builder()
            .setUri(effectiveUrl)
            .setMediaId(rawUrl)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .setSubtitleConfigurations(subConfigs)
            .build()
        }
        p.setMediaItems(mediaItems, currentIndex, getSavedPosition(queueUrls[currentIndex]))
        p.prepare()
        p.playWhenReady = true
      }
    }

    LaunchedEffect(player, currentIndex) {
      if (player.currentMediaItemIndex != currentIndex && currentIndex in queueUrls.indices) {
        player.seekTo(currentIndex, getSavedPosition(queueUrls[currentIndex]))
      }
    }

    DisposableEffect(player) {
      onBindPlayer(player)
      val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          onStateUpdate(
            playing,
            player.playbackState == Player.STATE_BUFFERING,
            player.currentPosition.coerceAtLeast(0L),
            player.duration.coerceAtLeast(0L),
            "",
          )
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          onStateUpdate(
            player.isPlaying,
            playbackState == Player.STATE_BUFFERING,
            player.currentPosition.coerceAtLeast(0L),
            player.duration.coerceAtLeast(0L),
            "",
          )
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
          onIndexChanged(player.currentMediaItemIndex.coerceIn(0, queueUrls.lastIndex))
        }

        override fun onTracksChanged(tracks: Tracks) {
          val audioFormats = tracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .mapNotNull { g ->
              if (g.length > 0) {
                val fmt = g.getTrackFormat(0)
                val ch = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.ROOT) ?: ""
                "$codec $ch".trim()
              } else null
            }
          onStateUpdate(
            player.isPlaying,
            player.playbackState == Player.STATE_BUFFERING,
            player.currentPosition.coerceAtLeast(0L),
            player.duration.coerceAtLeast(0L),
            audioFormats.joinToString(" · "),
          )
        }

        override fun onPlayerError(error: PlaybackException) {
          onFallbackToLibVlc(error.errorCodeName)
        }
      }
      player.addListener(listener)

      onControlsReady(
        VaultPlayerControls(
          togglePlay = { if (player.isPlaying) player.pause() else player.play() },
          play = { player.play() },
          pause = { player.pause() },
          seekDelta = { delta ->
            val target = (player.currentPosition + delta).coerceAtLeast(0L)
            val dur = player.duration
            player.seekTo(if (dur > 0L) target.coerceAtMost(dur) else target)
          },
          seekToMs = { targetMs ->
            val dur = player.duration
            val clamped = if (dur > 0L) targetMs.coerceIn(0L, dur) else targetMs.coerceAtLeast(0L)
            player.seekTo(clamped)
          },
          cycleAudio = {
            cycleExoAudioTrack(context, player)
          },
          toggleSubs = {
            player.trackSelectionParameters = player.trackSelectionParameters
              .buildUpon()
              .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
              .build()
          },
          positionMs = { player.currentPosition.coerceAtLeast(0L) },
        ),
      )

      onDispose {
        onBindPlayer(null)
        val url = queueUrls.getOrNull(player.currentMediaItemIndex)
        if (url != null) onSavePosition(url, player.currentPosition)
        player.removeListener(listener)
        player.release()
      }
    }

    LaunchedEffect(player) {
      while (true) {
        onStateUpdate(
          player.isPlaying,
          player.playbackState == Player.STATE_BUFFERING,
          player.currentPosition.coerceAtLeast(0L),
          player.duration.coerceAtLeast(0L),
          "",
        )
        delay(500)
      }
    }

    AndroidView(
      factory = { ctx ->
        PlayerView(ctx).apply {
          useController = false
          keepScreenOn = true
          isFocusable = false
          isFocusableInTouchMode = false
          descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
          this.player = player
          this.resizeMode = resizeMode
        }
      },
      update = { view ->
        if (view.player !== player) view.player = player
        view.resizeMode = resizeMode
      },
      modifier = Modifier.fillMaxSize(),
    )
  }
}
