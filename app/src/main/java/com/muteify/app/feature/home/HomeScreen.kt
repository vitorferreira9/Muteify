package com.muteify.app.feature.home

import com.muteify.app.data.charts.ChartCard
import com.muteify.app.data.charts.Chart
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.common.songCount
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.muteify.app.domain.model.MixSeed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyChip
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SectionHeader
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind
import com.muteify.app.navigation.LibraryTab

@Composable
fun HomeScreen(
    onOpenPlaylist: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLibrary: (tab: String) -> Unit,
    onImport: () -> Unit,
    onOpenCollection: (kind: String, id: Long, title: String) -> Unit,
) {
    val viewModel = appViewModel { HomeViewModel(it.library, it.preferences, it.charts, it.player, it.radio) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chartCards by viewModel.chartCards.collectAsStateWithLifecycle()
    val opening by viewModel.opening.collectAsStateWithLifecycle()
    val chartError by viewModel.chartError.collectAsStateWithLifecycle()
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    val openingMix by viewModel.openingMix.collectAsStateWithLifecycle()
    val mixError by viewModel.mixError.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item {
            Header(
                name = state.displayName,
                onOpenSearch = onOpenSearch,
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
        if (state.recentlyPlayed.isNotEmpty() && state.shows(HomeFilter.TRACKS)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    SectionHeader("Tocadas recentemente", Modifier.padding(horizontal = Spacing.screen))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Spacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    ) {
                        items(state.recentlyPlayed, key = { it.id }) { track ->
                            CoverCard(
                                seed = track.album ?: track.artist,
                                title = track.title,
                                subtitle = track.artist,
                                imageUrl = track.artworkUrl,
                                onClick = { viewModel.play(track) },
                                size = 124.dp,
                            )
                        }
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
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    SectionHeader(
                        "Playlists recentes",
                        Modifier.padding(horizontal = Spacing.screen),
                        actionLabel = "Ver todas",
                        onAction = { onOpenLibrary(LibraryTab.PLAYLISTS) },
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Spacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    ) {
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

@Composable
private fun Header(name: String, onOpenSearch: () -> Unit, onOpenFavorites: () -> Unit) {
    Row(
        Modifier.statusBarsPadding().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (name.isBlank()) "Olá!" else "Olá, $name",
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(Spacing.md))
        CircleIconButton(Icons.Outlined.Search, "Buscar", onOpenSearch)
        Spacer(Modifier.width(Spacing.sm))
        CircleIconButton(Icons.Outlined.FavoriteBorder, "Favoritos", onOpenFavorites)
    }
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
                    "${songCount(playlist.trackCount)} · ${playlist.sourceLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.Background.copy(alpha = 0.7f),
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
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(
            "Álbuns",
            Modifier.padding(horizontal = Spacing.screen),
            actionLabel = "Ver todos",
            onAction = { onOpenLibrary(LibraryTab.ALBUMS) },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            items(albums, key = { it.id }) { album ->
                CoverCard(
                    seed = album.title,
                    title = album.title,
                    subtitle = album.artist ?: "Vários artistas",
                    imageUrl = album.artworkUrl,
                    onClick = { onOpenCollection(CollectionKind.ALBUM, album.id, album.title) },
                )
            }
        }
    }
}

@Composable
private fun CoverCard(
    seed: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    size: Dp = 156.dp,
) {
    // No rounded clip on the column: its bottom corner cut the first letter of the subtitle.
    Column(
        Modifier.width(size).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        GeneratedArtwork(seed = seed, label = title, modifier = Modifier.size(size), imageUrl = imageUrl)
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
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader("Seus mixes", Modifier.padding(horizontal = Spacing.screen))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            items(mixes, key = { it.artistId }) { mix ->
                Box {
                    CoverCard(
                        seed = mix.artistName,
                        title = "Mix ${mix.artistName}",
                        subtitle = "${mix.artistName} e parecidos",
                        imageUrl = mix.artworkUrl,
                        onClick = { onOpen(mix) },
                    )
                    Text(
                        "MIX",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MuteifyColors.Background,
                        modifier = Modifier
                            .padding(Spacing.sm)
                            .background(MuteifyColors.Lime, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    if (opening == mix.artistId) {
                        Box(
                            Modifier.size(156.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MuteifyColors.Lime, strokeWidth = 3.dp)
                        }
                    }
                }
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.Error, modifier = Modifier.padding(horizontal = Spacing.screen))
        }
    }
}

@Composable
private fun ChartsRow(cards: List<ChartCard>, opening: String?, error: String?, onOpen: (Chart) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader("Em alta no Spotify", Modifier.padding(horizontal = Spacing.screen))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            items(cards, key = { it.chart.playlistId }) { card ->
                Box {
                    CoverCard(
                        seed = card.chart.title,
                        title = card.chart.title,
                        subtitle = card.chart.subtitle,
                        imageUrl = card.imageUrl,
                        onClick = { onOpen(card.chart) },
                    )
                    if (opening == card.chart.playlistId) {
                        Box(
                            Modifier.size(156.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MuteifyColors.Lime, strokeWidth = 3.dp)
                        }
                    }
                }
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.Error, modifier = Modifier.padding(horizontal = Spacing.screen))
        }
    }
}
