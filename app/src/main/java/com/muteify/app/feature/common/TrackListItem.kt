package com.muteify.app.feature.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.domain.model.Track

/** Track row with duration and a favorite toggle that writes straight to Room. */
@Composable
fun TrackListItem(
    track: Track,
    onToggleFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    unavailable: Boolean = false,
    playing: Boolean = false,
    onClick: (() -> Unit)? = null,
    /** More entries for the track's menu, after the queue actions; each gets a close callback. */
    moreActions: @Composable (close: () -> Unit) -> Unit = {},
) {
    val subtitle = if (unavailable) {
        "${track.artist} · não encontrada para tocar"
    } else {
        listOfNotNull(track.artist, track.album).joinToString(" · ")
    }
    TrackRow(
        title = track.title,
        subtitle = subtitle,
        artworkSeed = track.album ?: track.artist,
        artworkUrl = track.artworkUrl,
        leadingIndex = index,
        onClick = onClick,
        highlighted = playing,
        modifier = if (unavailable) modifier.alpha(0.5f) else modifier,
    ) {
        track.durationMs?.let {
            Text(formatDuration(it), style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
        }
        IconButton(onClick = { onToggleFavorite(track) }) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (track.isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                tint = if (track.isFavorite) MuteifyColors.Magenta else MuteifyColors.TextSecondary,
            )
        }
        TrackMenu(
            queueItem = { QueueItem(track.id, track.title, track.artist, track.artworkUrl, track.durationMs) },
            enabled = !unavailable,
            moreActions = moreActions,
        )
    }
}
