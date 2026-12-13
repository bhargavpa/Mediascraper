package com.vaultindex.tv.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vaultindex.tv.data.AppThemeMode

private val VaultMobileDarkScheme = darkColorScheme(
  primary = VaultVermilionBright,
  onPrimary = Color(0xFF2C0900),
  primaryContainer = Color(0xFF5C1B09),
  onPrimaryContainer = Color(0xFFFFDAD1),
  secondary = VaultPatina,
  onSecondary = Color(0xFF002617),
  secondaryContainer = Color(0xFF0D3A27),
  onSecondaryContainer = Color(0xFF9BF4C4),
  tertiary = VaultAmber,
  onTertiary = Color(0xFF281800),
  tertiaryContainer = Color(0xFF472F00),
  onTertiaryContainer = Color(0xFFFFDFA8),
  background = VaultBgCanvas,
  onBackground = VaultIvory,
  surface = VaultBgSurface,
  onSurface = VaultIvory,
  surfaceContainerLowest = VaultBgCanvas,
  surfaceContainerLow = Color(0xFF141419),
  surfaceContainer = VaultBgSurface,
  surfaceContainerHigh = VaultBgElevated,
  surfaceContainerHighest = VaultBgFocused,
  surfaceVariant = VaultBgElevated,
  onSurfaceVariant = VaultMuted,
  outline = VaultBorder,
  outlineVariant = Color(0xFF282832),
)

private val VaultMobileLightScheme = lightColorScheme(
  primary = VaultLightVermilion,
  onPrimary = Color.White,
  primaryContainer = VaultLightVermilionContainer,
  onPrimaryContainer = VaultLightVermilionInk,
  secondary = VaultLightPatina,
  onSecondary = Color.White,
  secondaryContainer = VaultLightPatinaContainer,
  onSecondaryContainer = VaultLightPatinaInk,
  tertiary = Color(0xFF8C5A00),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFFDEA8),
  onTertiaryContainer = Color(0xFF2C1900),
  background = VaultLightCanvas,
  onBackground = VaultLightInk,
  surface = VaultLightSurface,
  onSurface = VaultLightInk,
  surfaceContainerLowest = Color.White,
  surfaceContainerLow = VaultLightCanvas,
  surfaceContainer = VaultLightContainer,
  surfaceContainerHigh = VaultLightContainerHigh,
  surfaceContainerHighest = Color(0xFFDDD5C7),
  surfaceVariant = VaultLightContainer,
  onSurfaceVariant = VaultLightMuted,
  outline = VaultLightOutline,
  outlineVariant = Color(0xFFE4DDD1),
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
