package com.muteify.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalTime
import com.muteify.app.appContainer
import com.muteify.app.appViewModel
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.design.PlayingIndicator
import com.muteify.app.core.common.VARIOUS_ARTISTS
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.ProfileAvatar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyChip
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SectionHeader
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.data.charts.Chart
import com.muteify.app.data.charts.ChartCard
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.MixSeed
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind
import com.muteify.app.navigation.LibraryTab

@Composable
fun HomeScreen(
    onOpenPlaylist: (Long) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLibrary: (tab: String) -> Unit,
    onImport: () -> Unit,
    onOpenCollection: (kind: String, id: Long, title: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel = appViewModel { HomeViewModel(it.library, it.preferences, it.charts, it.player, it.radio) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chartCards by viewModel.chartCards.collectAsStateWithLifecycle()
    val opening by viewModel.opening.collectAsStateWithLifecycle()
    val chartError by viewModel.chartError.collectAsStateWithLifecycle()
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    val openingMix by viewModel.openingMix.collectAsStateWithLifecycle()
    val mixError by viewModel.mixError.collectAsStateWithLifecycle()
    val topPlaylists by viewModel.topPlaylists.collectAsStateWithLifecycle()
    val playback by appContainer().player.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item {
            Header(
                name = state.displayName,
                onOpenProfile = onOpenSettings,
                onOpenFavorites = onOpenFavorites,
            )
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.screen),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(HomeFilter.entries) { filter ->
                    MuteifyChip(filter.label, selected = filter == state.filter, onClick = { viewModel.setFilter(filter) })
                }
            }
        }
        if (topPlaylists.size >= 2 && state.shows(HomeFilter.PLAYLISTS)) {
            item {
                TopPlaylistsGrid(
                    topPlaylists,
                    playingId = topPlaylists.firstOrNull { playback.isFrom(PlaybackSource.playlist(it.id)) }?.id,
                    onOpen = onOpenPlaylist,
                )
            }
        }
        if (state.recentlyPlayed.isNotEmpty() && state.shows(HomeFilter.TRACKS)) {
            item {
                Carousel("Tocadas recentemente") {
                    items(state.recentlyPlayed, key = { it.id }) { track ->
                        CoverCard(
                            seed = track.album ?: track.artist,
                            title = track.title,
                            subtitle = track.artist,
                            imageUrl = track.artworkUrl,
                            onClick = { viewModel.play(track) },
                            size = SmallCover,
                        )
                    }
                }
            }
        }
        if (mixes.isNotEmpty() && state.shows(HomeFilter.PLAYLISTS)) {
            item { MixesRow(mixes, openingMix, mixError, onOpen = viewModel::playMix) }
        }
        if (state.filter == HomeFilter.ALL || state.filter == HomeFilter.PLAYLISTS) {
            item {
                ChartsRow(chartCards, opening, chartError, onOpen = { viewModel.openChart(it, onOpenPlaylist) })
            }
        }
        if (state.isLibraryEmpty) {
            item {
                EmptyState(
                    icon = Icons.Outlined.LibraryAdd,
                    title = "Sua biblioteca está vazia",
                    message = "Cole o link de uma playlist do Spotify, YouTube ou YouTube Music para trazê-la ao Muteify.",
                    actionLabel = "Importar músicas",
                    onAction = onImport,
                )
            }
            return@LazyColumn
        }
        val featured = state.playlists.firstOrNull()
        if (featured != null && state.shows(HomeFilter.PLAYLISTS)) {
            item { FeaturedCard(featured, onClick = { onOpenPlaylist(featured.id) }) }
        }
        if (state.playlists.isNotEmpty() && state.shows(HomeFilter.PLAYLISTS)) {
            item {
                Carousel("Playlists recentes", actionLabel = "Ver todas", onAction = { onOpenLibrary(LibraryTab.PLAYLISTS) }) {
                    items(state.playlists, key = { it.id }) { playlist ->
                        CoverCard(
                            seed = playlistArtworkSeed(playlist.id),
                            title = playlist.name,
                            subtitle = songCount(playlist.trackCount),
                            imageUrl = playlist.artworkUrl,
                            onClick = { onOpenPlaylist(playlist.id) },
                        )
                    }
                }
            }
        }
        if (state.albums.isNotEmpty() && state.shows(HomeFilter.ALBUMS)) {
            item { AlbumsRow(state.albums, onOpenLibrary, onOpenCollection) }
        }
        if (state.recentTracks.isNotEmpty() && state.shows(HomeFilter.TRACKS)) {
            item {
                SectionHeader("Adicionadas recentemente", Modifier.padding(horizontal = Spacing.screen))
            }
            items(state.recentTracks, key = { "track-${it.id}" }) { track ->
                TrackRow(
                    title = track.title,
                    subtitle = track.artist,
                    artworkSeed = track.album ?: track.artist,
                    artworkUrl = track.artworkUrl,
                    modifier = Modifier.padding(horizontal = Spacing.md),
                )
            }
        }
    }
}

