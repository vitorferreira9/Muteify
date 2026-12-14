package com.muteify.app.feature.playlists

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.core.common.songKey
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.textKey
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.radio.PlaylistSuggestions
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A list of YouTube Music songs being fetched, fetched, or that failed. */
sealed interface SongsState {
    data object Idle : SongsState
    data object Loading : SongsState
    data class Loaded(val songs: List<RemoteSong>) : SongsState
    data class Failed(val message: UiText) : SongsState
}

/**
 * The end of a playlist: a mix of songs like its own (another ten on each refresh) and a
 * search, both to add songs to it in one tap.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SimilarSongsViewModel(
    private val suggestions: PlaylistSuggestions,
    private val library: LibraryRepository,
    private val radio: MusicRadio,
    private val player: PlayerController,
    private val playlistId: Long,
) : ViewModel() {
    private val tracks: StateFlow<List<Track>?> = library.observePlaylistEntries(playlistId)
        .map { entries -> entries.map { it.track } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _mix = MutableStateFlow<SongsState>(SongsState.Idle)
    val mix: StateFlow<SongsState> = _mix.asStateFlow()

    /** A refresh under way: the songs shown stay until the new ones come, so the page keeps its place. */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Songs being added from here, by song key, until the playlist holds them. */
    private val adding = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Song keys ([PlaylistSuggestions.songKey]) to show as added: the playlist's songs and the
     * ones on their way. A song removed from the playlist gets its "+" back.
     */
    val added: StateFlow<Set<String>> = combine(tracks, adding) { tracks, adding ->
        tracks.orEmpty().mapTo(HashSet()) { songKey(it.title, it.artist) } + adding
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Songs the mix showed before: a refresh brings others while there are. */
    private val shown = HashSet<String>()
    private var loading: Job? = null

    val playback: StateFlow<PlaybackState> = player.state
    val source = PlaybackSource.similar(playlistId)

    val query = TextFieldState()

    val results: StateFlow<SongsState> = snapshotFlow { query.text.toString().trim() }
        .debounce(400)
        .distinctUntilChanged { a, b -> textKey(a) == textKey(b) }
        .transformLatest { q ->
            if (q.length < 2) {
                emit(SongsState.Idle)
                return@transformLatest
            }
            emit(SongsState.Loading)
            val songs = try {
                suggestions.search(q, currentTracks())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(SongsState.Failed(e.userMessage(SEARCH_ERROR)))
                return@transformLatest
            }
            emit(SongsState.Loaded(songs))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongsState.Idle)

    /** First load, once the section comes into view; later calls keep what is there. */
    fun start() {
        if (_mix.value == SongsState.Idle) refresh()
    }

    /** Another ten songs; ignored while some are on their way. Once all were seen, they may come back. */
    fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            if (_mix.value is SongsState.Loaded) _refreshing.value = true else _mix.value = SongsState.Loading
            try {
                loadMix()
            } finally {
                _refreshing.value = false
            }
        }
    }

    private suspend fun loadMix() {
        val songs = try {
            val tracks = currentTracks()
            suggestions.mix(tracks, shown).ifEmpty {
                if (shown.isEmpty()) emptyList() else {
                    shown.clear()
                    suggestions.mix(tracks, shown)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _mix.value = SongsState.Failed(e.userMessage(MIX_ERROR))
            return
        }
        songs.mapTo(shown) { PlaylistSuggestions.songKey(it) }
        _mix.value = SongsState.Loaded(songs)
    }

    fun clearQuery() = query.setTextAndPlaceCursorAtEnd("")

    fun add(song: RemoteSong) {
        val key = PlaylistSuggestions.songKey(song)
        if (key in added.value) return
        adding.update { it + key }
        viewModelScope.launch {
            try {
                library.addToPlaylist(playlistId, PlaylistSuggestions.toImported(song))
            } finally {
                adding.update { it - key }
            }
        }
    }

    /** Plays [songs] from [index]; each joins the library when its turn comes. */
    fun play(songs: List<RemoteSong>, index: Int) {
        player.play(radio.queueItems(songs), index, source)
    }

    fun queueItem(song: RemoteSong): QueueItem = radio.queueItem(song)

    private suspend fun currentTracks(): List<Track> = tracks.value ?: tracks.first { it != null }.orEmpty()

    private companion object {
        val SEARCH_ERROR = UiText.of(R.string.error_search)
        val MIX_ERROR = UiText.of(R.string.similar_songs_error)
    }
}
