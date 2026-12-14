package com.vaultindex.tv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaultindex.tv.ui.theme.VaultRose
import com.vaultindex.tv.ui.theme.VaultSignalBright
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** D3 Motion Pro spring presets translated directly for Compose 60/120 FPS UIs. */
object D3Spring {
  val followFloat: SpringSpec<Float> = spring(stiffness = 900f, dampingRatio = 0.85f)
  val settleFloat: SpringSpec<Float> = spring(stiffness = 280f, dampingRatio = 0.68f)
  val softFloat: SpringSpec<Float> = spring(stiffness = 260f, dampingRatio = 0.78f)
  val popFloat: SpringSpec<Float> = spring(stiffness = 520f, dampingRatio = 0.52f)
  val settleDp: SpringSpec<Dp> = spring(stiffness = 280f, dampingRatio = 0.68f)
  val leadDp: SpringSpec<Dp> = spring(stiffness = 620f, dampingRatio = 0.76f)
  val softDp: SpringSpec<Dp> = spring(stiffness = 260f, dampingRatio = 0.78f)
  val settleIntOffset: SpringSpec<IntOffset> = spring(stiffness = 280f, dampingRatio = 0.74f)
}

object D3Radius {
  val Card = 22.dp
  val Panel = 16.dp
  val Tile = 12.dp
  val Row = 10.dp
  val Sm = 8.dp
  val Pill = 999.dp
}

/** Odometer animated integer counter with tabular numerals (zero layout jitter). */
@Composable
fun D3OdometerNumber(
  value: Int,
  color: Color,
  fontSize: TextUnit = 13.sp,
  fontWeight: FontWeight = FontWeight.Bold,
  modifier: Modifier = Modifier,
) {
  AnimatedContent(
    targetState = value,
    modifier = modifier,
    transitionSpec = {
      val dir = if (targetState >= initialState) 1 else -1
      (slideInVertically(animationSpec = D3Spring.settleIntOffset) { it * dir / 2 } + fadeIn()) togetherWith
        (slideOutVertically(animationSpec = D3Spring.settleIntOffset) { -it * dir / 2 } + fadeOut())
    },
    label = "d3_odometer",
  ) { target ->
    BasicText(
      text = target.toString(),
      style = TextStyle(
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFeatureSettings = "tnum",
      ),
      maxLines = 1,
    )
  }
}

/** Specular diagonal shimmer sweep for active searches / loading badges / buffering pills. */
fun Modifier.d3Shimmer(enabled: Boolean = true, highlightAlpha: Float = 0.14f): Modifier = composed {
  if (!enabled) return@composed this
  val transition = rememberInfiniteTransition(label = "d3_shimmer")
  val xFraction by transition.animateFloat(
    initialValue = -0.6f,
    targetValue = 1.6f,
    animationSpec = infiniteRepeatable(
      animation = androidx.compose.animation.core.tween(durationMillis = 1400, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "d3_shimmer_x",
  )
  drawWithContent {
    drawContent()
    val w = size.width
    val h = size.height
    if (w > 0f && h > 0f) {
      val startX = w * xFraction
      drawRect(
        brush = Brush.linearGradient(
          colors = listOf(Color.Transparent, Color.White.copy(alpha = highlightAlpha), Color.Transparent),
          start = Offset(startX - w * 0.35f, 0f),
          end = Offset(startX + w * 0.35f, h),
        ),
      )
    }
  }
}

/** Heart button with D3 pop spring + 8 radial expanding particles on like. */
@Composable
fun D3LikeBurstButton(
  isLiked: Boolean,
  inactiveColor: Color,
  size: Dp = 20.dp,
  modifier: Modifier = Modifier,
  onToggle: () -> Unit,
) {
  var prevLiked by remember { mutableStateOf(isLiked) }
  val burstProgress = remember { Animatable(0f) }
  val scale by animateFloatAsState(
    targetValue = if (isLiked) 1.0f else 0.94f,
    animationSpec = D3Spring.popFloat,
    label = "d3_like_scale",
  )

  LaunchedEffect(isLiked) {
    if (isLiked && !prevLiked) {
      burstProgress.snapTo(0f)
      burstProgress.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(durationMillis = 420))
    }
    prevLiked = isLiked
  }

  Box(
    modifier = modifier
      .size(size + 14.dp)
      .clip(CircleShape)
      .clickable(onClick = onToggle),
    contentAlignment = Alignment.Center,
  ) {
    val p = burstProgress.value
    if (p > 0.01f && p < 0.99f) {
      Canvas(modifier = Modifier.size(size + 14.dp)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val maxR = this.size.minDimension * 0.56f
        for (i in 0 until 8) {
          val rad = (i / 8f) * (2f * PI.toFloat())
          val dist = maxR * p
          val dotR = (2.6f * (1f - p)).coerceAtLeast(0.5f) * density
          drawCircle(
            color = (if (i % 2 == 0) VaultRose else VaultSignalBright).copy(alpha = 1f - p),
            radius = dotR,
            center = Offset(c.x + cos(rad) * dist, c.y + sin(rad) * dist),
          )
        }
      }
    }

    val heartTint = if (isLiked) VaultRose else inactiveColor
    Canvas(
      modifier = Modifier
        .size(size)
        .graphicsLayer(scaleX = scale, scaleY = scale),
    ) {
      val w = this.size.width
      val h = this.size.height
      val heart = Path().apply {
        moveTo(w * 0.50f, h * 0.86f)
        cubicTo(w * 0.14f, h * 0.62f, w * 0.06f, h * 0.34f, w * 0.25f, h * 0.20f)
        cubicTo(w * 0.38f, h * 0.10f, w * 0.48f, h * 0.22f, w * 0.50f, h * 0.29f)
        cubicTo(w * 0.52f, h * 0.22f, w * 0.62f, h * 0.10f, w * 0.75f, h * 0.20f)
        cubicTo(w * 0.94f, h * 0.34f, w * 0.86f, h * 0.62f, w * 0.50f, h * 0.86f)
        close()
      }
      if (isLiked) {
        drawPath(heart, color = heartTint)
      } else {
        drawPath(heart, color = heartTint, style = Stroke(width = w * 0.11f))
      }
    }
  }
}

/** Press-and-hold radial ring delete button for Mobile (prevents accidental folder deletion). */
@Composable
fun D3HoldDeleteButton(
  onConfirmedDelete: () -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = 32.dp,
) {
  val scope = rememberCoroutineScope()
  val progress = remember { Animatable(0f) }
  var holding by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(D3Radius.Sm))
      .background(if (holding) VaultRose.copy(alpha = 0.25f) else VaultRose.copy(alpha = 0.10f))
      .border(1.dp, if (holding) VaultRose else VaultRose.copy(alpha = 0.40f), RoundedCornerShape(D3Radius.Sm))
      .pointerInput(onConfirmedDelete) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          holding = true
          val job = scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(durationMillis = 520))
            if (holding) {
              holding = false
              progress.snapTo(0f)
              onConfirmedDelete()
            }
          }
          do {
            val event = awaitPointerEvent()
          } while (event.changes.any { it.pressed })
          holding = false
          job.cancel()
          scope.launch {
            progress.animateTo(0f, animationSpec = D3Spring.settleFloat)
          }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    if (progress.value > 0.01f) {
      Canvas(modifier = Modifier.size(size - 6.dp)) {
        drawArc(
          color = VaultRose,
          startAngle = -90f,
          sweepAngle = 360f * progress.value,
          useCenter = false,
          style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
      }
    }
    VaultTrashLogo(
      tint = if (holding) Color.White else VaultRose,
      modifier = Modifier.size(16.dp),
    )
  }
}

