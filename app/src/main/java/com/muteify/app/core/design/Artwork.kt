package com.muteify.app.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.muteify.app.core.common.mosaicUrls
import kotlin.math.abs

/** Gradient pairs drawn from the brand palette, so placeholder covers never look random. */
private val ArtworkPalettes = listOf(
    MuteifyColors.Violet to MuteifyColors.Magenta,
    MuteifyColors.Magenta to Color(0xFFFF9A7A),
    Color(0xFF3B2A7A) to MuteifyColors.Lavender,
    Color(0xFF5A3FD9) to Color(0xFF39C6E0),
    Color(0xFF6B8A1F) to MuteifyColors.Lime,
    Color(0xFF8A2F6E) to MuteifyColors.Lavender,
)

/**
 * Cover art. The gradient generated from a stable seed is always drawn; when [imageUrl] is
 * set the remote image loads over it, so slow, failed or missing images still look right.
 */
@Composable
fun GeneratedArtwork(
    seed: String,
    label: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    showLabel: Boolean = true,
    imageUrl: String? = null,
) {
    val brush = remember(seed) {
        val (a, b) = ArtworkPalettes[abs(seed.hashCode()) % ArtworkPalettes.size]
        Brush.linearGradient(listOf(a, lerp(a, b, 0.55f), b))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (showLabel) {
            Text(
                text = initialsOf(label),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.padding(12.dp),
            )
        }
        val mosaic = remember(imageUrl) { mosaicUrls(imageUrl) }
        if (mosaic != null) {
            // 2 × 2 grid of track covers, like Spotify does for playlists of one's own.
            Column(Modifier.matchParentSize()) {
                mosaic.chunked(2).forEach { row ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        row.forEach { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        } else if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

internal fun initialsOf(text: String): String =
    text.split(' ', '-', '_')
        // Words that start with an emoji or symbol are skipped: taking their first char
        // would split a surrogate pair ("MPB 🇧🇷" became "M�").
        .filter { it.firstOrNull()?.isLetterOrDigit() == true }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "♪" }

/** Seed tied to the playlist id, so its cover stays the same after a rename. */
fun playlistArtworkSeed(playlistId: Long): String = "playlist-$playlistId"
