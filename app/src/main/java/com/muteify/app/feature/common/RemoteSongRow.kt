package com.muteify.app.feature.common

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.domain.catalog.RemoteSong

/** "Djavan · 3:45": the artists and length of a YouTube Music song. */
val RemoteSong.subtitle: String get() = metaLine(artistLine, durationMs?.let(::formatDuration))

/** Seed of the generated cover shown until (or instead of) the song's thumbnail. */
val RemoteSong.artworkSeed: String get() = artists.firstOrNull() ?: title

/**
 * A YouTube Music song in a list (artist, album, versions, suggestions): tap plays it, the
 * "⋮" or a long press opens its [TrackMenu]. [actions] are drawn before the "⋮".
 */
@Composable
fun RemoteSongRow(
    song: RemoteSong,
    playing: Boolean,
    onClick: () -> Unit,
    queueItem: suspend () -> QueueItem,
    modifier: Modifier = Modifier,
    subtitle: String = song.subtitle,
    leadingIndex: Int? = null,
    /** False when every row shares the cover already shown in the header (an album). */
    showArtwork: Boolean = true,
    showVersions: Boolean = true,
    actions: @Composable () -> Unit = {},
) {
    val menu = remember { mutableStateOf(false) }
    TrackRow(
        title = song.title,
        subtitle = subtitle,
        artworkSeed = song.artworkSeed,
        artworkUrl = song.thumbnailUrl,
        leadingIndex = leadingIndex,
        artwork = if (showArtwork) null else ({}),
        onClick = onClick,
        onLongClick = { menu.value = true },
        highlighted = playing,
        modifier = modifier.padding(horizontal = Spacing.md),
    ) {
        actions()
        TrackMenu(
            song.title,
            song.artistLine,
            song.thumbnailUrl,
            queueItem = queueItem,
            state = menu,
            showVersions = showVersions,
            credits = remember(song) { song.credits() },
            showAlbum = showArtwork,
        )
    }
}
