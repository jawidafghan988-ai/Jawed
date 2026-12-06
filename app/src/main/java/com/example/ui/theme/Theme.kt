package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ShadowDarkColorScheme =
  darkColorScheme(
    primary = ShadowCrimson,
    onPrimary = ShadowTextPrimary,
    primaryContainer = ShadowSurfaceElevated,
    onPrimaryContainer = ShadowTextPrimary,
    secondary = ShadowCyan,
    onSecondary = ShadowObsidian,
    secondaryContainer = ShadowSurface,
    onSecondaryContainer = ShadowTextPrimary,
    tertiary = ShadowAmber,
    onTertiary = ShadowObsidian,
    background = ShadowObsidian,
    onBackground = ShadowTextPrimary,
    surface = ShadowSurface,
    onSurface = ShadowTextPrimary,
    surfaceVariant = ShadowSurfaceElevated,
    onSurfaceVariant = ShadowTextSecondary,
    outline = ShadowBorder,
  )

@Composable
fun ShadowTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ShadowDarkColorScheme,
    typography = ShadowTypography,
    content = content,
  )
}
