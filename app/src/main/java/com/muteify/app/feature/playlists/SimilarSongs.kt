package com.muteify.app.feature.playlists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.radio.PlaylistSuggestions
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackMenu
import com.muteify.app.feature.search.ClearButton

/**
 * The end of a playlist: "Similar songs", a mix of songs like its own with a refresh, and
 * a search to add any song. The search results take the mix's place while there is a query.
 */
internal fun LazyListScope.similarSongs(
    viewModel: SimilarSongsViewModel,
    mix: SongsState,
    refreshing: Boolean,
    results: SongsState,
    added: Set<String>,
    playback: PlaybackState,
) {
    val searching = viewModel.query.text.isNotBlank()
    item(key = "similar-header") {
        LaunchedEffect(Unit) { viewModel.start() }
        SimilarHeader(viewModel, refreshing = refreshing || mix == SongsState.Loading, showRefresh = !searching)
    }
    val state = if (searching) results else mix
    when (state) {
        SongsState.Idle -> Unit
        SongsState.Loading -> item(key = "similar-loading") { LoadingRow() }
        is SongsState.Failed -> item(key = "similar-error") {
            ErrorText(state.message.asString(), Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm))
        }
        is SongsState.Loaded -> {
            if (state.songs.isEmpty()) {
                item(key = "similar-empty") {
                    Text(
                        stringResource(if (searching) R.string.similar_songs_no_results else R.string.similar_songs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                    )
                }
            }
            itemsIndexed(state.songs, key = { _, song -> "similar-${if (searching) "q" else "m"}-${song.videoId}" }) { i, song ->
                SuggestionRow(
                    song = song,
                    added = PlaylistSuggestions.songKey(song) in added,
                    playing = playback.isFrom(viewModel.source) &&
                        playback.current?.title == song.title && playback.current?.artworkUrl == song.thumbnailUrl,
                    onClick = { viewModel.play(state.songs, i) },
                    onAdd = { viewModel.add(song) },
                    queueItem = { viewModel.queueItem(song) },
                )
            }
        }
    }
}

@Composable
private fun SimilarHeader(viewModel: SimilarSongsViewModel, refreshing: Boolean, showRefresh: Boolean) {
    val focus = LocalFocusManager.current
    Column(Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.similar_songs_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.similar_songs_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                )
            }
            if (showRefresh) {
                IconButton(onClick = viewModel::refresh, enabled = !refreshing) {
                    if (refreshing) {
                        LoadingSpinner(size = 20.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, stringResource(R.string.similar_songs_refresh), tint = MuteifyColors.TextSecondary)
                    }
                }
            }
        }
        MuteifyTextField(
            state = viewModel.query,
            placeholder = stringResource(R.string.similar_songs_search),
            leadingIcon = Icons.Outlined.Search,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focus.clearFocus() },
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.sm),
            trailing = if (viewModel.query.text.isNotEmpty()) {
                { ClearButton(viewModel::clearQuery) }
            } else {
                null
            },
        )
    }
}

/** A suggested song: tap plays it, "+" adds it to the playlist (then shows a check). */
@Composable
private fun SuggestionRow(
    song: RemoteSong,
    added: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onAdd: () -> Unit,
    queueItem: () -> QueueItem,
) {
    val menu = remember { mutableStateOf(false) }
    TrackRow(
        title = song.title,
        subtitle = metaLine(song.artistLine, song.durationMs?.let(::formatDuration)),
        artworkSeed = song.artists.firstOrNull() ?: song.title,
        artworkUrl = song.thumbnailUrl,
        onClick = onClick,
        onLongClick = { menu.value = true },
        highlighted = playing,
        modifier = Modifier.padding(horizontal = Spacing.md),
    ) {
        IconButton(onClick = onAdd, enabled = !added) {
            if (added) {
                Icon(Icons.Outlined.CheckCircle, stringResource(R.string.similar_songs_added), tint = MuteifyColors.Lime)
            } else {
                Icon(Icons.Outlined.AddCircleOutline, stringResource(R.string.similar_songs_add), tint = MuteifyColors.TextSecondary)
            }
        }
        TrackMenu(song.title, song.artistLine, song.thumbnailUrl, queueItem = { queueItem() }, state = menu)
    }
}
