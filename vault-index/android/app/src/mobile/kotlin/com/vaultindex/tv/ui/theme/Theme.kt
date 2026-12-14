package com.vaultindex.tv.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vaultindex.tv.data.AppThemeMode

// D3 Motion Studio Dark + Royal Signal Blue
private val VaultMobileDarkScheme = darkColorScheme(
  primary = VaultSignalBright,
  onPrimary = Color.White,
  primaryContainer = Color(0xFF172554),
  onPrimaryContainer = Color(0xFFDBEAFE),
  secondary = VaultPatina,
  onSecondary = Color(0xFF002617),
  secondaryContainer = Color(0xFF063723),
  onSecondaryContainer = Color(0xFFA7F3D0),
  tertiary = VaultTeal,
  onTertiary = Color(0xFF002420),
  tertiaryContainer = Color(0xFF0F2E2B),
  onTertiaryContainer = Color(0xFF99F6E4),
  error = VaultRose,
  background = VaultBgCanvas,
  onBackground = VaultIvory,
  surface = VaultBgSurface,
  onSurface = VaultIvory,
  surfaceContainerLowest = VaultBgCanvas,
  surfaceContainerLow = VaultBgWindow,
  surfaceContainer = VaultBgSurface,
  surfaceContainerHigh = VaultBgElevated,
  surfaceContainerHighest = VaultBgFocused,
  surfaceVariant = VaultBgElevated,
  onSurfaceVariant = VaultMuted,
  outline = VaultBorder,
  outlineVariant = Color(0xFF1E1E24),
)

// D3 Motion Airy Daylight Light Palette
private val VaultMobileLightScheme = lightColorScheme(
  primary = VaultLightSignal,
  onPrimary = Color.White,
  primaryContainer = VaultLightSignalContainer,
  onPrimaryContainer = VaultLightSignalInk,
  secondary = VaultLightPatina,
  onSecondary = Color.White,
  secondaryContainer = VaultLightPatinaContainer,
  onSecondaryContainer = VaultLightPatinaInk,
  tertiary = Color(0xFF0D9488),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFCCFBF1),
  onTertiaryContainer = Color(0xFF042F2E),
  error = VaultRose,
  background = VaultLightCanvas,
  onBackground = VaultLightInk,
  surface = VaultLightSurface,
  onSurface = VaultLightInk,
  surfaceContainerLowest = Color.White,
  surfaceContainerLow = VaultLightCanvas,
  surfaceContainer = VaultLightContainer,
  surfaceContainerHigh = VaultLightContainerHigh,
  surfaceContainerHighest = Color(0xFFDDDDD8),
  surfaceVariant = VaultLightContainer,
  onSurfaceVariant = VaultLightMuted,
  outline = VaultLightOutline,
  outlineVariant = Color(0xFFE7E7E2),
)

private val VaultMobileShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VaultTVTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val useDark = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  val context = LocalContext.current
  val scheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    useDark -> VaultMobileDarkScheme
    else -> VaultMobileLightScheme
  }

  MaterialTheme(
    colorScheme = scheme,
    typography = VaultTypography,
    shapes = VaultMobileShapes,
    content = content,
  )
}
