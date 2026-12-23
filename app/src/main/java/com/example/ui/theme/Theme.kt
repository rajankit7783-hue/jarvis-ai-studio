package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = JarvisVoid,
    primaryContainer = JarvisSurfaceHigh,
    onPrimaryContainer = ArcCyanBright,
    secondary = StarkSky,
    onSecondary = JarvisVoid,
    secondaryContainer = JarvisSurfaceUser,
    onSecondaryContainer = HudTextPrimary,
    tertiary = StarkAmber,
    onTertiary = JarvisVoid,
    tertiaryContainer = StarkAmberSoft,
    onTertiaryContainer = StarkAmber,
    background = JarvisVoid,
    onBackground = HudTextPrimary,
    surface = JarvisAbyss,
    onSurface = HudTextPrimary,
    surfaceVariant = JarvisSurface,
    onSurfaceVariant = HudTextSecondary,
    outline = ArcCyanBorder,
    outlineVariant = ArcCyanBorderSoft,
    error = StarkCrimson,
    onError = JarvisVoid,
    errorContainer = StarkCrimsonSoft,
    onErrorContainer = StarkCrimson
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
