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
  val focusRing: Color,
  val scrimAlpha: Float,
)

val VaultTvDarkPalette = VaultTvPalette(
  isDark = true,
  canvas = VaultTvCanvas,
  canvasAccent = Color(0xFF152542),
  canvasBottom = Color(0xFF07090F),
  rail = VaultTvRail,
  surface = VaultTvSurface,
  surfaceHigh = VaultTvSurfaceHigh,
  surfaceFocused = VaultTvSurfaceFocused,
  border = VaultTvBorder,
  textPrimary = Color(0xFFF3F6FC),
  textMuted = Color(0xFFA3AEC2),
  accent = VaultTvCobalt,
  accentBright = VaultTvCobaltBright,
  accentSecondary = VaultTvCyan,
  positive = VaultPatina,
  amber = VaultAmber,
  focusRing = Color(0xFFF3F6FC),
  scrimAlpha = 0.74f,
)

// Android TV Daylight Low-Glare Light Palette (desaturated off-white surfaces, high-contrast ink & focus ring)
val VaultTvLightPalette = VaultTvPalette(
  isDark = false,
  canvas = Color(0xFFEDF2F7),
  canvasAccent = Color(0xFFD9E4F5),
  canvasBottom = Color(0xFFE3E9F2),
  rail = Color(0xFFE4EBF4),
  surface = Color(0xFFFFFFFF),
  surfaceHigh = Color(0xFFE7EEF7),
  surfaceFocused = Color(0xFFD3E1F7),
  border = Color(0xFFC4CFDF),
  textPrimary = Color(0xFF111827),
  textMuted = Color(0xFF475569),
  accent = Color(0xFF1D64E8),
  accentBright = Color(0xFF1553C7),
  accentSecondary = Color(0xFF0369A1),
  positive = Color(0xFF0D7A51),
  amber = Color(0xFF9A5B00),
  focusRing = Color(0xFF0F172A),
  scrimAlpha = 0.42f,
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
  onPrimaryContainer = Color(0xFFF3F6FC),
  secondary = VaultPatina,
  onSecondary = VaultTvCanvas,
  background = VaultTvCanvas,
  onBackground = Color(0xFFF3F6FC),
  surface = VaultTvSurface,
  onSurface = Color(0xFFF3F6FC),
  surfaceVariant = VaultTvSurfaceHigh,
  onSurfaceVariant = Color(0xFFA3AEC2),
  border = VaultTvBorder,
)

private val VaultTvLightScheme = lightColorScheme(
  primary = Color(0xFF1D64E8),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFD3E1F7),
  onPrimaryContainer = Color(0xFF0A2A66),
  secondary = Color(0xFF0D7A51),
  onSecondary = Color.White,
  background = Color(0xFFEDF2F7),
  onBackground = Color(0xFF111827),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF111827),
  surfaceVariant = Color(0xFFE7EEF7),
  onSurfaceVariant = Color(0xFF475569),
  border = Color(0xFFC4CFDF),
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
