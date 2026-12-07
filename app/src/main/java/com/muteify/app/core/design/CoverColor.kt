package com.muteify.app.core.design

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SAMPLE_SIZE = 128
private const val MAX_LIGHTNESS = 0.34f
private const val MIN_LIGHTNESS = 0.16f
private const val MAX_SATURATION = 0.75f
private const val FADE_MS = 600

private val cache = LruCache<String, Int>(64)

/**
 * The cover's main color, darkened so white text stays readable on it, as Spotify tints its
 * mini player and lyrics. It eases from track to track; until the cover is read, and when
 * there is none, it is [MuteifyColors.CoverFallback].
 */
@Composable
fun animatedCoverColor(artworkUrl: String?): Color {
    val target = rememberCoverColor(artworkUrl) ?: MuteifyColors.CoverFallback
    val color by animateColorAsState(target, animationSpec = tween(FADE_MS), label = "coverColor")
    return color
}

/** [animatedCoverColor] without the easing: null until the cover is read. */
@Composable
fun rememberCoverColor(artworkUrl: String?): Color? {
    val context = LocalContext.current
    var color by remember(artworkUrl) { mutableStateOf(artworkUrl?.let { cache.get(it) }?.let(::Color)) }
    LaunchedEffect(artworkUrl) {
        if (artworkUrl == null) {
            color = MuteifyColors.CoverFallback
        } else if (color == null) {
            color = coverColor(context, artworkUrl)?.let(::Color) ?: MuteifyColors.CoverFallback
        }
    }
    return color
}

private suspend fun coverColor(context: Context, url: String): Int? {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(SAMPLE_SIZE)
        .allowHardware(false)
        .build()
    val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        ?: return null
    return withContext(Dispatchers.Default) {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch
            ?: return@withContext null
        backdropColor(swatch.rgb).also { cache.put(url, it) }
    }
}

/** Keeps the hue, caps saturation and holds lightness in a dark band. */
private fun backdropColor(rgb: Int): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb, hsl)
    hsl[1] = hsl[1].coerceAtMost(MAX_SATURATION)
    hsl[2] = hsl[2].coerceIn(MIN_LIGHTNESS, MAX_LIGHTNESS)
    return ColorUtils.HSLToColor(hsl)
}
