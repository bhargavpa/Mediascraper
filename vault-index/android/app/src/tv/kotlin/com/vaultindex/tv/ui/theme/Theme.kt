package com.vaultindex.tv.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import com.vaultindex.tv.data.AppThemeMode

@Immutable
data class VaultTvPalette(
  val isDark: Boolean,
  val canvas: Color,
  val canvasAccent: Color,
  val canvasBottom: Color,
  val rail: Color,
  val surface: Color,
  val surfaceHigh: Color,
  val surfaceFocused: Color,
  val border: Color,
  val textPrimary: Color,
  val textMuted: Color,
  val accent: Color,
  val accentBright: Color,
  val accentSecondary: Color,
  val positive: Color,
  val amber: Color,
  val rose: Color,
  val focusRing: Color,
  val scrimAlpha: Float,
)

// D3 Motion Studio Dark Palette (#09090B / #0F0F12 / #141417 / #1C1C20 + Royal Signal Blue)
val VaultTvDarkPalette = VaultTvPalette(
  isDark = true,
  canvas = VaultTvCanvas,
  canvasAccent = Color(0xFF10131C),
  canvasBottom = Color(0xFF070709),
  rail = VaultTvRail,
  surface = VaultTvSurface,
  surfaceHigh = VaultTvSurfaceHigh,
  surfaceFocused = VaultTvSurfaceFocused,
  border = VaultTvBorder,
  textPrimary = Color(0xFFF4F4F5),
  textMuted = Color(0xFF9095A2),
  accent = VaultTvCobalt,
  accentBright = VaultTvCobaltBright,
  accentSecondary = VaultTvCyan,
  positive = VaultPatina,
  amber = VaultAmber,
  rose = VaultRose,
  focusRing = Color(0xFFF4F4F5),
  scrimAlpha = 0.78f,
)

// D3 Motion Airy Daylight Light Palette (#F7F7F5 / #EEEEEA / #FFFFFF + crisp Signal Blue)
val VaultTvLightPalette = VaultTvPalette(
  isDark = false,
  canvas = Color(0xFFF7F7F5),
  canvasAccent = Color(0xFFEBEEF8),
  canvasBottom = Color(0xFFEEEEEC),
  rail = Color(0xFFEEEEEC),
  surface = Color(0xFFFFFFFF),
  surfaceHigh = Color(0xFFEAEAE6),
  surfaceFocused = Color(0xFFDCE5FF),
  border = Color(0xFFD8D8D2),
  textPrimary = Color(0xFF141416),
  textMuted = Color(0xFF5C5C58),
  accent = Color(0xFF2563EB),
  accentBright = Color(0xFF1D4ED8),
  accentSecondary = Color(0xFF0D9488),
  positive = Color(0xFF059669),
  amber = Color(0xFFB45309),
  rose = Color(0xFFE11D48),
  focusRing = Color(0xFF141416),
  scrimAlpha = 0.45f,
)

val LocalVaultTvColors = staticCompositionLocalOf { VaultTvDarkPalette }

val VaultTvColors: VaultTvPalette
  @Composable
  @ReadOnlyComposable
  get() = LocalVaultTvColors.current

private val VaultTvDarkScheme = darkColorScheme(
  primary = VaultTvCobalt,
  onPrimary = Color.White,
  primaryContainer = VaultTvSurfaceHigh,
  onPrimaryContainer = Color(0xFFF4F4F5),
  secondary = VaultPatina,
  onSecondary = VaultTvCanvas,
  background = VaultTvCanvas,
  onBackground = Color(0xFFF4F4F5),
  surface = VaultTvSurface,
  onSurface = Color(0xFFF4F4F5),
  surfaceVariant = VaultTvSurfaceHigh,
  onSurfaceVariant = Color(0xFF9095A2),
  border = VaultTvBorder,
)

private val VaultTvLightScheme = lightColorScheme(
  primary = Color(0xFF2563EB),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFEEF2FF),
  onPrimaryContainer = Color(0xFF0A2472),
  secondary = Color(0xFF059669),
  onSecondary = Color.White,
  background = Color(0xFFF7F7F5),
  onBackground = Color(0xFF141416),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF141416),
  surfaceVariant = Color(0xFFEEEEEC),
  onSurfaceVariant = Color(0xFF5C5C58),
  border = Color(0xFFD8D8D2),
)

@Composable
fun VaultTVTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val useDark = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  val palette = if (useDark) VaultTvDarkPalette else VaultTvLightPalette
  val scheme = if (useDark) VaultTvDarkScheme else VaultTvLightScheme

  CompositionLocalProvider(LocalVaultTvColors provides palette) {
    MaterialTheme(
      colorScheme = scheme,
      typography = VaultTypography,
      content = content,
    )
  }
}
