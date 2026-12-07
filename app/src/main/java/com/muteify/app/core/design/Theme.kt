package com.muteify.app.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MuteifyColorScheme = darkColorScheme(
    primary = MuteifyColors.Lime,
    onPrimary = MuteifyColors.OnLime,
    primaryContainer = MuteifyColors.SurfaceHighest,
    onPrimaryContainer = MuteifyColors.TextPrimary,
    secondary = MuteifyColors.Lavender,
    onSecondary = MuteifyColors.Background,
    tertiary = MuteifyColors.Magenta,
    background = MuteifyColors.Background,
    onBackground = MuteifyColors.TextPrimary,
    surface = MuteifyColors.Background,
    onSurface = MuteifyColors.TextPrimary,
    surfaceVariant = MuteifyColors.SurfaceHigh,
    onSurfaceVariant = MuteifyColors.TextSecondary,
    surfaceContainerLowest = MuteifyColors.Background,
    surfaceContainerLow = MuteifyColors.Surface,
    surfaceContainer = MuteifyColors.Surface,
    surfaceContainerHigh = MuteifyColors.SurfaceHigh,
    surfaceContainerHighest = MuteifyColors.SurfaceHighest,
    outline = MuteifyColors.Outline,
    outlineVariant = MuteifyColors.Outline,
    error = MuteifyColors.Error,
)

private val MuteifyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Spacing scale shared by every screen. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 20.dp
}

@Composable
fun MuteifyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MuteifyColorScheme,
        typography = MuteifyTypography,
        shapes = MuteifyShapes,
        content = content,
    )
}
