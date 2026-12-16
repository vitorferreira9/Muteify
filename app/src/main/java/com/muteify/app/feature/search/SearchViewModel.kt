package com.muteify.app.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.cleanTitle
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.textKey
import com.muteify.app.core.common.titleKey
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.lyrics.LyricsRepository
import com.muteify.app.data.lyrics.findLyric
import com.muteify.app.data.lyrics.looksLikeLyrics
import com.muteify.app.data.lyrics.lyricSnippet
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.versions.SongVersions
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteArtist
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class SearchUiState(
    val query: String = "",
    /** Favorited or in a playlist. */
    val tracks: List<Track> = emptyList(),
    /** Played before (from search, a mix…) but not kept. */
    val played: List<Track> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
)

/** A YouTube Music song whose lyrics hold the typed snippet, with the line that does. */
data class LyricResult(val item: RemoteSong, val line: String)

/** YouTube Music results for the current query. */
sealed interface RemoteResults {
    data object Idle : RemoteResults
    data object Loading : RemoteResults

    /**
     * [lyricMatches] are songs whose lyrics confirm the snippet, best first; [items] the other
     * results. [checkingLyrics] while LRCLIB is still being asked.
     */
    data class Loaded(
        val items: List<RemoteSong>,
        val lyricMatches: List<LyricResult> = emptyList(),
        val checkingLyrics: Boolean = false,
        /** The artist the query names, shown as the best result and opening their page. */
        val artist: RemoteArtist? = null,
        /** Podcast shows the query names, as a row below the best result. */
        val podcasts: List<RemotePodcast> = emptyList(),
        /** The query names the first show ("flow podcast"): its row leads, before any song. */
        val podcastFirst: Boolean = false,
    ) : RemoteResults

    data class Failed(val message: UiText) : RemoteResults
}

