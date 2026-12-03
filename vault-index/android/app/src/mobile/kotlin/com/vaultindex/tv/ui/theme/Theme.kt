package com.vaultindex.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val VaultMobileDarkScheme = darkColorScheme(
  primary = VaultVermilion,
  onPrimary = Color.White,
  primaryContainer = VaultBgElevated,
  onPrimaryContainer = VaultIvory,
  secondary = VaultPatina,
  onSecondary = VaultBgCanvas,
  secondaryContainer = VaultBgElevated,
  onSecondaryContainer = VaultPatina,
  background = VaultBgCanvas,
  onBackground = VaultIvory,
  surface = VaultBgSurface,
  onSurface = VaultIvory,
  surfaceVariant = VaultBgElevated,
  onSurfaceVariant = VaultMuted,
  outline = VaultBorder,
  outlineVariant = VaultBorder,
)

@Composable
fun VaultTVTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = VaultMobileDarkScheme,
    typography = VaultTypography,
    content = content,
  )
}
