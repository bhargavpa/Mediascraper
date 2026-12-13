package com.vaultindex.tv.player

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.data.VaultStorage
import com.vaultindex.tv.ui.theme.VaultAmber
import com.vaultindex.tv.ui.theme.VaultBgCanvas
import com.vaultindex.tv.ui.theme.VaultBgElevated
import com.vaultindex.tv.ui.theme.VaultBgSurface
import com.vaultindex.tv.ui.theme.VaultBorder
import com.vaultindex.tv.ui.theme.VaultIvory
import com.vaultindex.tv.ui.theme.VaultMuted
import com.vaultindex.tv.ui.theme.VaultPatina
import com.vaultindex.tv.ui.theme.VaultSky
import com.vaultindex.tv.ui.theme.VaultTVTheme
import com.vaultindex.tv.ui.theme.VaultVermilion
import com.vaultindex.tv.ui.theme.VaultVermilionBright
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.MediaPlayer

// ---- Data classes for nerd stats & audio track info ----

data class NerdStats(
  val videoCodec: String = "",
  val videoResolution: String = "",
  val videoFps: String = "",
  val videoBitrate: String = "",
  val audioCodec: String = "",
  val audioChannels: String = "",
  val audioBitrate: String = "",
  val audioPassthrough: Boolean = false,
  val bufferPct: String = "",
  val networkBitrate: String = "",
  val droppedFrames: String = "",
)

data class AudioTrackInfo(
  val id: Int,
  val name: String,
  val codec: String = "",
  val channels: String = "",
  val selected: Boolean = false,
)

data class DiscTitleInfo(
  val id: Int,
  val name: String,
  val durationMs: Long = 0L,
  val isMenu: Boolean = false,
  val selected: Boolean = false,
)

data class DiscChapterInfo(
  val id: Int,
  val name: String,
  val durationMs: Long = 0L,
  val selected: Boolean = false,
)

// ---- Codec label helpers ----

private fun friendlyAudioCodec(raw: String): String {
  val lc = raw.lowercase(Locale.ROOT)
  return when {
    "eac3-joc" in lc || "e-ac-3 joc" in lc || "joc" in lc -> "Dolby Atmos (EAC3-JOC)"
    "eac3" in lc || "e-ac-3" in lc || "e_ac3" in lc -> "Dolby Digital+ (EAC3)"
    "ac3" in lc || "a_ac3" in lc || "ac-3" in lc -> "Dolby Digital (AC3)"
    "truehd" in lc || "mlp" in lc -> "Dolby TrueHD"
    "dts:x" in lc || "dtsx" in lc -> "DTS:X"
    "dts-hd" in lc || "dtshd" in lc || "dtse" in lc -> "DTS-HD MA"
    "dts" in lc -> "DTS"
    "flac" in lc -> "FLAC"
    "opus" in lc -> "Opus"
    "vorbis" in lc -> "Vorbis"
    "aac" in lc || "mp4a" in lc -> "AAC"
    "mp3" in lc || "mpeg" in lc -> "MP3"
    "pcm" in lc || "wav" in lc -> "PCM"
    lc.isBlank() -> ""
    else -> raw.uppercase(Locale.ROOT)
  }
}

private fun friendlyVideoCodec(raw: String): String {
  val lc = raw.lowercase(Locale.ROOT)
  return when {
    "dolby-vision" in lc || "dvhe" in lc || "dvh1" in lc -> "Dolby Vision / HEVC"
    "hevc" in lc || "h265" in lc || "h.265" in lc || "hvc1" in lc || "hev1" in lc -> "HEVC (H.265)"
    "h264" in lc || "h.264" in lc || "avc" in lc -> "H.264 (AVC)"
    "vp9" in lc -> "VP9"
    "vp8" in lc -> "VP8"
    "av1" in lc || "av01" in lc -> "AV1"
    "mpeg4" in lc || "mp4v" in lc -> "MPEG-4"
    "mpeg2" in lc || "mpgv" in lc -> "MPEG-2"
    lc.isBlank() -> ""
    else -> raw.uppercase(Locale.ROOT)
  }
}

