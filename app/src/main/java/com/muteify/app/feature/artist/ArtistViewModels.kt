package com.muteify.app.feature.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteAlbumPage
import com.muteify.app.domain.catalog.RemoteArtistPage
import com.muteify.app.domain.catalog.RemoteSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A page read from YouTube Music: loading, shown, or the reason it could not be. */
sealed interface RemotePage<out T> {
    data object Loading : RemotePage<Nothing>
    data class Loaded<T>(val page: T) : RemotePage<T>
    data class Failed(val message: UiText) : RemotePage<Nothing>
}

private const val EXPANDED_SONGS = 10

private val LOAD_ERROR = UiText.of(R.string.error_ytm_open)

/** Runs [load] and reports it as a [RemotePage], retried by calling again. */
internal suspend fun <T> loadPage(target: MutableStateFlow<RemotePage<T>>, load: suspend () -> T) {
    target.value = RemotePage.Loading
    target.value = runCatchingCancellable { load() }.fold(
        onSuccess = { RemotePage.Loaded(it) },
        onFailure = { RemotePage.Failed(it.userMessage(LOAD_ERROR)) },
    )
}

/**
 * An artist's YouTube Music page. Songs stay out of the library until they play, like the
 * popular songs of a library artist.
 */
class ArtistViewModel(
    private val client: MusicCatalog,
    private val radio: MusicRadio,
    private val player: PlayerController,
    /** Where its queues come from, see [PlaybackSource]. */
    val source: String,
    /** The page's id, looked up when the link that opened it had none. */
    private val browseId: suspend () -> String,
) : ViewModel() {
    private val _page = MutableStateFlow<RemotePage<RemoteArtistPage>>(RemotePage.Loading)
    val page: StateFlow<RemotePage<RemoteArtistPage>> = _page.asStateFlow()

    /** More top songs once "Ver mais" asked for them; null until then. */
    private val _allSongs = MutableStateFlow<List<RemoteSong>?>(null)
    val allSongs: StateFlow<List<RemoteSong>?> = _allSongs.asStateFlow()

    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    private val _mixLoading = MutableStateFlow(false)
    val mixLoading: StateFlow<Boolean> = _mixLoading.asStateFlow()

    val playback = player.state
    private val mixSource = "$source:mix"

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { loadPage(_page) { client.artist(browseId()) } }
    }

    /** The songs shown: the full list once loaded, otherwise the page's top five. */
    fun songs(): List<RemoteSong> =
        _allSongs.value ?: (_page.value as? RemotePage.Loaded)?.page?.topSongs.orEmpty()

    fun showMore() {
        val id = (_page.value as? RemotePage.Loaded)?.page?.topSongsBrowseId ?: return
        if (_loadingMore.value) return
        _loadingMore.value = true
        viewModelScope.launch {
            try {
                val more = client.playlistSongs(id)
                val top = (_page.value as? RemotePage.Loaded)?.page?.topSongs.orEmpty()
                // The playlist repeats the top five first; keep the page's order and add the next
                // ones. Ten, as Spotify shows: the full list would bury the albums below.
                _allSongs.value = (top + more).distinctBy { it.videoId }.take(EXPANDED_SONGS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // "Ver mais" stays; the five songs already shown keep working.
            } finally {
                _loadingMore.value = false
            }
        }
    }

    fun play(index: Int) {
        val songs = songs()
        val name = (_page.value as? RemotePage.Loaded)?.page?.name
        val context = name?.let { PlaybackContext(PlaybackContext.Kind.ARTIST, it) }
        if (songs.isNotEmpty()) player.play(radio.queueItems(songs), index, source, context)
    }

    fun queueItem(item: RemoteSong): QueueItem = radio.queueItem(item)

    /** The top song and then its YouTube Music radio. */
    fun playMix() {
        val top = songs().firstOrNull() ?: return
        if (_mixLoading.value) return
        _mixLoading.value = true
        viewModelScope.launch {
            try {
                val first = queueItem(top)
                val rest = radio.related(top.videoId).map { it.copy(suggested = false) }.filter { it.videoId != top.videoId }
                player.play(listOf(first) + rest, 0, mixSource)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                play(0)
            } finally {
                _mixLoading.value = false
            }
        }
    }
}

/** An album, single or EP on YouTube Music. */
class AlbumViewModel(
    private val client: MusicCatalog,
    private val radio: MusicRadio,
    private val player: PlayerController,
    /** Where its queues come from, see [PlaybackSource]. */
    val source: String,
    /** The page's id, looked up when the link that opened it had none. */
    private val browseId: suspend () -> String,
) : ViewModel() {
    private val _page = MutableStateFlow<RemotePage<RemoteAlbumPage>>(RemotePage.Loading)
    val page: StateFlow<RemotePage<RemoteAlbumPage>> = _page.asStateFlow()

    val playback = player.state

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { loadPage(_page) { client.album(browseId()) } }
    }

    fun play(index: Int) {
        val album = (_page.value as? RemotePage.Loaded)?.page ?: return
        if (album.tracks.isEmpty()) return
        player.play(radio.queueItems(album.tracks), index, source, PlaybackContext(PlaybackContext.Kind.ALBUM, album.title))
    }

    fun queueItem(item: RemoteSong): QueueItem = radio.queueItem(item)
}
