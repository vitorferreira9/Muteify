package com.muteify.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.data.repository.LibraryRepository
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
class CollectionViewModel(private val library: LibraryRepository, kind: String, id: Long) : ViewModel() {
    val tracks: StateFlow<List<Track>?> =
        (if (kind == CollectionKind.ARTIST) library.observeArtistTracks(id) else library.observeAlbumTracks(id))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { library.setFavorite(track.id, !track.isFavorite) }
    }
}