/** D3 Motion Jelly Scrubber: tracks drag velocity for squash-and-stretch thumb & springs cleanly back on release. */
@Composable
fun D3JellySeekBar(
  progress: Float,
  accent: Color = VaultSignalBright,
  trackColor: Color = Color.White.copy(alpha = 0.22f),
  onSeekChange: (Float) -> Unit,
  onSeekFinished: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var isDragging by remember { mutableStateOf(false) }
  var rawStretch by remember { mutableFloatStateOf(1f) }
  val stretchX by animateFloatAsState(
    targetValue = rawStretch,
    animationSpec = if (isDragging) D3Spring.followFloat else D3Spring.settleFloat,
    label = "d3_jelly_x",
  )
  val stretchY by animateFloatAsState(
    targetValue = if (rawStretch > 1f) (1f - (rawStretch - 1f) * 0.45f).coerceAtLeast(0.75f) else 1f,
    animationSpec = if (isDragging) D3Spring.followFloat else D3Spring.settleFloat,
    label = "d3_jelly_y",
  )
  val trackH by animateDpAsState(
    targetValue = if (isDragging) 8.dp else 5.dp,
    animationSpec = D3Spring.settleDp,
    label = "d3_jelly_track_h",
  )

  var currentRatio by remember(progress) { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
  if (!isDragging) {
    currentRatio = progress.coerceIn(0f, 1f)
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(28.dp)
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val ratio = (offset.x / w).coerceIn(0f, 1f)
          currentRatio = ratio
          onSeekChange(ratio)
          onSeekFinished(ratio)
        }
      }
      .pointerInput(Unit) {
        detectHorizontalDragGestures(
          onDragStart = { start ->
            isDragging = true
            val w = size.width.toFloat().coerceAtLeast(1f)
            currentRatio = (start.x / w).coerceIn(0f, 1f)
            onSeekChange(currentRatio)
          },
          onHorizontalDrag = { change, dragAmount ->
            change.consume()
            val w = size.width.toFloat().coerceAtLeast(1f)
            currentRatio = (currentRatio + dragAmount / w).coerceIn(0f, 1f)
            rawStretch = 1f + (abs(dragAmount) * 0.018f).coerceAtMost(0.42f)
            onSeekChange(currentRatio)
          },
          onDragEnd = {
            isDragging = false
            rawStretch = 1f
            onSeekFinished(currentRatio)
          },
          onDragCancel = {
            isDragging = false
            rawStretch = 1f
            onSeekFinished(currentRatio)
          },
        )
      },
    contentAlignment = Alignment.CenterStart,
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(22.dp),
    ) {
      val hPx = trackH.toPx()
      val yTop = (size.height - hPx) / 2f
      val radius = CornerRadius(hPx / 2f, hPx / 2f)

      drawRoundRect(
        color = trackColor,
        topLeft = Offset(0f, yTop),
        size = Size(size.width, hPx),
        cornerRadius = radius,
      )

      val fillW = (size.width * currentRatio).coerceIn(0f, size.width)
      if (fillW > 0f) {
        drawRoundRect(
          color = accent,
          topLeft = Offset(0f, yTop),
          size = Size(fillW, hPx),
          cornerRadius = radius,
        )
      }

      val thumbW = (if (isDragging) 14.dp else 11.dp).toPx() * stretchX
      val thumbH = (if (isDragging) 14.dp else 11.dp).toPx() * stretchY
      val thumbX = fillW.coerceIn(thumbW / 2f, (size.width - thumbW / 2f).coerceAtLeast(thumbW / 2f))
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(thumbX - thumbW / 2f, (size.height - thumbH) / 2f),
        size = Size(thumbW, thumbH),
        cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f),
      )
    }
  }
}
