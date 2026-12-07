package com.muteify.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.repository.mainArtist
import com.muteify.app.data.youtube.YouTubeRadio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.ArtistSummary
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import com.muteify.app.navigation.CollectionKind
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val loading: Boolean = true,
    val playlists: List<PlaylistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val favorites: List<Track> = emptyList(),
)

class LibraryViewModel(private val library: LibraryRepository) : ViewModel() {
    val state: StateFlow<LibraryUiState> = combine(
        library.observePlaylists(),
        library.observeAlbums(),
        library.observeArtists(),
        library.observeFavorites(),
    ) { playlists, albums, artists, favorites ->
        LibraryUiState(false, playlists, albums, artists, favorites)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    /** Creates an empty playlist of the user's own and hands its id to [onCreated]. */
    fun createPlaylist(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(library.createPlaylist(name)) }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { library.setFavorite(track.id, !track.isFavorite) }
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
    private val radio: YouTubeRadio,
    private val kind: String,
    id: Long,
    title: String,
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

    init {
        if (kind == CollectionKind.ARTIST) {
            viewModelScope.launch {
                _popular.value = try {
                    PopularSongs.Loaded(radio.popular(artistName))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    PopularSongs.Failed
                }
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { library.setFavorite(track.id, !track.isFavorite) }
    }

    /** Plays the page's library songs from [index]. */
    fun play(index: Int) {
        val list = tracks.value ?: return
        player.play(list.map { it.toQueueItem() }, index, source)
    }

    /** Plays the popular songs from [index]; each joins the library only when it plays. */
    fun playPopular(index: Int) {
        val songs = (_popular.value as? PopularSongs.Loaded)?.songs ?: return
        player.play(songs, index, popularSource)
    }

    /** The artist's mix: a library song of theirs (or their top song) and its radio. */
    fun playMix() {
        if (_mixLoading.value) return
        _mixLoading.value = true
        viewModelScope.launch {
            try {
                val own = tracks.value?.firstOrNull()?.toQueueItem()
                val queue = when {
                    own != null -> radio.mix(own)
                    else -> (_popular.value as? PopularSongs.Loaded)?.songs?.firstOrNull()
                        ?.let { top -> listOf(top) + radio.related(top.videoId!!).map { it.copy(suggested = false) }.filter { it.videoId != top.videoId } }
                        .orEmpty()
                }
                if (queue.isNotEmpty()) player.play(queue, 0, mixSource)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The mix button simply does nothing; the page stays usable.
            } finally {
                _mixLoading.value = false
            }
        }
    }
}
