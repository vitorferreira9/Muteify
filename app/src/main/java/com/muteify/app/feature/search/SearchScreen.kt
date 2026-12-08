package com.muteify.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.feature.common.AddToPlaylistDialog
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackMenu
import com.muteify.app.navigation.BottomBarClearance
import kotlinx.coroutines.flow.filter

@Composable
fun SearchScreen(
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenPodcast: (browseId: String, title: String) -> Unit,
) {
    val viewModel = appViewModel { SearchViewModel(it.library, it.catalog, it.lyrics, it.preferences, it.player) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val remote by viewModel.remote.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val playlists by viewModel.ownPlaylists.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<RemoteSong?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val explore = appViewModel { ExploreViewModel(it.explore, it.catalog) }
    val exploreState by explore.state.collectAsStateWithLifecycle()
    var pickingCountry by rememberSaveable { mutableStateOf(false) }
    val language = LocalConfiguration.current.locales[0].language
    LaunchedEffect(language) { explore.start(language) }
    LaunchedEffect(notice) {
        notice?.let {
            snackbar.showSnackbar(it.resolve(context))
            viewModel.noticeShown()
        }
    }
    // Leaves the field once the user moves on (plays, scrolls, presses Search). If it kept
    // focus, the keyboard would come back each time a sheet over this screen closed.
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.filter { it }.collect { focus.clearFocus() }
    }
    LaunchedEffect(playback.session) { focus.clearFocus() }
    val openPlaylist: (Long) -> Unit = { id ->
        focus.clearFocus()
        viewModel.remember()
        onOpenPlaylist(id)
    }
    val openPodcast: (RemotePodcast) -> Unit = { podcast ->
        focus.clearFocus()
        viewModel.remember()
        onOpenPodcast(podcast.browseId, podcast.title)
    }
    val moreActions: @Composable (RemoteSong) -> Unit = { item ->
        TrackMenu(queueItem = { viewModel.queueItemFor(item) }) { close ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_to_playlist)) },
                leadingIcon = { Icon(Icons.Outlined.AddCircleOutline, null) },
                onClick = { close(); adding = item },
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = BottomBarClearance,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(horizontal = Spacing.screen)) {
                    ScreenTitle(stringResource(R.string.nav_search))
                    MuteifyTextField(
                        state = viewModel.query,
                        placeholder = stringResource(R.string.search_hint),
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        onKeyboardAction = { focus.clearFocus() },
                        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md),
                        trailing = if (viewModel.query.text.isNotEmpty()) {
                            { ClearButton(viewModel::clear) }
                        } else {
                            null
                        },
                    )
                }
            }

            if (viewModel.query.text.isBlank()) {
                if (recent.isNotEmpty()) {
                    item { RecentHeader(onClear = viewModel::clearRecent) }
                    items(recent, key = { "recent-$it" }) { text ->
                        RecentRow(text, onClick = { viewModel.search(text) }, onRemove = { viewModel.removeRecent(text) })
                    }
                }
                item { LyricsHint(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md)) }
                exploreSection(
                    state = exploreState,
                    onSelectCountry = explore::selectCountry,
                    onPickCountry = { pickingCountry = true },
                    onRetry = explore::retry,
                    onOpenChart = { chart -> explore.open(chart, openPlaylist) },
                    onOpenArtist = { browseId, name ->
                        focus.clearFocus()
                        onOpenArtist(browseId, name)
                    },
                    onGenre = { viewModel.search(it.title) },
                    onOpenPodcast = { podcast ->
                        focus.clearFocus()
                        onOpenPodcast(podcast.browseId, podcast.title)
                    },
                )
                return@LazyColumn
            }

            val loaded = remote as? RemoteResults.Loaded
            val lyricMatches = loaded?.lyricMatches.orEmpty()
            val remoteItems = loaded?.items.orEmpty()
            val nothing = state.tracks.isEmpty() && state.played.isEmpty() && state.playlists.isEmpty() &&
                lyricMatches.isEmpty() && (remote is RemoteResults.Failed || (loaded != null && remoteItems.isEmpty()))
            if (nothing) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.search_nothing_found),
                        message = (remote as? RemoteResults.Failed)?.message?.asString()
                            ?: stringResource(R.string.search_no_match, state.query),
                    )
                }
                return@LazyColumn
            }

            // 1. Songs found by their lyrics, with the line that matched.
            if (lyricMatches.isNotEmpty()) {
                item { ListSectionHeader(stringResource(R.string.search_by_lyrics)) }
                items(lyricMatches, key = { "lyric-${it.item.videoId}" }) { match ->
                    LyricResultRow(
                        match,
                        playing = playback.isRemote(match.item),
                        onClick = { viewModel.playRemote(match.item) },
                        more = { moreActions(match.item) },
                    )
                }
            } else if (loaded?.checkingLyrics == true) {
                item { CheckingLyrics() }
            }

            // 2. The best YouTube Music result, unless the lyrics already answered: the artist the
            // query names, otherwise the first song.
            val artist = loaded?.artist
            val podcasts = loaded?.podcasts.orEmpty()
            val podcastFirst = loaded?.podcastFirst == true
            if (podcastFirst) {
                item(key = "podcasts") { PodcastCarousel(stringResource(R.string.label_podcasts), podcasts, openPodcast) }
            }
            if (artist != null) {
                item { ListSectionHeader(stringResource(R.string.search_top_result)) }
                item {
                    ArtistResultCard(
                        artist,
                        onClick = {
                            focus.clearFocus()
                            viewModel.remember()
                            onOpenArtist(artist.browseId, artist.name)
                        },
                        modifier = Modifier.padding(horizontal = Spacing.screen),
                    )
                }
            }
            val top = remoteItems.firstOrNull()?.takeIf { artist == null && lyricMatches.isEmpty() && !podcastFirst && loaded?.checkingLyrics != true }
            if (top != null) {
                item { ListSectionHeader(stringResource(R.string.search_top_result)) }
                item {
                    TopResultCard(
                        top,
                        playing = playback.isRemote(top),
                        onClick = { viewModel.playRemote(top) },
                        modifier = Modifier.padding(horizontal = Spacing.screen),
                    )
                }
            }

            // Podcast shows the query names, as a row of covers.
            if (podcasts.isNotEmpty() && !podcastFirst) {
                item(key = "podcasts") { PodcastCarousel(stringResource(R.string.label_podcasts), podcasts, openPodcast) }
            }

            // 3. Songs on the device: kept ones, then ones only played before.
            localTracks(R.string.in_your_library, "t", state.tracks, playback, viewModel::toggleFavorite, viewModel::playLocal)
            localTracks(R.string.search_played_before, "h", state.played, playback, viewModel::toggleFavorite, viewModel::playLocal)
            if (state.playlists.isNotEmpty()) {
                item { ListSectionHeader(stringResource(R.string.search_your_playlists)) }
                items(state.playlists, key = { "p-${it.id}" }) { playlist ->
                    TrackRow(
                        title = playlist.name,
                        subtitle = metaLine(stringResource(R.string.label_playlist), songCount(playlist.trackCount)),
                        artworkSeed = playlistArtworkSeed(playlist.id),
                        artworkUrl = playlist.artworkUrl,
                        onClick = { openPlaylist(playlist.id) },
                        highlighted = playback.isFrom(PlaybackSource.playlist(playlist.id)),
                        modifier = Modifier.padding(horizontal = Spacing.md),
                    )
                }
            }

            when (remote) {
                RemoteResults.Loading -> item {
                    ListSectionHeader(stringResource(R.string.search_on_ytm))
                    LoadingRow()
                }
                is RemoteResults.Loaded -> {
                    val rest = if (top != null) remoteItems.drop(1) else remoteItems
                    if (rest.isNotEmpty()) {
                        item {
                            ListSectionHeader(
                                when {
                                    top != null -> stringResource(R.string.search_more_songs)
                                    artist != null -> stringResource(R.string.label_songs)
                                    lyricMatches.isNotEmpty() -> stringResource(R.string.search_other_versions)
                                    else -> stringResource(R.string.search_on_ytm)
                                },
                            )
                        }
                        items(rest, key = { "yt-${it.videoId}" }) { item ->
                            TrackRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                artworkSeed = item.artworkSeed,
                                artworkUrl = item.thumbnailUrl,
                                onClick = { viewModel.playRemote(item) },
                                highlighted = playback.isRemote(item),
                                modifier = Modifier.padding(horizontal = Spacing.md),
                            ) { moreActions(item) }
                        }
                    }
                }
                else -> Unit
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    if (pickingCountry) {
        CountryPicker(
            current = exploreState.country,
            onPick = {
                pickingCountry = false
                explore.selectCountry(it)
            },
            onDismiss = { pickingCountry = false },
        )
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
