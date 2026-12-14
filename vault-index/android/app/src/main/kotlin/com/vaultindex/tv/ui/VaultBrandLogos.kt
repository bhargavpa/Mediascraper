package com.vaultindex.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared brand & table action logos rendered via Canvas/vector so TV & Mobile share identical crisp icons. */

@Composable
fun VaultPlayTriangleIcon(tint: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
      moveTo(w * 0.24f, h * 0.14f)
      lineTo(w * 0.86f, h * 0.50f)
      lineTo(w * 0.24f, h * 0.86f)
      close()
    }
    drawPath(path, color = tint)
  }
}

@Composable
fun VaultVlcConeLogo(modifier: Modifier = Modifier.size(18.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val vlcOrange = Color(0xFFFF8800)
    val vlcDark = Color(0xFFD96400)
    drawRoundRect(
      color = vlcDark,
      topLeft = Offset(w * 0.12f, h * 0.77f),
      size = Size(w * 0.76f, h * 0.17f),
      cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
    )
    val cone = Path().apply {
      moveTo(w * 0.44f, h * 0.08f)
      lineTo(w * 0.56f, h * 0.08f)
      lineTo(w * 0.76f, h * 0.79f)
      lineTo(w * 0.24f, h * 0.79f)
      close()
    }
    drawPath(cone, color = vlcOrange)
    val stripe1 = Path().apply {
      moveTo(w * 0.37f, h * 0.33f)
      lineTo(w * 0.63f, h * 0.33f)
      lineTo(w * 0.67f, h * 0.45f)
      lineTo(w * 0.33f, h * 0.45f)
      close()
    }
    drawPath(stripe1, color = Color.White)
    val stripe2 = Path().apply {
      moveTo(w * 0.30f, h * 0.57f)
      lineTo(w * 0.70f, h * 0.57f)
      lineTo(w * 0.73f, h * 0.69f)
      lineTo(w * 0.27f, h * 0.69f)
      close()
    }
    drawPath(stripe2, color = Color.White)
  }
}

@Composable
fun VaultMpvCircleLogo(modifier: Modifier = Modifier.size(18.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    drawCircle(color = Color(0xFF7B3FA0), radius = w * 0.46f)
    drawCircle(color = Color(0xFF4B1E6D), radius = w * 0.46f, style = Stroke(width = w * 0.07f))
    val play = Path().apply {
      moveTo(w * 0.38f, h * 0.27f)
      lineTo(w * 0.74f, h * 0.50f)
      lineTo(w * 0.38f, h * 0.73f)
      close()
    }
    drawPath(play, color = Color.White)
  }
}

@Composable
fun VaultKodiDiamondLogo(modifier: Modifier = Modifier.size(18.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val kodiBlue = Color(0xFF14B2E8)
    val diamond = Path().apply {
      moveTo(w * 0.50f, h * 0.06f)
      lineTo(w * 0.94f, h * 0.50f)
      lineTo(w * 0.50f, h * 0.94f)
      lineTo(w * 0.06f, h * 0.50f)
      close()
    }
    drawPath(diamond, color = kodiBlue)
    drawLine(Color.White, Offset(w * 0.39f, h * 0.30f), Offset(w * 0.39f, h * 0.70f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.62f, h * 0.31f), Offset(w * 0.42f, h * 0.50f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.42f, h * 0.50f), Offset(w * 0.62f, h * 0.69f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
  }
}

@Composable
fun VaultBucketAddLogo(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    drawArc(
      color = tint,
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(w * 0.24f, h * 0.10f),
      size = Size(w * 0.52f, h * 0.44f),
      style = Stroke(width = w * 0.10f, cap = StrokeCap.Round),
    )
    drawRoundRect(
      color = tint,
      topLeft = Offset(w * 0.14f, h * 0.32f),
      size = Size(w * 0.72f, h * 0.13f),
      cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
    )
    val pail = Path().apply {
      moveTo(w * 0.20f, h * 0.46f)
      lineTo(w * 0.80f, h * 0.46f)
      lineTo(w * 0.70f, h * 0.90f)
      lineTo(w * 0.30f, h * 0.90f)
      close()
    }
    drawPath(pail, color = tint)
  }
}

@Composable
fun VaultTrashLogo(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.10f
    drawLine(tint, Offset(w * 0.36f, h * 0.16f), Offset(w * 0.64f, h * 0.16f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.18f, h * 0.28f), Offset(w * 0.82f, h * 0.28f), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
    val can = Path().apply {
      moveTo(w * 0.25f, h * 0.32f)
      lineTo(w * 0.75f, h * 0.32f)
      lineTo(w * 0.70f, h * 0.88f)
      lineTo(w * 0.30f, h * 0.88f)
      close()
    }
    drawPath(can, color = tint.copy(alpha = 0.22f))
    drawPath(can, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    drawLine(tint, Offset(w * 0.43f, h * 0.45f), Offset(w * 0.43f, h * 0.74f), strokeWidth = stroke * 0.85f, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.57f, h * 0.45f), Offset(w * 0.57f, h * 0.74f), strokeWidth = stroke * 0.85f, cap = StrokeCap.Round)
  }
}

@Composable
fun VaultArrowUpLogo(tint: Color, modifier: Modifier = Modifier.size(15.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.13f
    drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.26f, h * 0.46f), Offset(w * 0.50f, h * 0.20f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.74f, h * 0.46f), Offset(w * 0.50f, h * 0.20f), strokeWidth = stroke, cap = StrokeCap.Round)
  }
}

@Composable
fun VaultArrowDownLogo(tint: Color, modifier: Modifier = Modifier.size(15.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.13f
    drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.26f, h * 0.54f), Offset(w * 0.50f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.74f, h * 0.54f), Offset(w * 0.50f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
  }
}

@Composable
fun VaultOpenFolderLogo(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.11f
    val box = Path().apply {
      moveTo(w * 0.52f, h * 0.20f)
      lineTo(w * 0.20f, h * 0.20f)
      lineTo(w * 0.20f, h * 0.80f)
      lineTo(w * 0.80f, h * 0.80f)
      lineTo(w * 0.80f, h * 0.48f)
    }
    drawPath(box, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(tint, Offset(w * 0.48f, h * 0.52f), Offset(w * 0.82f, h * 0.18f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.82f, h * 0.18f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.82f, h * 0.38f), strokeWidth = stroke, cap = StrokeCap.Round)
  }
}

@Composable
fun VaultEditLogo(tint: Color, modifier: Modifier = Modifier.size(15.dp)) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val pen = Path().apply {
      moveTo(w * 0.22f, h * 0.78f)
      lineTo(w * 0.28f, h * 0.56f)
      lineTo(w * 0.68f, h * 0.16f)
      lineTo(w * 0.84f, h * 0.32f)
      lineTo(w * 0.44f, h * 0.72f)
      close()
    }
    drawPath(pen, color = tint)
  }
}
