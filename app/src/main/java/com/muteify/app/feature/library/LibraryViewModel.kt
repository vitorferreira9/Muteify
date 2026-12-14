package com.muteify.app.feature.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.repository.mainArtist
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import com.muteify.app.navigation.CollectionKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val loading: Boolean = true,
    val playlists: List<PlaylistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val folders: List<PlaylistFolder> = emptyList(),
)

class LibraryViewModel(
    private val library: LibraryRepository,
    player: PlayerController,
    /** Drops what pointed at a deleted playlist outside the library, such as its shortcut. */
    private val onPlaylistDeleted: (Long) -> Unit = {},
) : ViewModel() {
    val playback: StateFlow<PlaybackState> = player.state

    val state: StateFlow<LibraryUiState> = combine(
        library.observePlaylists(),
        library.observeAlbums(),
        library.observeFavorites(),
        library.observeFolders(),
    ) { playlists, albums, favorites, folders ->
        LibraryUiState(false, playlists, albums, favorites, folders)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun setPinned(playlist: PlaylistSummary, pinned: Boolean) {
        viewModelScope.launch { library.setPlaylistPinned(playlist.id, pinned) }
    }

    fun renamePlaylist(playlist: PlaylistSummary, name: String) {
        if (name.isNotBlank()) viewModelScope.launch { library.renamePlaylist(playlist.id, name) }
    }

    fun deletePlaylist(playlist: PlaylistSummary) {
        viewModelScope.launch { library.deletePlaylist(playlist.id) }
        onPlaylistDeleted(playlist.id)
    }

    fun setFolderPinned(folder: PlaylistFolder, pinned: Boolean) {
        viewModelScope.launch { library.setFolderPinned(folder.id, pinned) }
    }

    /** Moves [playlist] into [folderId], or back to the top level when null. */
    fun moveToFolder(playlist: PlaylistSummary, folderId: Long?) {
        viewModelScope.launch { library.moveToFolder(playlist.id, folderId) }
    }

    /** Creates a folder; with [playlist], moves it into the new folder. */
    fun createFolder(name: String, playlist: PlaylistSummary? = null) {
        viewModelScope.launch {
            val id = library.createFolder(name)
            if (playlist != null) library.moveToFolder(playlist.id, id)
        }
    }

    fun renameFolder(folder: PlaylistFolder, name: String) {
        if (name.isNotBlank()) viewModelScope.launch { library.renameFolder(folder.id, name) }
    }

    fun deleteFolder(folder: PlaylistFolder) {
        viewModelScope.launch { library.deleteFolder(folder.id) }
    }

    /** Creates an empty playlist of the user's own and hands its id to [onCreated]. */
    fun createPlaylist(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(library.createPlaylist(name)) }
    }
}

/** Tracks of one artist or album. */
/** Popular songs of an artist on YouTube Music, for its page. */
sealed interface PopularSongs {
    data object Loading : PopularSongs
    data class Loaded(val songs: List<QueueItem>) : PopularSongs
    data object Failed : PopularSongs
}

class CollectionViewModel(
    private val library: LibraryRepository,
    private val player: PlayerController,
    private val radio: MusicRadio,
    private val kind: String,
    id: Long,
    private val title: String,
) : ViewModel() {
    val tracks: StateFlow<List<Track>?> =
        (if (kind == CollectionKind.ARTIST) library.observeArtistTracks(id) else library.observeAlbumTracks(id))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playback = player.state

    /** Queue sources of this page's two lists, so each marks only its own playing song. */
    val source = PlaybackSource.collection(kind, id)
    val popularSource = PlaybackSource.popular(id)
    private val mixSource = PlaybackSource.mix(id)

    /** The name to search and show: the first of "BK, FYE & Nansy". */
    val artistName: String = mainArtist(title)

    private val _popular = MutableStateFlow<PopularSongs>(PopularSongs.Loading)
    val popular: StateFlow<PopularSongs> = _popular.asStateFlow()

    private val _mixLoading = MutableStateFlow(false)
    val mixLoading: StateFlow<Boolean> = _mixLoading.asStateFlow()

    /** Why the last mix could not be played; null while there is nothing to report. */
    private val _mixError = MutableStateFlow<UiText?>(null)
    val mixError: StateFlow<UiText?> = _mixError.asStateFlow()

    init {
        if (kind == CollectionKind.ARTIST) {
            viewModelScope.launch {
                _popular.value = runCatchingCancellable { radio.popular(artistName) }
                    .fold(onSuccess = { PopularSongs.Loaded(it) }, onFailure = { PopularSongs.Failed })
            }
        }
    }

    /** Plays the page's library songs from [index]. */
    fun play(index: Int) {
        val list = tracks.value ?: return
        val context = if (kind == CollectionKind.ARTIST) {
            PlaybackContext(PlaybackContext.Kind.ARTIST, artistName)
        } else {
            PlaybackContext(PlaybackContext.Kind.ALBUM, title)
        }
        player.play(list.map { it.toQueueItem() }, index, source, context)
    }

    /** Plays the popular songs from [index]; each joins the library only when it plays. */
    fun playPopular(index: Int) {
        val songs = (_popular.value as? PopularSongs.Loaded)?.songs ?: return
        player.play(songs, index, popularSource, PlaybackContext(PlaybackContext.Kind.ARTIST, artistName))
    }

    /** The artist's mix: a library song of theirs (or their top song) and its radio. */
    fun playMix() {
        if (_mixLoading.value) return
        _mixLoading.value = true
        _mixError.value = null
        val failed = UiText.of(R.string.error_mix, artistName)
        viewModelScope.launch {
            try {
                val own = tracks.value?.firstOrNull()?.toQueueItem()
                val queue = when {
                    own != null -> radio.mix(own)
                    else -> (_popular.value as? PopularSongs.Loaded)?.songs?.firstOrNull()
                        ?.let { top ->
                            val video = top.videoId ?: return@let listOf(top)
                            listOf(top) + radio.related(video).map { it.copy(suggested = false) }.filter { it.videoId != video }
                        }
                        .orEmpty()
                }
                if (queue.isNotEmpty()) player.play(queue, 0, mixSource) else _mixError.value = failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "mix of $artistName failed", e)
                _mixError.value = e.userMessage(failed)
            } finally {
                _mixLoading.value = false
            }
        }
    }
}

private const val TAG = "MuteifyCollection"
