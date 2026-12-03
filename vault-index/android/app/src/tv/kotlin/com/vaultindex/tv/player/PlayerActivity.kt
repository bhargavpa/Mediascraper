package com.vaultindex.tv.player

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.vaultindex.tv.ui.theme.VaultBgCanvas
import com.vaultindex.tv.ui.theme.VaultIvory
import com.vaultindex.tv.ui.theme.VaultMuted
import com.vaultindex.tv.ui.theme.VaultPatina
import com.vaultindex.tv.ui.theme.VaultTVTheme
import com.vaultindex.tv.ui.theme.VaultVermilion
import com.vaultindex.tv.ui.theme.VaultVermilionBright
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.MediaPlayer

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
    var hudActivityTick by remember { mutableIntStateOf(0) }
    var swallowNextUpKeyCode by remember { mutableStateOf<Int?>(null) }
    val currentTitle = queueTitles.getOrElse(currentIndex) { "Archive Stream" }
    val currentRawUrl = queueUrls.getOrElse(currentIndex) { "" }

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
        runCatching { rootFocus.requestFocus() }
      }
    }

    DisposableEffect(Unit) {
      keyDispatchHandler = { event ->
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
                controls.seekDelta(15_000L)
                hudVisible = true
                hudActivityTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_MEDIA_REWIND -> {
                controls.seekDelta(-15_000L)
                hudVisible = true
                hudActivityTick += 1
                swallowNextUpKeyCode = code
                true
              }
              KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (!hudVisible && !isAudio) {
                  controls.seekDelta(-15_000L)
                  hudVisible = true
                  hudActivityTick += 1
                  swallowNextUpKeyCode = code
                  true
                } else {
                  hudActivityTick += 1
                  false
                }
              }
              KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (!hudVisible && !isAudio) {
                  controls.seekDelta(15_000L)
                  hudVisible = true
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
          }
          else -> false
        }
      }
      onDispose { keyDispatchHandler = null }
    }

    BackHandler {
      if (hudVisible && !isAudio) {
        hudVisible = false
      } else {
        onExit()
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(VaultBgCanvas)
        .focusRequester(rootFocus)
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
            statusNote = msg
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
        modifier = Modifier.fillMaxSize(),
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
                  text = if (activeEngine == PlayerEngine.LIBVLC) "LibVLC Engine" else "ExoPlayer",
                  color = VaultVermilionBright,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = passthroughMode.label,
                  color = VaultPatina,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                )
                if (useProxy) {
                  val hits = StreamProxyServer.cacheHits.get()
                  Text(
                    text = if (hits > 0L) "Range Proxy ($hits cache hits)" else "Range Proxy",
                    color = VaultMuted,
                    fontSize = 13.sp,
                  )
                }
                if (audioInfo.isNotBlank()) {
                  Text(text = audioInfo, color = VaultMuted, fontSize = 13.sp)
                }
                if (queueUrls.size > 1) {
                  Text(
                    text = "Item ${currentIndex + 1} / ${queueUrls.size}",
                    color = VaultMuted,
                    fontSize = 13.sp,
                  )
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
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Color.White.copy(alpha = 0.2f)),
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(progress)
                      .height(6.dp)
                      .background(VaultVermilion),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(text = VaultMediaCore.formatMs(positionMs), color = VaultIvory, fontSize = 13.sp)
                  Text(
                    text = if (durationMs > 0L) VaultMediaCore.formatMs(durationMs) else "Streaming",
                    color = VaultMuted,
                    fontSize = 13.sp,
                  )
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { hudActivityTick += 1; controls.togglePlay() },
                  modifier = Modifier.focusRequester(playButtonFocus),
                  colors = ButtonDefaults.colors(
                    containerColor = VaultVermilion,
                    contentColor = Color.White,
                  ),
                ) {
                  Text(if (isPlaying) "Pause" else "Play", maxLines = 1)
                }

                OutlinedButton(onClick = { hudActivityTick += 1; controls.seekDelta(-15_000L) }) { Text("-15s", maxLines = 1) }
                OutlinedButton(onClick = { hudActivityTick += 1; controls.seekDelta(15_000L) }) { Text("+15s", maxLines = 1) }

                if (queueUrls.size > 1) {
                  OutlinedButton(
                    onClick = {
                      hudActivityTick += 1
                      if (currentIndex > 0) {
                        onSavePosition(currentRawUrl, controls.positionMs())
                        currentIndex -= 1
                      }
                    },
                    enabled = currentIndex > 0,
                  ) { Text("Prev", maxLines = 1) }
                  OutlinedButton(
                    onClick = {
                      hudActivityTick += 1
                      if (currentIndex < queueUrls.lastIndex) {
                        onSavePosition(currentRawUrl, controls.positionMs())
                        currentIndex += 1
                      }
                    },
                    enabled = currentIndex < queueUrls.lastIndex,
                  ) { Text("Next", maxLines = 1) }
                }

                OutlinedButton(onClick = { hudActivityTick += 1; controls.cycleAudio() }) { Text("Audio Track", maxLines = 1) }

                OutlinedButton(
                  onClick = {
                    hudActivityTick += 1
                    val nextMode = when (passthroughMode) {
                      AudioPassthroughMode.AUTO_PASSTHROUGH -> AudioPassthroughMode.FORCE_PASSTHROUGH
                      AudioPassthroughMode.FORCE_PASSTHROUGH -> AudioPassthroughMode.PCM_STEREO
                      AudioPassthroughMode.PCM_STEREO -> AudioPassthroughMode.AUTO_PASSTHROUGH
                    }
                    onSavePosition(currentRawUrl, controls.positionMs())
                    passthroughMode = nextMode
                  },
                ) {
                  Text("HDMI: ${passthroughMode.label.substringBefore(' ')}", maxLines = 1)
                }

                OutlinedButton(onClick = {
                  hudActivityTick += 1
                  subtitlesEnabled = !subtitlesEnabled
                  controls.toggleSubs()
                }) {
                  Text(if (subtitlesEnabled) "Subs: On" else "Subs: Off", maxLines = 1)
                }

                OutlinedButton(onClick = {
                  hudActivityTick += 1
                  aspectIndex = (aspectIndex + 1) % 3
                }) {
                  val lbl = when (aspectIndex) {
                    1 -> "Fill"
                    2 -> "Zoom"
                    else -> "Fit"
                  }
                  Text("Aspect: $lbl", maxLines = 1)
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    hudActivityTick += 1
                    onSavePosition(currentRawUrl, controls.positionMs())
                    activeEngine = if (activeEngine == PlayerEngine.LIBVLC) PlayerEngine.EXOPLAYER else PlayerEngine.LIBVLC
                  },
                ) {
                  Text(if (activeEngine == PlayerEngine.LIBVLC) "Use ExoPlayer" else "Use LibVLC", maxLines = 1)
                }
                Text("External:", color = VaultMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                OutlinedButton(onClick = { hudActivityTick += 1; onLaunchExternal(PlayerEngine.VLC, currentRawUrl, currentTitle) }) {
                  Text("VLC", maxLines = 1)
                }
                OutlinedButton(onClick = { hudActivityTick += 1; onLaunchExternal(PlayerEngine.MPV, currentRawUrl, currentTitle) }) {
                  Text("MPV", maxLines = 1)
                }
                OutlinedButton(onClick = { hudActivityTick += 1; onLaunchExternal(PlayerEngine.KODI, currentRawUrl, currentTitle) }) {
                  Text("Kodi", maxLines = 1)
                }
                OutlinedButton(onClick = { hudActivityTick += 1; onLaunchExternal(PlayerEngine.SYSTEM_CHOOSER, currentRawUrl, currentTitle) }) {
                  Text("Other…", maxLines = 1)
                }
              }
            }
          }
        }
      }
    }
  }
}
