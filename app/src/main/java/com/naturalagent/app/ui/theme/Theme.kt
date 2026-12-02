package com.naturalagent.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val SketchColors = lightColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    secondary = Accent2,
    onSecondary = OnAccent,
    secondaryContainer = AccentSoft,
    onSecondaryContainer = TextPrimary,
    tertiary = Teal,
    onTertiary = OnAccent,
    background = Bg,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextMuted,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHigh,
    surfaceContainerLow = Surface,
    surfaceContainerLowest = Bg,
    outline = Border,
    outlineVariant = Border,
    error = Danger,
    onError = OnAccent
)

@Composable
fun AgentkuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SketchColors,
        typography = Typography,
        content = content
    )
}
