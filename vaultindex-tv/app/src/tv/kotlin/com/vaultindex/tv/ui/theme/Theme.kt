package com.vaultindex.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val VaultDarkScheme = darkColorScheme(
  primary = VaultVermilion,
  onPrimary = androidx.compose.ui.graphics.Color.White,
  primaryContainer = VaultBgElevated,
  onPrimaryContainer = VaultIvory,
  secondary = VaultPatina,
  onSecondary = VaultBgCanvas,
  background = VaultBgCanvas,
  onBackground = VaultIvory,
  surface = VaultBgSurface,
  onSurface = VaultIvory,
  surfaceVariant = VaultBgElevated,
  onSurfaceVariant = VaultMuted,
  border = VaultBorder,
)

@Composable
fun VaultTVTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = VaultDarkScheme,
    typography = VaultTypography,
    content = content,
  )
}
