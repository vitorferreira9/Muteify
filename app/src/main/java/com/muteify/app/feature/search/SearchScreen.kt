package com.muteify.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.flow.filter
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PlayingIndicator
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.data.youtube.YtArtistRef
import com.muteify.app.data.youtube.YtMusicItem
import com.muteify.app.feature.common.AddToPlaylistDialog
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.feature.common.TrackMenu
import com.muteify.app.navigation.BottomBarClearance

/** A tile of the empty search: its label and what it searches for. */
private data class Genre(val label: String, val query: String)

private val Genres = listOf(
    Genre("Sertanejo", "sertanejo"),
    Genre("Funk", "funk brasileiro"),
    Genre("MPB", "mpb"),
    Genre("Rap BR", "rap nacional"),
    Genre("Pagode", "pagode"),
    Genre("Rock", "rock"),
    Genre("Pop", "pop hits"),
    Genre("Forró", "forró"),
    Genre("Gospel", "gospel"),
    Genre("Eletrônica", "eletrônica"),
)

@Composable
fun SearchScreen(onOpenPlaylist: (Long) -> Unit, onOpenArtist: (browseId: String, name: String) -> Unit) {
    val viewModel = appViewModel { SearchViewModel(it.library, it.youTubeMusic, it.lyrics, it.preferences, it.player) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val remote by viewModel.remote.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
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
    val moreActions: @Composable (YtMusicItem) -> Unit = { item ->
        TrackMenu(queueItem = { viewModel.queueItemFor(item) }) { close ->
            DropdownMenuItem(
                text = { Text("Adicionar à playlist") },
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
                    ScreenTitle("Buscar")
                    MuteifyTextField(
                        state = viewModel.query,
                        placeholder = "Música, artista ou um trecho da letra",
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
                item { ListSectionHeader("Explorar") }
                items(Genres.withIndex().chunked(2), key = { "genre-${it.first().index}" }) { row ->
                    Row(
                        Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        row.forEach { (index, genre) ->
                            GenreTile(genre.label, index, Modifier.weight(1f), onClick = { viewModel.search(genre.query) })
                        }
                    }
                }
                return@LazyColumn
            }

            val loaded = remote as? RemoteResults.Loaded
            val lyricMatches = loaded?.lyricMatches.orEmpty()
            val remoteItems = loaded?.items.orEmpty()
            val nothing = state.tracks.isEmpty() && state.playlists.isEmpty() &&
                lyricMatches.isEmpty() && (remote is RemoteResults.Failed || (loaded != null && remoteItems.isEmpty()))
            if (nothing) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "Nada encontrado",
                        message = (remote as? RemoteResults.Failed)?.message
                            ?: "Nenhuma música ou playlist corresponde a \"${state.query}\".",
                    )
                }
                return@LazyColumn
            }

            // 1. Songs found by their lyrics, with the line that matched.
            if (lyricMatches.isNotEmpty()) {
                item { ListSectionHeader("Pela letra") }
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
            if (artist != null) {
                item { ListSectionHeader("Melhor resultado") }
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
            val top = remoteItems.firstOrNull()?.takeIf { artist == null && lyricMatches.isEmpty() && loaded?.checkingLyrics != true }
            if (top != null) {
                item { ListSectionHeader("Melhor resultado") }
                item {
                    TopResultCard(
                        top,
                        playing = playback.isRemote(top),
                        onClick = { viewModel.playRemote(top) },
                        modifier = Modifier.padding(horizontal = Spacing.screen),
                    )
                }
            }

            if (state.tracks.isNotEmpty()) {
                item { ListSectionHeader("Na sua biblioteca") }
                items(state.tracks.take(MAX_LOCAL), key = { "t-${it.id}" }) { track ->
                    TrackListItem(
                        track,
                        viewModel::toggleFavorite,
                        Modifier.padding(horizontal = Spacing.md),
                        playing = playback.isCurrent(PlaybackSource.SEARCH, track.id),
                        onClick = { viewModel.playLocal(track) },
                    )
                }
            }
            if (state.playlists.isNotEmpty()) {
                item { ListSectionHeader("Suas playlists") }
                items(state.playlists, key = { "p-${it.id}" }) { playlist ->
                    TrackRow(
                        title = playlist.name,
                        subtitle = metaLine("Playlist", songCount(playlist.trackCount)),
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
                    ListSectionHeader("No YouTube Music")
                    LoadingRow()
                }
                is RemoteResults.Loaded -> {
                    val rest = if (top != null) remoteItems.drop(1) else remoteItems
                    if (rest.isNotEmpty()) {
                        item {
                            ListSectionHeader(
                                when {
                                    top != null -> "Mais músicas"
                                    artist != null -> "Músicas"
                                    lyricMatches.isNotEmpty() -> "Outras versões e resultados"
                                    else -> "No YouTube Music"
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

private val YtMusicItem.subtitle: String get() = metaLine(artistLine, durationMs?.let(::formatDuration))

private val YtMusicItem.artworkSeed: String get() = artists.firstOrNull() ?: title

@Composable
private fun ClearButton(onClick: () -> Unit) {
    Icon(
        Icons.Outlined.Close,
        contentDescription = "Limpar busca",
        tint = MuteifyColors.TextSecondary,
        modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onClick),
    )
}

/** A YouTube Music result is the song playing when it was started from search with the same title and cover. */
private fun PlaybackState.isRemote(item: YtMusicItem): Boolean =
    isFrom(PlaybackSource.SEARCH) && current?.title == item.title && current?.artworkUrl == item.thumbnailUrl

@Composable
private fun RecentHeader(onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Buscas recentes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = onClear) { Text("Limpar", color = MuteifyColors.TextSecondary) }
    }
}

@Composable
private fun RecentRow(text: String, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = Spacing.screen, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.History, null, tint = MuteifyColors.TextTertiary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.md))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.Close, "Remover \"$text\"", tint = MuteifyColors.TextTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

/** Tells that a half-remembered line is enough. */
@Composable
private fun LyricsHint(modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MuteifyColors.Lime), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lyrics, null, tint = MuteifyColors.OnLime, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text("Lembra só de um trecho?", style = MaterialTheme.typography.titleSmall)
            Text(
                "Digite um pedaço da letra, como \"tudo o que move é sagrado\".",
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun GenreTile(label: String, index: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // By position, so neighbors never share a gradient.
    val (a, b) = MuteifyColors.ArtworkGradients[index % MuteifyColors.ArtworkGradients.size]
    Box(
        modifier
            .height(88.dp)
            .clip(Corners.Panel)
            .background(Brush.linearGradient(listOf(a, b)))
            .clickable(onClick = onClick)
            .padding(Spacing.md),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MuteifyColors.OnMedia)
    }
}

/** Big card for the first result: cover, title, artist and a round play button. */
@Composable
private fun TopResultCard(item: YtMusicItem, playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedArtwork(
            seed = item.artworkSeed,
            label = item.title,
            modifier = Modifier.size(88.dp),
            cornerRadius = 12.dp,
            showLabel = false,
            imageUrl = item.thumbnailUrl,
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (playing) MuteifyColors.Lime else MuteifyColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metaLine("Música", item.artistLine),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Spacing.md))
        if (playing) {
            PlayingIndicator()
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MuteifyColors.Lime), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, "Tocar ${item.title}", tint = MuteifyColors.OnLime, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** Best result when the query names an artist: round photo, name and "Artista". */
@Composable
private fun ArtistResultCard(artist: YtArtistRef, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedArtwork(
            seed = artist.name,
            label = artist.name,
            modifier = Modifier.size(88.dp),
            cornerRadius = 44.dp,
            showLabel = false,
            imageUrl = artist.thumbnailUrl,
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metaLine("Artista", artist.subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Abrir ${artist.name}", tint = MuteifyColors.TextSecondary)
    }
}

/** A song found by its lyrics: the usual row, then the line that matched. */
@Composable
private fun LyricResultRow(match: LyricResult, playing: Boolean, onClick: () -> Unit, more: @Composable () -> Unit) {
    val item = match.item
    Column(Modifier.padding(horizontal = Spacing.md).clip(Corners.Row).clickable(onClick = onClick)) {
        TrackRow(
            title = item.title,
            subtitle = item.subtitle,
            artworkSeed = item.artworkSeed,
            artworkUrl = item.thumbnailUrl,
            highlighted = playing,
        ) { more() }
        Row(
            Modifier.padding(start = Spacing.sm, end = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.FormatQuote, null, tint = MuteifyColors.Lime, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.xs))
            Text(
                match.line,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MuteifyColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CheckingLyrics() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(size = 18.dp)
        Spacer(Modifier.width(Spacing.md))
        Text("Conferindo as letras…", style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
    }
}

private const val MAX_LOCAL = 5
