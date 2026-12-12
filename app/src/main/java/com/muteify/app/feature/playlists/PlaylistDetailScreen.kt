package com.muteify.app.feature.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.appViewModel
import com.muteify.app.core.common.mosaicUrls
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.domain.model.Track
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.feature.common.rememberReorderState
import com.muteify.app.navigation.BottomBarClearance
import java.text.Normalizer
import kotlinx.coroutines.flow.map

@Composable
fun PlaylistDetailScreen(playlistId: Long, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "playlist-$playlistId") {
        PlaylistDetailViewModel(it.library, it.matching, it.player, it.playlistSync, it.downloads, playlistId)
    }
    val ownerName by appContainer().preferences.preferences
        .map { it.displayName }
        .collectAsStateWithLifecycle(initialValue = "")
    val search = rememberTextFieldState()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    var choosingQuality by rememberSaveable { mutableStateOf(false) }
    var confirmingRemoveDownload by rememberSaveable { mutableStateOf(false) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val shuffleMode by viewModel.shuffleMode.collectAsStateWithLifecycle()
    val similar = appViewModel(key = "similar-$playlistId") {
        SimilarSongsViewModel(it.suggestions, it.library, it.radio, it.player, playlistId)
    }
    val similarMix by similar.mix.collectAsStateWithLifecycle()
    val similarRefreshing by similar.refreshing.collectAsStateWithLifecycle()
    val similarResults by similar.results.collectAsStateWithLifecycle()
    val similarAdded by similar.added.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val ready = when (val s = state) {
        PlaylistDetailState.Loading -> return FullScreenMessage(stringResource(R.string.loading))
        PlaylistDetailState.Missing -> {
            LaunchedEffect(Unit) { onBack() }
            return
        }
        is PlaylistDetailState.Ready -> s
    }
    val playlist = ready.playlist

    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState, ready.entries, keyOf = { it.position }) { from, to -> viewModel.move(from, to) }
    val query = search.text.toString().trim()
    val searching = query.isNotEmpty()
    val shown = if (searching) reorder.shown.filter { it.track.matches(query) } else reorder.shown
    // The header's cover shrinks as the list scrolls over it.
    val density = LocalDensity.current
    val collapse = {
        if (listState.firstVisibleItemIndex > 0) 1f
        else (listState.firstVisibleItemScrollOffset / with(density) { 320.dp.toPx() }).coerceIn(0f, 1f)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            PlaylistHeader(
                playlist = playlist,
                ownerName = ownerName,
                colorSource = mosaicUrls(playlist.artworkUrl)?.first() ?: playlist.artworkUrl
                    ?: ready.entries.firstNotNullOfOrNull { it.track.artworkUrl },
                search = search,
                collapse = collapse,
                onBack = onBack,
                status = {
                    DownloadStatusLine(download, onRetry = viewModel::retryDownload)
                    if (!playlist.isLocal) SyncStatusLine(syncStatus, playlist.sourceLabel, onApply = viewModel::applySync)
                    // Progress matters only while searching, or when something was not found.
                    if (ready.match.running || ready.match.missing > 0) {
                        MatchStatusRow(ready.match, onRetry = viewModel::retryMissing)
                    }
                },
                actions = {
                    PlaylistActions(
                        playingThis = playback.isFrom(PlaybackSource.playlist(playlist.id)),
                        isPlaying = playback.isPlaying,
                        shuffle = shuffleMode,
                        canPlay = ready.match.matched > 0,
                        onPlay = { viewModel.playOrPause(ready.entries, ready.missing) },
                        onShuffle = viewModel::cycleShuffle,
                    ) {
                        DownloadButton(download) {
                            if (download.kept) confirmingRemoveDownload = true else choosingQuality = true
                        }
                        if (!playlist.isLocal) {
                            IconButton(onClick = viewModel::refresh) {
                                Icon(Icons.Outlined.Refresh, stringResource(R.string.playlist_resync, playlist.sourceLabel), tint = MuteifyColors.TextSecondary)
                            }
                        }
                        PlaylistMenu(
                            pinned = playlist.pinned,
                            onPin = { viewModel.setPinned(!playlist.pinned) },
                            onRename = { renaming = true },
                            onDelete = { confirmingDelete = true },
                        )
                    }
                },
            )
        }
        if (searching && shown.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.playlist_search_empty, query),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.lg),
                )
            }
        }
        itemsIndexed(shown, key = { _, entry -> entry.position }) { i, entry ->
            val menu = remember(entry.position) { mutableStateOf(false) }
            // In an imported playlist only the songs the user added are theirs to move or remove.
            val editable = playlist.isLocal || entry.userAdded
            val reorderable = editable && !searching
            TrackListItem(
                entry.track,
                Modifier
                    .padding(horizontal = Spacing.md)
                    .then(if (reorderable) reorder.itemModifier(this, entry.position) { menu.value = true } else Modifier),
                menu = menu,
                holdOpensMenu = !reorderable,
                index = i + 1,
                unavailable = entry.track.id in ready.missing,
                downloaded = entry.track.id in downloaded,
                playing = playback.isCurrent(PlaybackSource.playlist(playlist.id), entry.track.id),
                onClick = { if (!reorderable || !reorder.wasHeld(entry.position)) viewModel.play(shown, ready.missing, i) },
                moreActions = { close ->
                    if (editable) {
                        SheetOption(
                            stringResource(R.string.remove_from_playlist),
                            onClick = { close(); viewModel.remove(i) },
                            icon = Icons.Outlined.RemoveCircleOutline,
                            color = MuteifyColors.Error,
                            iconTint = MuteifyColors.Error,
                        )
                    }
                },
            )
        }
        // Songs to add, below the playlist's own; hidden while finding a song in it.
        if (!searching) similarSongs(similar, similarMix, similarRefreshing, similarResults, similarAdded, playback)
    }

    if (choosingQuality) {
        DownloadQualitySheet(playlist.totalDurationMs, onDismiss = { choosingQuality = false }) {
            choosingQuality = false
            viewModel.download(it)
        }
    }
    if (confirmingRemoveDownload) {
        RemoveDownloadDialog(playlist.name, download, onDismiss = { confirmingRemoveDownload = false }) {
            confirmingRemoveDownload = false
            viewModel.removeDownload()
        }
    }
    if (renaming) {
        RenameDialog(playlist.name, onDismiss = { renaming = false }) {
            viewModel.rename(it)
            renaming = false
        }
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.delete_playlist_title)) },
            text = { Text(stringResource(R.string.delete_playlist_message, playlist.name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.action_delete), color = MuteifyColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
            containerColor = MuteifyColors.SurfaceHigh,
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val name = rememberTextFieldState(current)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_playlist)) },
        text = { MuteifyTextField(name, stringResource(R.string.playlist_name), Modifier.fillMaxWidth(), maxLength = 80) },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text.toString()) }, enabled = name.text.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

/** Overflow menu for the less frequent playlist actions. */
@Composable
private fun PlaylistMenu(pinned: Boolean, onPin: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options), tint = MuteifyColors.TextSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MuteifyColors.SurfaceHigh) {
            DropdownMenuItem(
                text = { Text(stringResource(if (pinned) R.string.unpin_from_library else R.string.pin_to_library)) },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null, tint = if (pinned) MuteifyColors.Lime else MuteifyColors.TextPrimary) },
                onClick = { open = false; onPin() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_rename)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                onClick = { open = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_playlist), color = MuteifyColors.Error) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MuteifyColors.Error) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

/** Search in a playlist: title, artist or album containing [query], accents and case ignored. */
private fun Track.matches(query: String): Boolean {
    val q = query.fold()
    return title.fold().contains(q) || artist.fold().contains(q) || album?.fold()?.contains(q) == true
}

private fun String.fold(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Diacritics, "").lowercase()

private val Diacritics = Regex("\\p{Mn}+")

