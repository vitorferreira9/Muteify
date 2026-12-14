package com.muteify.app.feature.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.ShuffleMode
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.download.AudioQuality
import com.muteify.app.data.download.DownloadRepository
import com.muteify.app.data.download.PlaylistDownloadStatus
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.sync.PlaylistSyncService
import com.muteify.app.data.sync.SyncStatus
import com.muteify.app.domain.model.PlaylistEntry
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
    private val downloads: DownloadRepository,
    preferences: UserPreferencesRepository,
    private val playlistId: Long,
) : ViewModel() {
    /** The user's name, shown as the owner of their own playlists. */
    val ownerName: StateFlow<String> = preferences.preferences.map { it.displayName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val download: StateFlow<PlaylistDownloadStatus> =
        downloads.observePlaylist(playlistId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistDownloadStatus.NONE)

    /** Songs of the library on the device, to mark them in the list. */
    val downloaded: StateFlow<Set<Long>> =
        downloads.observeDownloaded().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun download(quality: AudioQuality) {
        viewModelScope.launch { downloads.keep(playlistId, quality) }
    }

    /** Also stops a download under way: the songs not fetched yet leave the queue. */
    fun removeDownload() {
        viewModelScope.launch { downloads.forget(playlistId) }
    }

    fun retryDownload() {
        val quality = download.value.quality ?: return
        download(quality)
    }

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

    /** Applies what the last check found changed at the source. */
    fun applySync() = sync.apply(playlistId)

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
            context = (state.value as? PlaylistDetailState.Ready)?.playlist?.name
                ?.let { PlaybackContext(PlaybackContext.Kind.PLAYLIST, it) },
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
        val shuffled = player.shuffleModeFor(PlaybackSource.playlist(playlistId)) != ShuffleMode.OFF
        play(entries, missing, if (shuffled) playable.random() else playable.first())
    }

    /** This playlist's shuffle mode: the queue's while it plays, else the one it was left with. */
    val shuffleMode: StateFlow<ShuffleMode> = combine(player.state, player.shuffleModes) { _, _ ->
        player.shuffleModeFor(PlaybackSource.playlist(playlistId))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), player.shuffleModeFor(PlaybackSource.playlist(playlistId)))

    fun cycleShuffle() = player.cycleShuffleFor(PlaybackSource.playlist(playlistId))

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