/** What users uploaded for the query, while "Explore alternative versions" is on. */
sealed interface Alternatives {
    data object Off : Alternatives
    data object Loading : Alternatives
    data class Loaded(val items: List<RemoteSong>) : Alternatives
    data class Failed(val message: UiText) : Alternatives
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val library: LibraryRepository,
    private val catalog: MusicCatalog,
    private val lyrics: LyricsRepository,
    private val preferences: UserPreferencesRepository,
    private val player: PlayerController,
    private val versions: SongVersions,
    private val radio: MusicRadio,
) : ViewModel() {
    val query = TextFieldState()
    private val queryFlow = snapshotFlow { query.text.toString().trim() }

    /** Library search: songs and playlists already saved on the device. */
    val state: StateFlow<SearchUiState> = queryFlow
        .debounce(150)
        .distinctUntilChanged()
        .flatMapLatest { q ->
            if (q.isBlank()) {
                flowOf(SearchUiState(query = q))
            } else {
                combine(
                    library.searchSavedTracks(q),
                    library.searchPlayedTracks(q),
                    library.searchPlaylists(q),
                ) { tracks, played, playlists ->
                    SearchUiState(q, tracks, played, playlists)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    /**
     * YouTube Music, searched once typing pauses; a newer query cancels the older one. A query
     * that reads like a line of a song is searched as lyrics: YouTube Music finds candidates
     * by the words, then LRCLIB's lyrics of the first few confirm which one has the line.
     */
    val remote: StateFlow<RemoteResults> = queryFlow
        // Keys, so "Djavan" and "djavan " do not search twice.
        .debounce(400)
        .distinctUntilChanged { a, b -> textKey(a) == textKey(b) }
        .transformLatest { q ->
            if (q.length < 2) {
                emit(RemoteResults.Idle)
                return@transformLatest
            }
            emit(RemoteResults.Loading)
            val lyricQuery = looksLikeLyrics(q)
            var artist: RemoteArtist? = null
            var podcasts: List<RemotePodcast> = emptyList()
            val items = try {
                coroutineScope {
                    // A line of a song never names an artist or a show; skip those searches for one.
                    val artistSearch = if (lyricQuery) null else async { artistNamed(q) }
                    val podcastSearch = if (lyricQuery) null else async { podcastsNamed(q) }
                    val songs = catalog.search(if (lyricQuery) lyricSnippet(q) else q, SearchKind.SONGS).take(MAX_REMOTE)
                    artist = artistSearch?.await()
                    podcasts = podcastSearch?.await().orEmpty()
                    songs
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(RemoteResults.Failed(e.userMessage(SEARCH_ERROR)))
                return@transformLatest
            }
            if (!lyricQuery || items.isEmpty()) {
                emit(RemoteResults.Loaded(items, artist = artist, podcasts = podcasts, podcastFirst = namesShow(q, podcasts)))
                return@transformLatest
            }
            // Show the plain results right away, then move the confirmed ones up.
            emit(RemoteResults.Loaded(items, checkingLyrics = true))
            val matches = lyricMatches(q, items)
            val matchedIds = matches.mapTo(HashSet()) { it.item.videoId }
            // Other versions of a confirmed song stay in the list below.
            emit(RemoteResults.Loaded(items.filterNot { it.videoId in matchedIds }, matches))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemoteResults.Idle)

    /**
     * The first [LYRIC_CANDIDATES] results checked in parallel. One entry per song: covers and
     * live takes of a confirmed song collapse into the first studio version YouTube Music lists.
     */
    private suspend fun lyricMatches(snippet: String, items: List<RemoteSong>): List<LyricResult> = coroutineScope {
        val hits = items.take(LYRIC_CANDIDATES).map { item ->
            async {
                val lines = withTimeoutOrNull(LYRIC_TIMEOUT_MS) {
                    lyrics.linesFor(item.title, item.artistLine, item.durationMs)
                }.orEmpty()
                findLyric(lines, snippet)?.let { hit -> songKey(item) to hit }
            }
        }.awaitAll().filterNotNull()
        hits.sortedByDescending { it.second.coverage }
            .distinctBy { it.first }
            .map { (key, hit) ->
                val versions = items.filter { songKey(it) == key }
                LyricResult(versions.firstOrNull { cleanTitle(it.title) == it.title } ?: versions.first(), hit.line)
            }
    }

    /**
     * The first artist YouTube Music finds, when the query is (the start of) their name:
     * "jorge verc" finds Jorge Vercillo, while "mpb" names no one. Failures just leave it out.
     */
    private suspend fun artistNamed(query: String): RemoteArtist? {
        val key = textKey(query)
        val found = runCatchingCancellable { catalog.searchArtists(query) }.getOrNull() ?: return null
        return found.take(ARTIST_CANDIDATES).firstOrNull { artist ->
            val name = textKey(artist.name)
            name.isNotEmpty() && ((key.length >= 3 && name.startsWith(key)) || key.startsWith(name))
        }
    }

    /** Podcast shows for [query]; failures just leave the row out. */
    private suspend fun podcastsNamed(query: String): List<RemotePodcast> =
        runCatchingCancellable { catalog.searchPodcasts(query) }.getOrNull().orEmpty().take(MAX_PODCASTS)

    /** Whether [query] is (most of) the first show's title, as "flow podcast" is of "FLOW PODCAST". */
    private fun namesShow(query: String, podcasts: List<RemotePodcast>): Boolean {
        val key = textKey(query)
        val title = podcasts.firstOrNull()?.title?.let(::textKey) ?: return false
        return key.length >= 3 && title.isNotEmpty() && (title.startsWith(key) || key.startsWith(title))
    }

    /** "Amor de Índio" and "Amor De Índio (Ao Vivo)" are the same song. */
    private fun songKey(item: RemoteSong) = titleKey(item.title)

    /** Key of the query whose alternative versions are open; typing another goes back to its results. */
    private val exploring = MutableStateFlow<String?>(null)

    val alternatives: StateFlow<Alternatives> =
        combine(queryFlow, exploring) { q, key -> q.takeIf { key != null && textKey(q) == key } }
            .distinctUntilChanged { a, b -> a?.let(::textKey) == b?.let(::textKey) }
            .transformLatest { q ->
                if (q == null) {
                    emit(Alternatives.Off)
                    return@transformLatest
                }
                emit(Alternatives.Loading)
                emit(
                    runCatchingCancellable { versions.uploads(q) }.fold(
                        onSuccess = { Alternatives.Loaded(it) },
                        onFailure = { Alternatives.Failed(it.userMessage(SEARCH_ERROR)) },
                    ),
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Alternatives.Off)

    fun toggleAlternatives() {
        exploring.value = if (alternatives.value == Alternatives.Off) textKey(query.text.toString()) else null
    }

    /** An upload as the version it is, never merged with a library song of the same name. */
    fun alternativeItem(item: RemoteSong): QueueItem = radio.queueItem(item, exactVersion = true)

    fun playAlternative(item: RemoteSong) {
        remember()
        player.play(listOf(alternativeItem(item)), 0, PlaybackSource.SEARCH)
    }

    val recentSearches: StateFlow<List<String>> =
        preferences.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playback: StateFlow<PlaybackState> = player.state

    /** Fills the field, from a recent search or a genre tile. */
    fun search(text: String) {
        query.setTextAndPlaceCursorAtEnd(text)
    }

    fun clear() {
        query.setTextAndPlaceCursorAtEnd("")
    }

    fun removeRecent(text: String) {
        viewModelScope.launch { preferences.removeRecentSearch(text) }
    }

    fun clearRecent() {
        viewModelScope.launch { preferences.clearRecentSearches() }
    }

    /** Remembers the query once it led somewhere: a song played or a playlist opened. */
    fun remember() {
        val q = query.text.toString().trim()
        if (q.isNotEmpty()) viewModelScope.launch { preferences.addRecentSearch(q) }
    }

    fun playLocal(track: Track) {
        remember()
        player.play(listOf(track.toQueueItem()), 0, PlaybackSource.SEARCH)
    }

    /** Plays a YouTube Music result; it joins the library so it can be played and favorited. */
    fun playRemote(item: RemoteSong) {
        remember()
        viewModelScope.launch { player.play(listOf(queueItemFor(item)), 0, PlaybackSource.SEARCH) }
    }

    /** A YouTube Music result as a queue entry, saved to the library first. */
    suspend fun queueItemFor(item: RemoteSong): QueueItem {
        val track = item.toImported()
        val id = library.trackIdFor(track)
        return QueueItem(id, track.title, track.artist, track.artworkUrl, track.durationMs)
    }

    private fun RemoteSong.toImported() = YouTubeImporter.toTrack(this, MusicProvider.YOUTUBE_MUSIC, album)

    private companion object {
        const val MAX_REMOTE = 20
        const val MAX_PODCASTS = 10
        /** Artists checked against the query: a misspelled name can put the right one second. */
        const val ARTIST_CANDIDATES = 3
        /** How many results have their lyrics checked: the right song is nearly always in the top few. */
        const val LYRIC_CANDIDATES = 6
        const val LYRIC_TIMEOUT_MS = 4_000L
        val SEARCH_ERROR = UiText.of(R.string.error_search)
    }
}