private fun channelLabel(ch: Int): String = when (ch) {
  1 -> "Mono"
  2 -> "Stereo"
  6 -> "5.1"
  8 -> "7.1"
  12 -> "7.1.4 (Atmos)"
  else -> if (ch > 0) "${ch}ch" else ""
}

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

  companion object {
    const val EXTRA_URL = VaultMediaCore.EXTRA_URL
    const val EXTRA_TITLE = VaultMediaCore.EXTRA_TITLE
    const val EXTRA_IS_AUDIO = VaultMediaCore.EXTRA_IS_AUDIO
    const val EXTRA_ENGINE = VaultMediaCore.EXTRA_ENGINE
    const val EXTRA_USE_PROXY = VaultMediaCore.EXTRA_USE_PROXY
    const val EXTRA_PASSTHROUGH_MODE = VaultMediaCore.EXTRA_PASSTHROUGH_MODE
    const val EXTRA_SUBTITLES = VaultMediaCore.EXTRA_SUBTITLES
    const val EXTRA_QUEUE_URLS = VaultMediaCore.EXTRA_QUEUE_URLS
    const val EXTRA_QUEUE_TITLES = VaultMediaCore.EXTRA_QUEUE_TITLES
    const val EXTRA_QUEUE_INDEX = VaultMediaCore.EXTRA_QUEUE_INDEX
  }

  private lateinit var storage: VaultStorage
  private var activeExoPlayer: ExoPlayer? = null
  private var activeVlcPlayer: MediaPlayer? = null
  private var keyDispatchHandler: ((KeyEvent) -> Boolean)? = null

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (keyDispatchHandler?.invoke(event) == true) {
      return true
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    storage = VaultStorage(applicationContext)

    val session = VaultMediaCore.parseSession(intent)
    if (session == null) {
      finish()
      return
    }

    if (session.useProxy) {
      StreamProxyServer.ensureStarted()
      session.queueUrls.getOrNull(session.startIndex)?.let { StreamProxyServer.prewarmInBackground(it) }
    }

    setContent {
      VaultTVTheme {
        TvPlayerScreen(
          queueUrls = session.queueUrls,
          queueTitles = session.queueTitles,
          startIndex = session.startIndex,
          subtitleUrls = session.subtitleUrls,
          isAudio = session.isAudio,
          useProxy = session.useProxy,
          initialEngine = session.initialEngine,
          initialPassthroughMode = session.initialPassthroughMode,
          onSavePosition = { url, posMs ->
            if (posMs > 3000L && url.isNotBlank()) {
              CoroutineScope(Dispatchers.IO).launch {
                val cur = storage.load()
                val updated = cur.resumePositionsMs.toMutableMap().apply { put(url, posMs) }
                storage.save(cur.copy(resumePositionsMs = updated))
              }
            }
          },
          getSavedPosition = { url -> storage.load().resumePositionsMs[url] ?: 0L },
          onLaunchExternal = { engine, currentUrl, currentTitle ->
            activeExoPlayer?.pause()
            activeVlcPlayer?.pause()
            ExternalPlayerLauncher.launch(
              context = this,
              engine = engine,
              url = currentUrl,
              title = currentTitle,
              isAudio = session.isAudio,
              passthroughMode = session.initialPassthroughMode,
              subtitleUrls = session.subtitleUrls,
              useStreamProxy = session.useProxy,
            )
          },
          onExit = { finish() },
        )
      }
    }
  }

  @kotlin.OptIn(ExperimentalLayoutApi::class)
  @Composable
  private fun TvPlayerScreen(
    queueUrls: List<String>,
    queueTitles: List<String>,
    startIndex: Int,
    subtitleUrls: List<String>,
    isAudio: Boolean,
    useProxy: Boolean,
    initialEngine: PlayerEngine,
    initialPassthroughMode: AudioPassthroughMode,
    onSavePosition: (String, Long) -> Unit,
    getSavedPosition: (String) -> Long,
    onLaunchExternal: (PlayerEngine, String, String) -> Unit,
    onExit: () -> Unit,
  ) {
    var activeEngine by remember { mutableStateOf(initialEngine) }
    var passthroughMode by remember { mutableStateOf(initialPassthroughMode) }
    var aspectIndex by remember { mutableIntStateOf(0) }
    var hudVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var bufferingPct by remember { mutableFloatStateOf(0f) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    var subtitlesEnabled by remember { mutableStateOf(subtitleUrls.isNotEmpty()) }
    var statusNote by remember { mutableStateOf("") }
    var audioInfo by remember { mutableStateOf("") }
    var vlcFallbackUsed by remember { mutableStateOf(false) }

    var controls by remember { mutableStateOf(VaultPlayerControls()) }
    val rootFocus = remember { FocusRequester() }
    val playButtonFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    var hudActivityTick by remember { mutableIntStateOf(0) }
    var swallowNextUpKeyCode by remember { mutableStateOf<Int?>(null) }
    val currentTitle = queueTitles.getOrElse(currentIndex) { "Archive Stream" }
    val currentRawUrl = queueUrls.getOrElse(currentIndex) { "" }

    // ---- New state: dialogs, nerd stats, audio tracks, disc menus, seek bar ----
    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showPlayerDialog by remember { mutableStateOf(false) }
    var showDiscMenuDialog by remember { mutableStateOf(false) }
    val anyDialogOpen = showAudioTrackDialog || showSettingsDialog || showPlayerDialog || showDiscMenuDialog
    var showNerdStats by remember { mutableStateOf(false) }
    var nerdStats by remember { mutableStateOf(NerdStats()) }
    var audioTracks by remember { mutableStateOf<List<AudioTrackInfo>>(emptyList()) }
    var discTitles by remember { mutableStateOf<List<DiscTitleInfo>>(emptyList()) }
    var discChapters by remember { mutableStateOf<List<DiscChapterInfo>>(emptyList()) }
    var discMenuMode by remember { mutableStateOf(false) }
    val isDiscMedia = remember(currentRawUrl, discTitles, discChapters) {
      ExternalPlayerLauncher.isDiscImageUrl(currentRawUrl) || discTitles.size > 1 || discChapters.size > 1
    }
    var seekBarFocused by remember { mutableStateOf(false) }
    var seekStepMs by remember { mutableLongStateOf(10_000L) }
    var seekOverlayText by remember { mutableStateOf("") }
    var seekOverlayTick by remember { mutableIntStateOf(0) }

    // ---- Collect ExoPlayer nerd stats + audio tracks periodically ----
    LaunchedEffect(activeEngine, activeExoPlayer) {
      if (activeEngine == PlayerEngine.EXOPLAYER) {
        while (true) {
          val p = activeExoPlayer
          if (p != null) {
            val vFmt = p.videoFormat
            val aFmt = p.audioFormat
            nerdStats = NerdStats(
              videoCodec = friendlyVideoCodec(vFmt?.sampleMimeType?.substringAfter('/') ?: ""),
              videoResolution = if ((vFmt?.width ?: 0) > 0) "${vFmt?.width}×${vFmt?.height}" else "",
              videoFps = if ((vFmt?.frameRate ?: 0f) > 0f) String.format(Locale.US, "%.2f fps", vFmt?.frameRate) else "",
              videoBitrate = if ((vFmt?.bitrate ?: 0) > 0) "${(vFmt?.bitrate ?: 0) / 1000} kbps" else "",
              audioCodec = friendlyAudioCodec(aFmt?.sampleMimeType?.substringAfter('/') ?: ""),
              audioChannels = channelLabel(aFmt?.channelCount ?: 0),
              audioBitrate = if ((aFmt?.bitrate ?: 0) > 0) "${(aFmt?.bitrate ?: 0) / 1000} kbps" else "",
              audioPassthrough = passthroughMode != AudioPassthroughMode.PCM_STEREO,
            )
            // Collect audio tracks list from ExoPlayer
            val tracks = mutableListOf<AudioTrackInfo>()
            var trackIdx = 0
            for (g in p.currentTracks.groups) {
              if (g.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until g.length) {
                  val fmt = g.getTrackFormat(i)
                  val codec = friendlyAudioCodec(fmt.sampleMimeType?.substringAfter('/') ?: "")
                  val ch = channelLabel(fmt.channelCount)
                  val lang = fmt.language ?: ""
                  val label = fmt.label ?: ""
                  val name = buildList {
                    if (label.isNotBlank()) add(label)
                    else if (lang.isNotBlank()) add(lang.uppercase(Locale.ROOT))
                    if (codec.isNotBlank()) add(codec)
                    if (ch.isNotBlank()) add(ch)
                    if (fmt.bitrate > 0) add("${fmt.bitrate / 1000} kbps")
                  }.joinToString(" · ").ifBlank { "Track ${trackIdx + 1}" }
                  tracks.add(AudioTrackInfo(id = trackIdx, name = name, codec = codec, channels = ch, selected = g.isTrackSelected(i)))
                  trackIdx++
                }
              }
            }
            audioTracks = tracks
          }
          delay(1000)
        }
      }
    }

    // ---- Collect LibVLC nerd stats + audio tracks periodically ----
    LaunchedEffect(activeEngine, activeVlcPlayer) {
      if (activeEngine == PlayerEngine.LIBVLC) {
        while (true) {
          val vp = activeVlcPlayer
          if (vp != null) {
            val curAudioId = vp.audioTrack
            val curAudioName = vp.audioTracks?.firstOrNull { it.id == curAudioId }?.name ?: ""
            // Parse codec info from LibVLC track name (e.g. "English [EAC3-JOC 6ch]")
            val parsedCodec = friendlyAudioCodec(curAudioName)

            // Video resolution: try getVideoSize or fallback
            val vRes = try {
              val vScale = vp.videoScale
              "" // LibVLC TrackDescription doesn't expose resolution; ExoPlayer provides this
            } catch (_: Exception) { "" }

            nerdStats = NerdStats(
              videoResolution = vRes,
              audioCodec = parsedCodec,
              audioChannels = "",
              audioPassthrough = vp.canDoPassthrough(),
            )
            audioTracks = (vp.audioTracks?.toList().orEmpty()).filter { it.id >= 0 }.map { t ->
              val trackCodec = friendlyAudioCodec(t.name ?: "")
              AudioTrackInfo(
                id = t.id,
                name = t.name ?: "Track ${t.id}",
                codec = trackCodec,
                channels = "", // not available from TrackDescription
                selected = t.id == curAudioId,
              )
            }
            val rawTitles = vp.titles?.toList().orEmpty()
            val curTitleId = runCatching { vp.title }.getOrDefault(-1)
            discTitles = rawTitles.mapIndexed { idx, t ->
              DiscTitleInfo(
                id = idx,
                name = t.name?.takeIf { it.isNotBlank() } ?: "Title ${idx + 1}",
                durationMs = t.duration.coerceAtLeast(0L),
                isMenu = runCatching { t.isMenu() }.getOrDefault(false),
                selected = idx == curTitleId,
              )
            }
            val rawChapters = if (curTitleId >= 0) runCatching { vp.getChapters(curTitleId)?.toList().orEmpty() }.getOrDefault(emptyList()) else emptyList()
            val curChapterId = runCatching { vp.chapter }.getOrDefault(-1)
            discChapters = rawChapters.mapIndexed { idx, c ->
              DiscChapterInfo(
                id = idx,
                name = c.name?.takeIf { it.isNotBlank() } ?: "Chapter ${idx + 1}",
                durationMs = c.duration.coerceAtLeast(0L),
                selected = idx == curChapterId,
              )
            }
          }
          delay(1000)
        }
      }
    }

    // ---- Hide seek overlay after brief delay ----
    LaunchedEffect(seekOverlayTick) {
      if (seekOverlayText.isNotBlank()) {
        delay(1200)
        seekOverlayText = ""
      }
    }

    LaunchedEffect(currentIndex, useProxy) {
      if (useProxy) {
        queueUrls.getOrNull(currentIndex + 1)?.let { StreamProxyServer.prewarmInBackground(it) }
      }
      statusNote = ""
    }

    LaunchedEffect(hudVisible, isPlaying, isBuffering, hudActivityTick) {
      if (hudVisible && isPlaying && !isBuffering) {
        delay(5000)
        hudVisible = false
      }
    }

    LaunchedEffect(hudVisible) {
      if (hudVisible) {
        delay(40)
        runCatching { playButtonFocus.requestFocus() }
      } else {
        seekBarFocused = false
        runCatching { rootFocus.requestFocus() }
      }
    }

    DisposableEffect(Unit) {
      keyDispatchHandler = { event ->
        // When any dialog is open, don't intercept keys — let Compose handle D-pad focus
        if (showAudioTrackDialog || showSettingsDialog || showPlayerDialog || showDiscMenuDialog) {
          false
        } else {
        val code = event.keyCode
        when (event.action) {
          KeyEvent.ACTION_UP -> {
            if (swallowNextUpKeyCode == code) {
              swallowNextUpKeyCode = null
              true
            } else {
              false
            }
          }
          KeyEvent.ACTION_DOWN -> {
            if (discMenuMode && !hudVisible && activeEngine == PlayerEngine.LIBVLC) {
              val navAction = when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> MediaPlayer.Navigate.Up
                KeyEvent.KEYCODE_DPAD_DOWN -> MediaPlayer.Navigate.Down
                KeyEvent.KEYCODE_DPAD_LEFT -> MediaPlayer.Navigate.Left
                KeyEvent.KEYCODE_DPAD_RIGHT -> MediaPlayer.Navigate.Right
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER -> MediaPlayer.Navigate.Activate
                else -> -1
              }
              if (navAction >= 0) {
                controls.navigateDisc(navAction)
                swallowNextUpKeyCode = code
                true
              } else if (code == KeyEvent.KEYCODE_MENU) {
                discMenuMode = false
                hudVisible = true
                hudActivityTick += 1
                swallowNextUpKeyCode = code
                true
              } else {
                false
              }
            } else {
            when (code) {
              KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (event.repeatCount == 0) {
                  controls.togglePlay()
                  hudVisible = true
                  hudActivityTick += 1
                  swallowNextUpKeyCode = code
                }
                true
              }
              KeyEvent.KEYCODE_MEDIA_PLAY -> {
                controls.play()
                hudVisible = true
                hudActivityTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                controls.pause()
                hudVisible = true
                hudActivityTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                controls.seekDelta(seekStepMs)
                hudVisible = true
                hudActivityTick += 1
                seekOverlayText = "+${seekStepMs / 1000}s"
                seekOverlayTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_MEDIA_REWIND -> {
                controls.seekDelta(-seekStepMs)
                hudVisible = true
                hudActivityTick += 1
                seekOverlayText = "-${seekStepMs / 1000}s"
                seekOverlayTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (seekBarFocused && hudVisible) {
                  // VLC-style fine/fast scrub when progress bar focused
                  val step = if (event.repeatCount > 5) seekStepMs * 3 else if (event.repeatCount > 2) seekStepMs * 2 else seekStepMs
                  controls.seekDelta(-step)
                  hudActivityTick += 1
                  seekOverlayText = "-${step / 1000}s"
                  seekOverlayTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else if (!hudVisible && !isAudio) {
                  // D-pad left = seek back when HUD hidden
                  controls.seekDelta(-seekStepMs)
                  seekOverlayText = "-${seekStepMs / 1000}s"
                  seekOverlayTick += 1
                  hudActivityTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else {
                  hudActivityTick += 1
                  false
                }
              }
              KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (seekBarFocused && hudVisible) {
                  val step = if (event.repeatCount > 5) seekStepMs * 3 else if (event.repeatCount > 2) seekStepMs * 2 else seekStepMs
                  controls.seekDelta(step)
                  hudActivityTick += 1
                  seekOverlayText = "+${step / 1000}s"
                  seekOverlayTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else if (!hudVisible && !isAudio) {
                  controls.seekDelta(seekStepMs)
                  seekOverlayText = "+${seekStepMs / 1000}s"
                  seekOverlayTick += 1
                  hudActivityTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else {
                  hudActivityTick += 1
                  false
                }
              }
              KeyEvent.KEYCODE_DPAD_UP,
              KeyEvent.KEYCODE_DPAD_DOWN,
              KeyEvent.KEYCODE_DPAD_CENTER,
              KeyEvent.KEYCODE_ENTER,
              KeyEvent.KEYCODE_MENU -> {
                if (!hudVisible && !isAudio) {
                  hudVisible = true
                  hudActivityTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else if (code == KeyEvent.KEYCODE_MENU && !isAudio) {
                  if (event.repeatCount == 0) {
                    hudVisible = false
                    swallowNextUpKeyCode = code
                  }
                  true
                } else {
                  hudActivityTick += 1
                  false
                }
              }
              else -> false
            }
            } // end else (not disc menu mode)
          }
          else -> false
        }
        } // end else (no dialog open)
      }
      onDispose { keyDispatchHandler = null }
    }

    BackHandler {
      when {
        showAudioTrackDialog || showSettingsDialog || showPlayerDialog || showDiscMenuDialog -> {
          showAudioTrackDialog = false
          showSettingsDialog = false
          showPlayerDialog = false
          showDiscMenuDialog = false
        }
        discMenuMode -> {
          discMenuMode = false
          hudVisible = true
        }
        hudVisible && !isAudio -> hudVisible = false
        else -> onExit()
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(VaultBgCanvas)
        .focusRequester(rootFocus)
        .focusProperties { canFocus = !anyDialogOpen }
        .focusable(),
    ) {
      if (activeEngine == PlayerEngine.LIBVLC) {
        VaultMediaCore.LibVlcSurface(
          context = this@PlayerActivity,
          rawUrl = currentRawUrl,
          subtitleUrls = subtitleUrls,
          useProxy = useProxy,
          passthroughMode = passthroughMode,
          aspectIndex = aspectIndex,
          subtitlesEnabled = subtitlesEnabled,
          savedPositionMs = remember(currentRawUrl) { getSavedPosition(currentRawUrl) },
          onBindPlayer = { activeVlcPlayer = it },
          onStateUpdate = { playing, bufPct, pos, dur, audioLabel ->
            isPlaying = playing
            bufferingPct = bufPct
            isBuffering = !playing && bufPct < 99f
            positionMs = pos
            durationMs = dur
            if (audioLabel.isNotBlank()) audioInfo = audioLabel
          },
          onError = { msg ->
            statusNote = if (ExternalPlayerLauncher.isDiscImageUrl(currentRawUrl)) {
              "$msg · Use Player → VLC or Kodi for full ISO/DVD menu support"
            } else {
              msg
            }
            hudVisible = true
          },
          onEnded = {
            if (currentIndex < queueUrls.lastIndex) {
              currentIndex += 1
            } else {
              isPlaying = false
              hudVisible = true
            }
          },
          onControlsReady = { controls = it },
          onSavePosition = onSavePosition,
        )
      } else {
        VaultMediaCore.ExoPlayerSurface(
          context = this@PlayerActivity,
          queueUrls = queueUrls,
          queueTitles = queueTitles,
          currentIndex = currentIndex,
          subtitleUrls = subtitleUrls,
          useProxy = useProxy,
          passthroughMode = passthroughMode,
          aspectIndex = aspectIndex,
          subtitlesEnabled = subtitlesEnabled,
          getSavedPosition = getSavedPosition,
          onIndexChanged = { currentIndex = it },
          onBindPlayer = { activeExoPlayer = it },
          onStateUpdate = { playing, buffering, pos, dur, audioLabel ->
            isPlaying = playing
            isBuffering = buffering
            bufferingPct = if (buffering) 50f else 100f
            positionMs = pos
            durationMs = dur
            if (audioLabel.isNotBlank()) audioInfo = audioLabel
          },
          onFallbackToLibVlc = { errMsg ->
            if (!vlcFallbackUsed) {
              vlcFallbackUsed = true
              onSavePosition(currentRawUrl, controls.positionMs())
              statusNote = "Switched to LibVLC for ${errMsg.lowercase(Locale.ROOT)} compatibility"
              activeEngine = PlayerEngine.LIBVLC
            } else {
              statusNote = "ExoPlayer error: $errMsg — try VLC/MPV below"
              hudVisible = true
            }
          },
          onControlsReady = { controls = it },
          onSavePosition = onSavePosition,
        )
      }

      // ---- Nerd stats overlay (top-right, non-obstructive) ----
      if (showNerdStats) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, VaultBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (nerdStats.videoCodec.isNotBlank() || nerdStats.videoResolution.isNotBlank()) {
              val videoParts = buildList {
                if (nerdStats.videoCodec.isNotBlank()) add(nerdStats.videoCodec)
                if (nerdStats.videoResolution.isNotBlank()) add(nerdStats.videoResolution)
                if (nerdStats.videoFps.isNotBlank()) add(nerdStats.videoFps)
                if (nerdStats.videoBitrate.isNotBlank()) add(nerdStats.videoBitrate)
              }
              Text(
                text = "Video: ${videoParts.joinToString(" · ")}",
                color = VaultPatina,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
              )
            }
            if (nerdStats.audioCodec.isNotBlank()) {
              val audioParts = buildList {
                add(nerdStats.audioCodec)
                if (nerdStats.audioChannels.isNotBlank()) add(nerdStats.audioChannels)
                if (nerdStats.audioBitrate.isNotBlank()) add(nerdStats.audioBitrate)
                add(if (nerdStats.audioPassthrough) "Passthrough" else "Decoded")
              }
              Text(
                text = "Audio: ${audioParts.joinToString(" · ")}",
                color = VaultAmber,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
              )
            }
            val engineTag = if (activeEngine == PlayerEngine.LIBVLC) "LibVLC" else "ExoPlayer"
            Text(
              text = "Engine: $engineTag · ${passthroughMode.label.substringBefore(' ')}",
              color = VaultSky,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
            if (useProxy) {
              val hits = StreamProxyServer.totalCacheHits()
              Text(text = "Proxy: $hits cache hits", color = VaultMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
          }
        }
      }

      // ---- Seek overlay (center, brief — shown when HUD hidden and user D-pad seeks) ----
      if (seekOverlayText.isNotBlank() && !hudVisible) {
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
          Text(
            text = "${VaultMediaCore.formatMs(positionMs)}  ($seekOverlayText)",
            color = VaultIvory,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (discMenuMode && !hudVisible) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(18.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .border(1.dp, VaultAmber, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Text(
            text = "Disc Menu Mode · D-Pad navigates · MENU / Back for HUD",
            color = VaultAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (isBuffering && !hudVisible && !isAudio) {
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
          val pctLabel = if (bufferingPct > 0f && bufferingPct < 100f) " ${bufferingPct.toInt()}%" else ""
          val boostTag = if (useProxy) " · Cache Boost" else ""
          Text("Buffering$pctLabel$boostTag…", color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
      }

      AnimatedVisibility(
        visible = hudVisible || isAudio,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .fillMaxSize()
          .focusProperties { canFocus = !anyDialogOpen },
      ) {
        BoxWithConstraints(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Black.copy(alpha = 0.72f),
                  Color.Transparent,
                  Color.Black.copy(alpha = 0.90f),
                ),
              ),
            ),
        ) {
          val isCompact = maxWidth < 1080.dp || maxHeight < 620.dp
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(
                horizontal = if (isCompact) 22.dp else 36.dp,
                vertical = if (isCompact) 18.dp else 28.dp,
              ),
          ) {
            Column(modifier = Modifier.align(Alignment.TopStart)) {
              Text(
                text = currentTitle,
                color = VaultIvory,
                fontSize = if (isCompact) 20.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = if (activeEngine == PlayerEngine.LIBVLC) "LibVLC" else "ExoPlayer",
                  color = VaultVermilionBright,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = passthroughMode.label.substringBefore(' ') + " Passthrough",
                  color = VaultPatina,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                )
                if (nerdStats.audioCodec.isNotBlank()) {
                  Text(
                    text = nerdStats.audioCodec + if (nerdStats.audioChannels.isNotBlank()) " ${nerdStats.audioChannels}" else "",
                    color = VaultAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                } else if (audioInfo.isNotBlank()) {
                  Text(text = audioInfo, color = VaultMuted, fontSize = 13.sp)
                }
                if (queueUrls.size > 1) {
                  Text(text = "Item ${currentIndex + 1} / ${queueUrls.size}", color = VaultMuted, fontSize = 13.sp)
                }
              }
              if (isBuffering) {
                Spacer(modifier = Modifier.height(6.dp))
                val pctTxt = if (bufferingPct in 1f..99f) " (${bufferingPct.toInt()}%)" else ""
                Text(text = "Buffering stream$pctTxt…", color = VaultPatina, fontSize = 13.sp)
              }
              if (statusNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = statusNote, color = VaultVermilionBright, fontSize = 14.sp)
              }
            }

            Column(
              modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp),
            ) {
              // ---- Focusable seek bar ----
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(if (seekBarFocused) 10.dp else 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.2f))
                    .focusRequester(seekBarFocus)
                    .onFocusChanged { seekBarFocused = it.isFocused }
                    .focusable(),
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(progress)
                      .height(if (seekBarFocused) 10.dp else 6.dp)
                      .background(if (seekBarFocused) VaultVermilionBright else VaultVermilion),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(text = VaultMediaCore.formatMs(positionMs), color = VaultIvory, fontSize = 13.sp)
                  if (seekBarFocused) {
                    Text(text = "D-Pad Left/Right to seek", color = VaultAmber, fontSize = 11.sp)
                  }
                  Text(
                    text = if (durationMs > 0L) VaultMediaCore.formatMs(durationMs) else "Streaming",
                    color = VaultMuted,
                    fontSize = 13.sp,
                  )
                }
              }

              // ---- Main control row: Play, Audio, Subs, Aspect, Player, Settings ----
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                  onClick = { hudActivityTick += 1; controls.togglePlay() },
                  modifier = Modifier.focusRequester(playButtonFocus),
                  colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
                ) {
                  Text(if (isPlaying) "Pause" else "Play", maxLines = 1)
                }

                if (queueUrls.size > 1) {
                  OutlinedButton(
                    onClick = {
                      hudActivityTick += 1
                      if (currentIndex > 0) { onSavePosition(currentRawUrl, controls.positionMs()); currentIndex -= 1 }
                    },
                    enabled = currentIndex > 0,
                  ) { Text("Prev", maxLines = 1) }
                  OutlinedButton(
                    onClick = {
                      hudActivityTick += 1
                      if (currentIndex < queueUrls.lastIndex) { onSavePosition(currentRawUrl, controls.positionMs()); currentIndex += 1 }
                    },
                    enabled = currentIndex < queueUrls.lastIndex,
                  ) { Text("Next", maxLines = 1) }
                }

                OutlinedButton(onClick = { hudActivityTick += 1; showAudioTrackDialog = true }) {
                  val activeTrack = audioTracks.firstOrNull { it.selected }
                  val lbl = if (activeTrack != null && activeTrack.codec.isNotBlank()) activeTrack.codec.take(12) else "Audio"
                  Text(lbl, maxLines = 1)
                }

                OutlinedButton(onClick = { hudActivityTick += 1; subtitlesEnabled = !subtitlesEnabled; controls.toggleSubs() }) {
                  Text(if (subtitlesEnabled) "Subs On" else "Subs Off", maxLines = 1)
                }

                OutlinedButton(onClick = { hudActivityTick += 1; aspectIndex = (aspectIndex + 1) % 3 }) {
                  val lbl = when (aspectIndex) { 1 -> "Fill"; 2 -> "Zoom"; else -> "Fit" }
                  Text(lbl, maxLines = 1)
                }

                if (activeEngine == PlayerEngine.LIBVLC && isDiscMedia) {
                  OutlinedButton(
                    onClick = {
                      discMenuMode = true
                      hudVisible = false
                      Toast.makeText(this@PlayerActivity, "Disc Menu Mode: D-Pad navigates · MENU/Back for HUD", Toast.LENGTH_SHORT).show()
                    },
                  ) { Text("Menu Nav", maxLines = 1) }
                  OutlinedButton(onClick = { hudActivityTick += 1; showDiscMenuDialog = true }) {
                    val curCh = discChapters.indexOfFirst { it.selected }
                    val lbl = if (curCh >= 0 && discChapters.isNotEmpty()) "Ch ${curCh + 1}/${discChapters.size}" else "Titles/Ch"
                    Text(lbl, maxLines = 1)
                  }
                }

                OutlinedButton(onClick = { hudActivityTick += 1; showPlayerDialog = true }) {
                  Text(if (activeEngine == PlayerEngine.LIBVLC) "LibVLC" else "ExoPlayer", maxLines = 1)
                }

                Spacer(modifier = Modifier.weight(1f))

                OutlinedButton(onClick = { hudActivityTick += 1; showSettingsDialog = true }) {
                  Text("Settings", maxLines = 1)
                }
              }

            }
          }
        }
      }

      // ==== AUDIO TRACK SELECTION DIALOG ====
      if (showAudioTrackDialog) {
        DialogOverlay(title = "Select Audio Track", onDismiss = { showAudioTrackDialog = false }) {
          if (audioTracks.isEmpty()) {
            Text("No audio tracks detected yet", color = VaultMuted, fontSize = 14.sp)
          } else {
            audioTracks.forEachIndexed { idx, track ->
              val focusReq = remember { FocusRequester() }
              LaunchedEffect(idx) { if (track.selected) runCatching { focusReq.requestFocus() } }
              Button(
                onClick = {
                  if (activeEngine == PlayerEngine.LIBVLC) {
                    activeVlcPlayer?.setAudioTrack(track.id)
                  } else {
                    VaultMediaCore.selectExoAudioTrack(activeExoPlayer, track.id)
                  }
                  showAudioTrackDialog = false
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusReq),
                colors = ButtonDefaults.colors(
                  containerColor = if (track.selected) VaultVermilion else VaultBgElevated,
                  contentColor = VaultIvory, focusedContainerColor = VaultVermilionBright,
                ),
              ) {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(track.name, fontSize = 15.sp, fontWeight = if (track.selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (track.codec.isNotBlank() || track.channels.isNotBlank()) {
                      Text(listOf(track.codec, track.channels).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = if (track.selected) VaultIvory.copy(alpha = 0.8f) else VaultMuted)
                    }
                  }
                  if (track.selected) Text("Active", color = VaultPatina, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
              }
              if (idx < audioTracks.lastIndex) Spacer(modifier = Modifier.height(6.dp))
            }
          }
        }
      }

      // ==== DISC TITLES & CHAPTERS DIALOG ====
      if (showDiscMenuDialog) {
        DialogOverlay(title = "Disc Titles & Chapters", onDismiss = { showDiscMenuDialog = false }) {
          if (discTitles.isEmpty() && discChapters.isEmpty()) {
            Text(
              "No disc titles/chapters reported yet. Try External → VLC or Kodi if this ISO needs full menu navigation.",
              color = VaultMuted,
              fontSize = 13.sp,
            )
          } else {
            if (discTitles.isNotEmpty()) {
              Text("Titles (${discTitles.size})", color = VaultPatina, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              Spacer(modifier = Modifier.height(4.dp))
              discTitles.forEach { t ->
                Button(
                  onClick = { controls.selectTitle(t.id); showDiscMenuDialog = false },
                  modifier = Modifier.fillMaxWidth(),
                  colors = ButtonDefaults.colors(
                    containerColor = if (t.selected) VaultVermilion else VaultBgElevated,
                    contentColor = VaultIvory,
                    focusedContainerColor = VaultVermilionBright,
                  ),
                ) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val tag = if (t.isMenu) " [Menu]" else ""
                    Text("${t.name}$tag", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (t.durationMs > 0L) Text(VaultMediaCore.formatMs(t.durationMs), fontSize = 12.sp, color = VaultMuted)
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
              }
            }
            if (discChapters.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              Text("Chapters (${discChapters.size})", color = VaultAmber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              Spacer(modifier = Modifier.height(4.dp))
              discChapters.forEach { c ->
                OutlinedButton(
                  onClick = { controls.selectChapter(c.id); showDiscMenuDialog = false },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (c.durationMs > 0L) Text(VaultMediaCore.formatMs(c.durationMs), fontSize = 12.sp, color = VaultMuted)
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
              }
            }
          }
        }
      }

      // ==== PLAYER SELECTION DIALOG ====
      if (showPlayerDialog) {
        DialogOverlay(title = "Select Player", onDismiss = { showPlayerDialog = false }) {
          Text("Built-in", color = VaultPatina, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(6.dp))
          listOf(PlayerEngine.LIBVLC, PlayerEngine.EXOPLAYER).forEach { eng ->
            val isCurrent = activeEngine == eng
            Button(
              onClick = { if (!isCurrent) { onSavePosition(currentRawUrl, controls.positionMs()); activeEngine = eng }; showPlayerDialog = false },
              modifier = Modifier.fillMaxWidth(),
              colors = ButtonDefaults.colors(containerColor = if (isCurrent) VaultVermilion else VaultBgElevated, contentColor = VaultIvory, focusedContainerColor = VaultVermilionBright),
            ) {
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(eng.label.substringBefore('(').trim(), fontSize = 14.sp)
                if (isCurrent) Text("Active", color = VaultPatina, fontWeight = FontWeight.Bold)
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text("External", color = VaultAmber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(6.dp))
          val externals = listOf(PlayerEngine.VLC, PlayerEngine.MPV, PlayerEngine.KODI, PlayerEngine.MX_FREE, PlayerEngine.SYSTEM_CHOOSER)
          externals.forEach { eng ->
            OutlinedButton(onClick = { showPlayerDialog = false; onLaunchExternal(eng, currentRawUrl, currentTitle) }, modifier = Modifier.fillMaxWidth()) {
              Text(eng.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.height(4.dp))
          }
        }
      }

      // ==== SETTINGS DIALOG ====
      if (showSettingsDialog) {
        DialogOverlay(title = "Player Settings", onDismiss = { showSettingsDialog = false }) {
          Text("HDMI Passthrough", color = VaultPatina, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(4.dp))
          AudioPassthroughMode.entries.forEach { mode ->
            val isCurrent = passthroughMode == mode
            Button(
              onClick = { onSavePosition(currentRawUrl, controls.positionMs()); passthroughMode = mode },
              modifier = Modifier.fillMaxWidth(),
              colors = ButtonDefaults.colors(
                containerColor = if (isCurrent) VaultVermilion else VaultBgElevated,
                contentColor = VaultIvory,
                focusedContainerColor = VaultVermilionBright,
              ),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(mode.label, fontSize = 14.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium)
                Text(mode.description, fontSize = 11.sp, color = VaultMuted, maxLines = 2)
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text("D-pad Seek Step", color = VaultPatina, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5000L to "5s", 10000L to "10s", 15000L to "15s", 30000L to "30s").forEach { (ms, lbl) ->
              Button(
                onClick = { seekStepMs = ms },
                colors = ButtonDefaults.colors(
                  containerColor = if (seekStepMs == ms) VaultVermilion else VaultBgElevated,
                  contentColor = VaultIvory,
                  focusedContainerColor = VaultVermilionBright,
                ),
              ) { Text(lbl) }
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = { showNerdStats = !showNerdStats },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.colors(
              containerColor = if (showNerdStats) VaultVermilion else VaultBgElevated,
              contentColor = VaultIvory,
              focusedContainerColor = VaultVermilionBright,
            ),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Nerd Stats Overlay", fontSize = 14.sp)
              Text(if (showNerdStats) "ON" else "OFF", color = if (showNerdStats) VaultPatina else VaultMuted)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Stream Proxy", color = VaultMuted, fontSize = 13.sp)
            Text(if (useProxy) "Active" else "Off", color = if (useProxy) VaultPatina else VaultMuted, fontSize = 13.sp)
          }
        }
      }
    }
  }

  @Composable
  private fun DialogOverlay(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val firstItemFocus = remember { FocusRequester() }
    // Auto-focus first item in the dialog after a brief delay
    LaunchedEffect(Unit) { delay(100); runCatching { firstItemFocus.requestFocus() } }
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.85f))
        .focusable(),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 520.dp)
          .heightIn(max = 480.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(VaultBgSurface)
          .border(1.dp, VaultBorder, RoundedCornerShape(16.dp))
          .padding(24.dp)
          .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(title, color = VaultIvory, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          OutlinedButton(onClick = onDismiss) { Text("Close", maxLines = 1) }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .focusRequester(firstItemFocus),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          content()
        }
      }
    }
  }
}
