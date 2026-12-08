package com.muteify.app.feature.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.muteify.app.R
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.FavoriteButton
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.toQueueItem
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
        metaLine(track.artist, stringResource(R.string.track_not_playable))
    } else {
        metaLine(track.artist, track.album)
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
        FavoriteButton(track.isFavorite, onToggle = { onToggleFavorite(track) })
        TrackMenu(
            queueItem = { track.toQueueItem() },
            enabled = !unavailable,
            moreActions = moreActions,
        )
    }
}
