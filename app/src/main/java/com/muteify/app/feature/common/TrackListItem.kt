package com.muteify.app.feature.common

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowCircleDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.domain.model.Track

/** Track row with duration and the "⋮" sheet, where the song is liked or queued. */
@Composable
fun TrackListItem(
    track: Track,
    modifier: Modifier = Modifier,
    index: Int? = null,
    unavailable: Boolean = false,
    /** The song's audio is on the device: a small lime arrow before the duration. */
    downloaded: Boolean = false,
    playing: Boolean = false,
    onClick: (() -> Unit)? = null,
    /** Opens the song's sheet; holding the row opens it unless [holdOpensMenu] is off. */
    menu: MutableState<Boolean> = remember { mutableStateOf(false) },
    /** Off where holding the row starts a drag, which opens the sheet by itself when released in place. */
    holdOpensMenu: Boolean = true,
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
        onLongClick = if (holdOpensMenu) ({ menu.value = true }) else null,
        highlighted = playing,
        modifier = if (unavailable) modifier.alpha(0.5f) else modifier,
    ) {
        if (downloaded) {
            Icon(
                Icons.Filled.ArrowCircleDown,
                stringResource(R.string.download_downloaded),
                tint = MuteifyColors.Lime,
                modifier = Modifier.size(14.dp),
            )
        }
        track.durationMs?.let {
            Text(formatDuration(it), style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
        }
        TrackMenu(
            title = track.title,
            subtitle = metaLine(track.artist, track.album),
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            trackId = track.id,
            state = menu,
            queueItem = { track.toQueueItem() },
            enabled = !unavailable,
            credits = track.credits(),
            moreActions = moreActions,
        )
    }
}
