package com.muteify.app.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.PlayerStatus

/** Height of the mini player card, without its outer margin. */
val MiniPlayerHeight = 60.dp

private val MiniShape = RoundedCornerShape(10.dp)

/**
 * Compact mini player in the style of mobile music apps: cover, title and artist,
 * devices, favorite and play/pause, with a thin progress line along the bottom edge. Tapping it opens Now
 * Playing. Wider windows also get previous, next and stop.
 */
@Composable
fun PlayerBar(
    state: PlaybackState,
    controller: PlayerController,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = state.current ?: return
    BoxWithConstraints(modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MiniShape)
                .background(MuteifyColors.SurfaceHighest)
                .clickable(onClick = onExpand),
        ) {
            Row(
                Modifier.fillMaxWidth().height(MiniPlayerHeight - 2.dp).padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GeneratedArtwork(
                    seed = item.artist,
                    label = item.title,
                    modifier = Modifier.size(42.dp),
                    cornerRadius = 6.dp,
                    showLabel = false,
                    imageUrl = item.artworkUrl,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DevicesButton(compact = true)
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remover dos favoritos" else "Favoritar",
                            tint = if (isFavorite) MuteifyColors.Magenta else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (wide) BarIcon(Icons.Filled.SkipPrevious, "Anterior", onClick = controller::previous)
                    PlayPauseButton(state, controller::toggle)
                    if (wide) BarIcon(Icons.Filled.SkipNext, "Próxima", enabled = state.hasNext, onClick = controller::next)
                    if (wide) BarIcon(Icons.Filled.Close, "Parar", onClick = controller::stop)
                }
            }
            ProgressLine(state)
        }
    }
}

@Composable
private fun PlayPauseButton(state: PlaybackState, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        if (state.status == PlayerStatus.RESOLVING || state.status == PlayerStatus.BUFFERING) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Icon(
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (state.isPlaying) "Pausar" else "Tocar",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, label, tint = if (enabled) Color.White else Translucent, modifier = Modifier.size(24.dp))
    }
}

/** Two-pixel progress line inset along the card's bottom edge. */
@Composable
private fun ProgressLine(state: PlaybackState) {
    val duration = state.durationMs.takeIf { it > 0 } ?: state.current?.durationMs ?: 0L
    val fraction = if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(Translucent)) {
        Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(Color.White))
    }
}