/** Two columns of compact tiles: cover on the left, name beside it. Even count only, so no hole is left. */
@Composable
private fun TopPlaylistsGrid(playlists: List<PlaylistSummary>, playingId: Long?, onOpen: (Long) -> Unit) {
    Column(
        Modifier.padding(horizontal = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        playlists.take(playlists.size / 2 * 2).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                pair.forEach { playlist ->
                    PlaylistTile(
                        playlist,
                        playing = playlist.id == playingId,
                        onClick = { onOpen(playlist.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistTile(playlist: PlaylistSummary, playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(TileHeight)
            .clip(Corners.Small)
            .background(MuteifyColors.SurfaceHigh)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedArtwork(
            seed = playlistArtworkSeed(playlist.id),
            label = playlist.name,
            modifier = Modifier.size(TileHeight),
            cornerRadius = 0.dp,
            showLabel = false,
            imageUrl = playlist.artworkUrl,
        )
        Text(
            playlist.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (playing) MuteifyColors.Lime else MuteifyColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm),
        )
        if (playing) PlayingIndicator(Modifier.padding(end = Spacing.sm))
    }
}

private val TileHeight = 56.dp

/** Avatar (opens Ajustes), a greeting for the time of day, and the favorites heart. */
@Composable
private fun Header(name: String, onOpenProfile: () -> Unit, onOpenFavorites: () -> Unit) {
    Row(
        Modifier.statusBarsPadding().padding(start = Spacing.screen, end = Spacing.sm, top = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(name, onClick = onOpenProfile)
        Spacer(Modifier.width(Spacing.md))
        Text(
            greeting(name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onOpenFavorites) {
            Icon(Icons.Outlined.FavoriteBorder, "Favoritos", tint = MuteifyColors.TextPrimary)
        }
    }
}

/** "Bom dia, Vitor" / "Boa tarde" / "Boa noite", by the phone's clock. */
private fun greeting(name: String): String {
    val hour = LocalTime.now().hour
    val part = when (hour) {
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }
    return if (name.isBlank()) part else "$part, ${name.trim().substringBefore(' ')}"
}

@Composable
private fun FeaturedCard(playlist: PlaylistSummary, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text("Da sua biblioteca", style = MaterialTheme.typography.titleLarge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MuteifyColors.Lavender)
                .clickable(onClick = onClick)
                .padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MuteifyColors.Background,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    metaLine(songCount(playlist.trackCount), playlist.sourceLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.Background.copy(alpha = 0.7f), // dark text on the lavender card
                )
            }
            GeneratedArtwork(
                seed = playlistArtworkSeed(playlist.id),
                label = playlist.name,
                modifier = Modifier.size(104.dp),
                imageUrl = playlist.artworkUrl,
            )
        }
    }
}

@Composable
private fun AlbumsRow(
    albums: List<AlbumSummary>,
    onOpenLibrary: (String) -> Unit,
    onOpenCollection: (String, Long, String) -> Unit,
) {
    Carousel("Álbuns", actionLabel = "Ver todos", onAction = { onOpenLibrary(LibraryTab.ALBUMS) }) {
        items(albums, key = { it.id }) { album ->
            CoverCard(
                seed = album.title,
                title = album.title,
                subtitle = album.artist ?: VARIOUS_ARTISTS,
                imageUrl = album.artworkUrl,
                onClick = { onOpenCollection(CollectionKind.ALBUM, album.id, album.title) },
            )
        }
    }
}

private val LargeCover = 156.dp
private val SmallCover = 124.dp

/** A titled, horizontally scrolling row of [CoverCard]s, with an optional error under it. */
@Composable
private fun Carousel(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    error: String? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(title, Modifier.padding(horizontal = Spacing.screen), actionLabel, onAction)
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            content = content,
        )
        error?.let { ErrorText(it, Modifier.padding(horizontal = Spacing.screen)) }
    }
}

/**
 * Cover with a title and subtitle under it. [badge] labels the cover's corner ("MIX");
 * [loading] darkens it under a spinner while it opens.
 */
@Composable
private fun CoverCard(
    seed: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    size: Dp = LargeCover,
    badge: String? = null,
    loading: Boolean = false,
) {
    // No rounded clip on the column: its bottom corner cut the first letter of the subtitle.
    Column(
        Modifier.width(size).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box {
            GeneratedArtwork(seed = seed, label = title, modifier = Modifier.size(size), imageUrl = imageUrl)
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.Background,
                    modifier = Modifier
                        .padding(Spacing.sm)
                        .background(MuteifyColors.Lime, Corners.Badge)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (loading) {
                Box(
                    Modifier.size(size).clip(Corners.Cover).background(MuteifyColors.Scrim),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingSpinner()
                }
            }
        }
        Spacer(Modifier.size(Spacing.xs))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MuteifyColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Mix <artist>" cards: each plays the artist's most played song and then its radio. */
@Composable
private fun MixesRow(mixes: List<MixSeed>, opening: Long?, error: String?, onOpen: (MixSeed) -> Unit) {
    Carousel("Seus mixes", error = error) {
        items(mixes, key = { it.artistId }) { mix ->
            CoverCard(
                seed = mix.artistName,
                title = "Mix ${mix.artistName}",
                subtitle = "${mix.artistName} e parecidos",
                imageUrl = mix.artworkUrl,
                onClick = { onOpen(mix) },
                badge = "MIX",
                loading = opening == mix.artistId,
            )
        }
    }
}

@Composable
private fun ChartsRow(cards: List<ChartCard>, opening: String?, error: String?, onOpen: (Chart) -> Unit) {
    Carousel("Em alta no Spotify", error = error) {
        items(cards, key = { it.chart.playlistId }) { card ->
            CoverCard(
                seed = card.chart.title,
                title = card.chart.title,
                subtitle = card.chart.subtitle,
                imageUrl = card.imageUrl,
                onClick = { onOpen(card.chart) },
                loading = opening == card.chart.playlistId,
            )
        }
    }
}
