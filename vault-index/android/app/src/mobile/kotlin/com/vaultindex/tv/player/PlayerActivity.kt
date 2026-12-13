package com.vaultindex.tv.player

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.data.VaultStorage
import com.vaultindex.tv.ui.theme.VaultBgCanvas
import com.vaultindex.tv.ui.theme.VaultBgElevated
import com.vaultindex.tv.ui.theme.VaultBorder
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
        MobilePlayerScreen(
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
  private fun MobilePlayerScreen(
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
    var hudTouchTick by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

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

    val currentTitle = queueTitles.getOrElse(currentIndex) { "Archive Stream" }
    val currentRawUrl = queueUrls.getOrElse(currentIndex) { "" }

    LaunchedEffect(currentIndex, useProxy) {
      if (useProxy) {
        queueUrls.getOrNull(currentIndex + 1)?.let { StreamProxyServer.prewarmInBackground(it) }
      }
      statusNote = ""
    }

    LaunchedEffect(hudVisible, isPlaying, isBuffering, isScrubbing, hudTouchTick) {
      if (hudVisible && isPlaying && !isBuffering && !isScrubbing && !isAudio) {
        delay(5000)
        hudVisible = false
      }
    }

    BackHandler { onExit() }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(VaultBgCanvas),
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

      // Dedicated touch scrim above AndroidView: tap toggles HUD, double-tap seeks ±15s
      Box(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(isAudio) {
            detectTapGestures(
              onTap = {
                if (!isAudio) {
                  hudVisible = !hudVisible
                  hudTouchTick += 1
                }
              },
              onDoubleTap = { offset ->
                val delta = if (offset.x < size.width / 2f) -15_000L else 15_000L
                controls.seekDelta(delta)
                hudVisible = true
                hudTouchTick += 1
              },
            )
          },
      )

      if (isBuffering && !hudVisible && !isAudio) {
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
          val pctLabel = if (bufferingPct > 0f && bufferingPct < 100f) " ${bufferingPct.toInt()}%" else ""
          val boostTag = if (useProxy) " · Cache Boost" else ""
          Text("Buffering$pctLabel$boostTag…", color = VaultIvory, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
      }

      AnimatedVisibility(
        visible = hudVisible || isAudio,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize(),
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Black.copy(alpha = 0.78f),
                  Color.Black.copy(alpha = 0.18f),
                  Color.Black.copy(alpha = 0.90f),
                ),
              ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
          // Top header bar with Back + stream badges
          Column(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onExit,
                border = BorderStroke(1.dp, VaultBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = VaultBgElevated.copy(alpha = 0.75f),
                  contentColor = VaultIvory,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text("← Back", maxLines = 1)
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = currentTitle,
                  color = VaultIvory,
                  fontSize = 17.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = if (activeEngine == PlayerEngine.LIBVLC) "LibVLC" else "ExoPlayer",
                    color = VaultVermilionBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(text = passthroughMode.label, color = VaultPatina, fontSize = 12.sp)
                  if (useProxy) {
                    val hits = StreamProxyServer.totalCacheHits()
                    Text(
                      text = if (hits > 0L) "Proxy ($hits hits)" else "Range Proxy",
                      color = VaultMuted,
                      fontSize = 12.sp,
                    )
                  }
                  if (audioInfo.isNotBlank()) {
                    Text(text = audioInfo, color = VaultMuted, fontSize = 12.sp)
                  }
                  if (queueUrls.size > 1) {
                    Text(text = "${currentIndex + 1} / ${queueUrls.size}", color = VaultMuted, fontSize = 12.sp)
                  }
                }
              }
            }
            if (isBuffering) {
              Spacer(modifier = Modifier.height(6.dp))
              val pctTxt = if (bufferingPct in 1f..99f) " (${bufferingPct.toInt()}%)" else ""
              Text(text = "Buffering stream$pctTxt…", color = VaultPatina, fontSize = 12.sp)
            }
            if (statusNote.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(text = statusNote, color = VaultVermilionBright, fontSize = 13.sp)
            }
          }

          // Center transport buttons for effortless touch tapping
          Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (queueUrls.size > 1) {
              FilledTonalButton(
                onClick = {
                  hudTouchTick += 1
                  if (currentIndex > 0) {
                    onSavePosition(currentRawUrl, controls.positionMs())
                    currentIndex -= 1
                  }
                },
                enabled = currentIndex > 0,
              ) { Text("Prev") }
            }
            FilledTonalButton(onClick = { hudTouchTick += 1; controls.seekDelta(-15_000L) }) {
              Text("-15s")
            }
            Button(
              onClick = { hudTouchTick += 1; controls.togglePlay() },
              colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
              contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) {
              Text(if (isPlaying) "Pause" else "Play", fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(onClick = { hudTouchTick += 1; controls.seekDelta(15_000L) }) {
              Text("+15s")
            }
            if (queueUrls.size > 1) {
              FilledTonalButton(
                onClick = {
                  hudTouchTick += 1
                  if (currentIndex < queueUrls.lastIndex) {
                    onSavePosition(currentRawUrl, controls.positionMs())
                    currentIndex += 1
                  }
                },
                enabled = currentIndex < queueUrls.lastIndex,
              ) { Text("Next") }
            }
          }

          // Bottom timeline Slider + Player/External options
          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val liveFraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            val shownPosMs = if (isScrubbing && durationMs > 0L) (scrubFraction * durationMs).toLong() else positionMs

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(text = VaultMediaCore.formatMs(shownPosMs), color = VaultIvory, fontSize = 12.sp)
              Slider(
                value = if (isScrubbing) scrubFraction else liveFraction,
                enabled = durationMs > 0L,
                onValueChange = { frac ->
                  isScrubbing = true
                  scrubFraction = frac
                  hudTouchTick += 1
                },
                onValueChangeFinished = {
                  if (durationMs > 0L) {
                    controls.seekToMs((scrubFraction * durationMs).toLong())
                  }
                  isScrubbing = false
                  hudTouchTick += 1
                },
                colors = SliderDefaults.colors(
                  thumbColor = VaultVermilionBright,
                  activeTrackColor = VaultVermilion,
                  inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.weight(1f),
              )
              Text(
                text = if (durationMs > 0L) VaultMediaCore.formatMs(durationMs) else "Streaming",
                color = VaultMuted,
                fontSize = 12.sp,
              )
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              SmallHudButton("Audio Track") { hudTouchTick += 1; controls.cycleAudio() }
              SmallHudButton("HDMI: ${passthroughMode.label.substringBefore(' ')}") {
                hudTouchTick += 1
                val nextMode = when (passthroughMode) {
                  AudioPassthroughMode.AUTO_PASSTHROUGH -> AudioPassthroughMode.FORCE_PASSTHROUGH
                  AudioPassthroughMode.FORCE_PASSTHROUGH -> AudioPassthroughMode.PCM_STEREO
                  AudioPassthroughMode.PCM_STEREO -> AudioPassthroughMode.AUTO_PASSTHROUGH
                }
                onSavePosition(currentRawUrl, controls.positionMs())
                passthroughMode = nextMode
              }
              SmallHudButton(if (subtitlesEnabled) "Subs: On" else "Subs: Off") {
                hudTouchTick += 1
                subtitlesEnabled = !subtitlesEnabled
                controls.toggleSubs()
              }
              val aspectLbl = when (aspectIndex) {
                1 -> "Fill"
                2 -> "Zoom"
                else -> "Fit"
              }
              SmallHudButton("Aspect: $aspectLbl") {
                hudTouchTick += 1
                aspectIndex = (aspectIndex + 1) % 3
              }
              SmallHudButton(if (activeEngine == PlayerEngine.LIBVLC) "Use ExoPlayer" else "Use LibVLC") {
                hudTouchTick += 1
                onSavePosition(currentRawUrl, controls.positionMs())
                activeEngine = if (activeEngine == PlayerEngine.LIBVLC) PlayerEngine.EXOPLAYER else PlayerEngine.LIBVLC
              }
              SmallHudButton("VLC") { hudTouchTick += 1; onLaunchExternal(PlayerEngine.VLC, currentRawUrl, currentTitle) }
              SmallHudButton("MPV") { hudTouchTick += 1; onLaunchExternal(PlayerEngine.MPV, currentRawUrl, currentTitle) }
              SmallHudButton("Kodi") { hudTouchTick += 1; onLaunchExternal(PlayerEngine.KODI, currentRawUrl, currentTitle) }
              SmallHudButton("Other…") { hudTouchTick += 1; onLaunchExternal(PlayerEngine.SYSTEM_CHOOSER, currentRawUrl, currentTitle) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SmallHudButton(label: String, onClick: () -> Unit) {
  OutlinedButton(
    onClick = onClick,
    border = BorderStroke(1.dp, VaultBorder),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = VaultBgElevated.copy(alpha = 0.72f),
      contentColor = VaultIvory,
    ),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Text(label, fontSize = 12.sp, maxLines = 1)
  }
}
