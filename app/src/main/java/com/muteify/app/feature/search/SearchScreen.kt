package com.muteify.app.feature.search

import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CancellationException
import com.muteify.app.feature.common.AddToPlaylistDialog
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.data.youtube.YtMusicItem
import com.muteify.app.data.youtube.YouTubeMusicClient
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.importer.ImportException
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.feature.common.TrackMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.common.formatDuration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.foundation.layout.Box
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.common.songCount
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muteify.app.appViewModel
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.SectionHeader
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.navigation.BottomBarClearance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val tracks: List<Track> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
)

/** YouTube Music results for the current query. */
sealed interface RemoteResults {
    data object Idle : RemoteResults
    data object Loading : RemoteResults
    data class Loaded(val items: List<YtMusicItem>) : RemoteResults
    data class Failed(val message: String) : RemoteResults
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val library: LibraryRepository,
    private val youTubeMusic: YouTubeMusicClient,
    private val player: PlayerController,
) : ViewModel() {
    val query = TextFieldState()
    private val queryFlow = snapshotFlow { query.text.toString().trim() }

    /** Library search: songs and playlists already saved on the device. */
    val state: StateFlow<SearchUiState> = queryFlow
        .debounce(200)
        .flatMapLatest { q ->
            if (q.isBlank()) {
                flowOf(SearchUiState(query = q))
            } else {
                combine(library.searchTracks(q), library.searchPlaylists(q)) { tracks, playlists ->
                    SearchUiState(q, tracks, playlists)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    /** Songs on YouTube Music; searched once typing pauses. */
    val remote: StateFlow<RemoteResults> = queryFlow
        .debounce(450)
        .distinctUntilChanged()
        .transformLatest { q ->
            if (q.length < 2) {
                emit(RemoteResults.Idle)
                return@transformLatest
            }
            emit(RemoteResults.Loading)
            emit(
                try {
                    RemoteResults.Loaded(youTubeMusic.search(q, YouTubeMusicClient.SearchFilter.SONGS).take(MAX_REMOTE))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ImportException) {
                    RemoteResults.Failed(e.message ?: SEARCH_ERROR)
                } catch (e: Exception) {
                    RemoteResults.Failed(SEARCH_ERROR)
                },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemoteResults.Idle)

    val ownPlaylists: StateFlow<List<PlaylistSummary>> =
        library.observeLocalPlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playback: StateFlow<PlaybackState> = player.state

    private val _notice = MutableStateFlow<String?>(null)
    /** Short confirmation after adding a song, shown as a snackbar. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun noticeShown() {
        _notice.value = null
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { library.setFavorite(track.id, !track.isFavorite) }
    }

    fun playLocal(track: Track) {
        player.play(listOf(QueueItem(track.id, track.title, track.artist, track.artworkUrl, track.durationMs)), 0)
    }

    /** Plays a YouTube Music result; it joins the library so it can be played and favorited. */
    fun playRemote(item: YtMusicItem) {
        viewModelScope.launch { player.play(listOf(queueItemFor(item)), 0) }
    }

    /** A YouTube Music result as a queue entry, saved to the library first. */
    suspend fun queueItemFor(item: YtMusicItem): QueueItem {
        val track = item.toImported()
        val id = library.trackIdFor(track)
        return QueueItem(id, track.title, track.artist, track.artworkUrl, track.durationMs)
    }

    fun addTo(item: YtMusicItem, playlist: PlaylistSummary) {
        viewModelScope.launch {
            library.addToPlaylist(playlist.id, item.toImported())
            _notice.value = "Adicionada a ${playlist.name}"
        }
    }

    fun createAndAdd(name: String, item: YtMusicItem) {
        viewModelScope.launch {
            val id = library.createPlaylist(name)
            library.addToPlaylist(id, item.toImported())
            _notice.value = "Playlist \"$name\" criada"
        }
    }

    private fun YtMusicItem.toImported() = YouTubeImporter.toTrack(this, MusicProvider.YOUTUBE_MUSIC, album)

    private companion object {
        const val MAX_REMOTE = 20
        const val SEARCH_ERROR = "Não foi possível buscar no YouTube Music agora."
    }
}

@Composable
fun SearchScreen(onOpenPlaylist: (Long) -> Unit) {
    val viewModel = appViewModel { SearchViewModel(it.library, it.youTubeMusic, it.player) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val remote by viewModel.remote.collectAsStateWithLifecycle()
    val playlists by viewModel.ownPlaylists.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<YtMusicItem?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(notice) {
        notice?.let {
            snackbar.showSnackbar(it)
            viewModel.noticeShown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = BottomBarClearance,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(horizontal = Spacing.screen)) {
                    ScreenTitle("Buscar", subtitle = "Sua biblioteca e o YouTube Music")
                    MuteifyTextField(
                        state = viewModel.query,
                        placeholder = "O que você quer ouvir?",
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.lg),
                    )
                }
            }
            val searched = state.query.isNotBlank()
            val remoteEmpty = remote is RemoteResults.Loaded && (remote as RemoteResults.Loaded).items.isEmpty()
            if (searched && state.tracks.isEmpty() && state.playlists.isEmpty() && (remoteEmpty || remote is RemoteResults.Failed)) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "Nada encontrado",
                        message = (remote as? RemoteResults.Failed)?.message
                            ?: "Nenhuma música ou playlist corresponde a \"${state.query}\".",
                    )
                }
            }
            when (val r = remote) {
                RemoteResults.Loading -> item {
                    SectionHeader("No YouTube Music", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm))
                    Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MuteifyColors.Lime, strokeWidth = 3.dp)
                    }
                }
                is RemoteResults.Loaded -> if (r.items.isNotEmpty()) {
                    item { SectionHeader("No YouTube Music", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) }
                    items(r.items, key = { "yt-${it.videoId}" }) { item ->
                        TrackRow(
                            title = item.title,
                            subtitle = listOfNotNull(
                                item.artists.joinToString(", ").ifEmpty { null },
                                item.durationMs?.let(::formatDuration),
                            ).joinToString(" · "),
                            artworkSeed = item.artists.firstOrNull() ?: item.title,
                            artworkUrl = item.thumbnailUrl,
                            onClick = { viewModel.playRemote(item) },
                            highlighted = playback.current?.title == item.title && playback.current?.artworkUrl == item.thumbnailUrl,
                            modifier = Modifier.padding(horizontal = Spacing.md),
                        ) {
                            TrackMenu(queueItem = { viewModel.queueItemFor(item) }) { close ->
                                DropdownMenuItem(
                                    text = { Text("Adicionar à playlist") },
                                    leadingIcon = { Icon(Icons.Outlined.AddCircleOutline, null) },
                                    onClick = { close(); adding = item },
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
            if (state.playlists.isNotEmpty()) {
                item { SectionHeader("Suas playlists", Modifier.padding(horizontal = Spacing.screen)) }
                items(state.playlists, key = { "p-${it.id}" }) { playlist ->
                    TrackRow(
                        title = playlist.name,
                        subtitle = "Playlist · ${songCount(playlist.trackCount)}",
                        artworkSeed = playlistArtworkSeed(playlist.id),
                        artworkUrl = playlist.artworkUrl,
                        onClick = { onOpenPlaylist(playlist.id) },
                        modifier = Modifier.padding(horizontal = Spacing.md),
                    )
                }
            }
            if (state.tracks.isNotEmpty()) {
                item { SectionHeader("Na sua biblioteca", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) }
                items(state.tracks.take(MAX_LOCAL), key = { "t-${it.id}" }) { track ->
                    TrackListItem(
                        track,
                        viewModel::toggleFavorite,
                        Modifier.padding(horizontal = Spacing.md),
                        playing = playback.current?.trackId == track.id,
                        onClick = { viewModel.playLocal(track) },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    adding?.let { item ->
        AddToPlaylistDialog(
            trackTitle = item.title,
            playlists = playlists,
            onDismiss = { adding = null },
            onPick = {
                viewModel.addTo(item, it)
                adding = null
            },
            onCreate = {
                viewModel.createAndAdd(it, item)
                adding = null
            },
        )
    }
}

private const val MAX_LOCAL = 5
