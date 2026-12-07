package com.muteify.app.feature.playlists

import com.muteify.app.feature.common.rememberReorderState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.runtime.remember
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Box
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.common.songCount
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import com.muteify.app.data.sync.PlaylistSyncService
import com.muteify.app.data.sync.SyncStatus
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.matching.MatchingService
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.itemsIndexed
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.PlaylistEntry
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.navigation.BottomBarClearance
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PlaylistDetailState {
    data object Loading : PlaylistDetailState
    data object Missing : PlaylistDetailState
    data class Ready(
        val playlist: PlaylistSummary,
        val entries: List<PlaylistEntry>,
        val match: MatchProgress,
        val missing: Set<Long>,
    ) : PlaylistDetailState
}

class PlaylistDetailViewModel(
    private val library: LibraryRepository,
    private val matching: MatchingService,
    private val player: PlayerController,
    private val sync: PlaylistSyncService,
    private val playlistId: Long,
) : ViewModel() {
    val syncStatus: StateFlow<SyncStatus?> =
        sync.observe(playlistId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<PlaylistDetailState> = combine(
        library.observePlaylist(playlistId),
        library.observePlaylistEntries(playlistId),
        matching.observeProgress(playlistId),
        matching.observeMissing(playlistId),
        matching.active,
    ) { playlist, entries, progress, missing, active ->
        if (playlist == null) {
            PlaylistDetailState.Missing
        } else {
            val match = MatchProgress(progress.total, progress.resolved, progress.matched, playlistId in active)
            PlaylistDetailState.Ready(playlist, entries, match, missing)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistDetailState.Loading)

    init {
        // Resumes matching that an earlier session left unfinished; a no-op when all are resolved.
        matching.matchPlaylist(playlistId)
        sync.syncIfStale(playlistId)
        // Brings covers of playlists made before the mosaic up to date; no-op for imported ones.
        viewModelScope.launch { library.refreshOwnCover(playlistId) }
    }

    fun refresh() = sync.sync(playlistId)

    val playback: StateFlow<PlaybackState> = player.state

    fun retryMissing() = matching.matchPlaylist(playlistId, retryMisses = true)

    /** Queues the whole playlist from [index]; tracks known to be missing are left out. */
    fun play(entries: List<PlaylistEntry>, missing: Set<Long>, index: Int) {
        val start = entries.getOrNull(index) ?: return
        val playable = entries.filter { it.track.id !in missing || it === start }
        player.play(
            playable.map { it.track.toQueueItem() },
            playable.indexOf(start),
            source = PlaybackSource.playlist(playlistId),
        )
    }

    /** Pauses or resumes when this playlist is the queue; otherwise starts it (anywhere, if shuffling). */
    fun playOrPause(entries: List<PlaylistEntry>, missing: Set<Long>) {
        if (player.state.value.isFrom(PlaybackSource.playlist(playlistId))) {
            player.toggle()
            return
        }
        val playable = entries.indices.filter { entries[it].track.id !in missing }
        if (playable.isEmpty()) return
        play(entries, missing, if (player.state.value.shuffle) playable.random() else playable.first())
    }

    fun toggleShuffle() = player.toggleShuffle()

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { library.setFavorite(track.id, !track.isFavorite) }
    }

    fun remove(index: Int) {
        viewModelScope.launch { library.removeFromPlaylist(playlistId, index) }
    }

    fun move(from: Int, to: Int) {
        viewModelScope.launch { library.moveInPlaylist(playlistId, from, to) }
    }

    fun setPinned(pinned: Boolean) {
        viewModelScope.launch { library.setPlaylistPinned(playlistId, pinned) }
    }

    fun rename(name: String) {
        if (name.isNotBlank()) viewModelScope.launch { library.renamePlaylist(playlistId, name) }
    }

    /** The screen leaves on its own once the playlist flow reports it missing. */
    fun delete() {
        viewModelScope.launch { library.deletePlaylist(playlistId) }
    }
}

@Composable
fun PlaylistDetailScreen(playlistId: Long, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "playlist-$playlistId") {
        PlaylistDetailViewModel(it.library, it.matching, it.player, it.playlistSync, playlistId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val ready = when (val s = state) {
        PlaylistDetailState.Loading -> return FullScreenMessage("Carregando…")
        PlaylistDetailState.Missing -> {
            LaunchedEffect(Unit) { onBack() }
            return
        }
        is PlaylistDetailState.Ready -> s
    }
    val playlist = ready.playlist

    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState, ready.entries, keyOf = { it.position }) { from, to -> viewModel.move(from, to) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            val duration = if (playlist.totalDurationMs > 0) " · ${formatDuration(playlist.totalDurationMs)}" else ""
            CollectionHeader(
                title = playlist.name,
                eyebrow = "Playlist · ${playlist.sourceLabel}",
                meta = "${songCount(playlist.trackCount)}$duration",
                artworkSeed = playlistArtworkSeed(playlist.id),
                artworkUrl = playlist.artworkUrl,
                onBack = onBack,
            )
        }
        item {
            Column(
                Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                PlaylistActions(
                    playingThis = playback.isFrom(PlaybackSource.playlist(playlist.id)),
                    isPlaying = playback.isPlaying,
                    shuffle = playback.shuffle,
                    canPlay = ready.match.matched > 0,
                    onPlay = { viewModel.playOrPause(ready.entries, ready.missing) },
                    onShuffle = viewModel::toggleShuffle,
                ) {
                    if (!playlist.isLocal) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Outlined.Refresh, "Atualizar com o ${playlist.sourceLabel}", tint = MuteifyColors.TextSecondary)
                        }
                    }
                    PlaylistMenu(
                        pinned = playlist.pinned,
                        onPin = { viewModel.setPinned(!playlist.pinned) },
                        onRename = { renaming = true },
                        onDelete = { confirmingDelete = true },
                    )
                }
                if (!playlist.isLocal) SyncStatusLine(syncStatus, playlist.sourceLabel)
                // Progress matters only while searching, or when something was not found.
                if (ready.match.running || ready.match.missing > 0) {
                    MatchStatusRow(ready.match, onRetry = viewModel::retryMissing)
                }
            }
        }
        itemsIndexed(reorder.shown, key = { _, entry -> entry.position }) { i, entry ->
            TrackListItem(
                entry.track,
                viewModel::toggleFavorite,
                Modifier
                    .padding(horizontal = Spacing.md)
                    .then(if (playlist.isLocal) reorder.itemModifier(this, entry.position) else Modifier),
                index = i + 1,
                unavailable = entry.track.id in ready.missing,
                playing = playback.isCurrent(PlaybackSource.playlist(playlist.id), entry.track.id),
                onClick = { viewModel.play(reorder.shown, ready.missing, i) },
                moreActions = { close ->
                    if (playlist.isLocal) {
                        DropdownMenuItem(
                            text = { Text("Remover da playlist", color = MuteifyColors.Error) },
                            leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, null, tint = MuteifyColors.Error) },
                            onClick = { close(); viewModel.remove(i) },
                        )
                    }
                },
            )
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
            title = { Text("Excluir playlist?") },
            text = { Text("\"${playlist.name}\" será removida deste aparelho. As músicas continuam na biblioteca.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete()
                }) { Text("Excluir", color = MuteifyColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("Cancelar") } },
            containerColor = MuteifyColors.SurfaceHigh,
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val name = rememberTextFieldState(current)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renomear playlist") },
        text = { MuteifyTextField(name, "Nome da playlist", Modifier.fillMaxWidth(), maxLength = 80) },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text.toString()) }, enabled = name.text.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

/** Overflow menu for the less frequent playlist actions. */
@Composable
private fun PlaylistMenu(pinned: Boolean, onPin: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, "Mais opções", tint = MuteifyColors.TextSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MuteifyColors.SurfaceHigh) {
            DropdownMenuItem(
                text = { Text(if (pinned) "Desafixar da biblioteca" else "Fixar na biblioteca") },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null, tint = if (pinned) MuteifyColors.Lime else MuteifyColors.TextPrimary) },
                onClick = { open = false; onPin() },
            )
            DropdownMenuItem(
                text = { Text("Renomear") },
                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                onClick = { open = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text("Excluir playlist", color = MuteifyColors.Error) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MuteifyColors.Error) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}
