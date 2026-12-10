package com.gesturereply.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = ObsidianBg,
    secondary = EmeraldActive,
    onSecondary = ObsidianBg,
    tertiary = AmberWarning,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    error = RoseError,
    onError = TextPrimary,
    outline = GlassBorderLight
)

@Composable
fun GestureReplyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = GestureReplyTypography,
        content = content
    )
}
