package com.muteify.app.feature.library

import com.muteify.app.feature.common.NewPlaylistDialog
import com.muteify.app.core.design.MuteifyColors
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Add
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.common.VARIOUS_ARTISTS
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.MuteifyChip
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.appContainer
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind
import com.muteify.app.navigation.LibraryTab

private val tabs = listOf(
    LibraryTab.PLAYLISTS to "Playlists",
    LibraryTab.ALBUMS to "Álbuns",
    LibraryTab.ARTISTS to "Artistas",
    LibraryTab.FAVORITES to "Favoritos",
)

@Composable
fun LibraryScreen(
    initialTab: String,
    onOpenPlaylist: (Long) -> Unit,
    onOpenCollection: (kind: String, id: Long, title: String) -> Unit,
    onImport: () -> Unit,
) {
    val viewModel = appViewModel { LibraryViewModel(it.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by appContainer().player.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val rowModifier = Modifier.padding(horizontal = Spacing.md)
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        NewPlaylistDialog(onDismiss = { creating = false }) { name ->
            creating = false
            viewModel.createPlaylist(name, onOpenPlaylist)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            ScreenTitle("Biblioteca", Modifier.statusBarsPadding().padding(horizontal = Spacing.screen))
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.screen),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.padding(bottom = Spacing.md),
            ) {
                items(tabs) { (id, label) -> MuteifyChip(label, selected = tab == id, onClick = { tab = id }) }
            }
        }
        if (state.loading) return@LazyColumn
        when (tab) {
            LibraryTab.PLAYLISTS -> {
                item {
                    TrackRow(
                        title = "Criar playlist",
                        subtitle = "Monte a sua com músicas do YouTube Music",
                        artworkSeed = "nova",
                        onClick = { creating = true },
                        modifier = rowModifier,
                    ) {
                        Icon(Icons.Outlined.Add, null, tint = MuteifyColors.Lime)
                    }
                }
                emptyIf(state.playlists.isEmpty()) {
                    EmptyState(
                        Icons.Outlined.LibraryAdd,
                        "Nenhuma playlist ainda",
                        "Importe uma lista de músicas para começar.",
                        actionLabel = "Importar",
                        onAction = onImport,
                    )
                }
                items(state.playlists, key = { it.id }) { p ->
                    TrackRow(
                        title = p.name,
                        subtitle = metaLine(
                            p.sourceLabel,
                            songCount(p.trackCount),
                            p.totalDurationMs.takeIf { it > 0 }?.let(::formatDuration),
                        ),
                        artworkSeed = playlistArtworkSeed(p.id),
                        artworkUrl = p.artworkUrl,
                        onClick = { onOpenPlaylist(p.id) },
                        highlighted = playback.isFrom(PlaybackSource.playlist(p.id)),
                        modifier = rowModifier,
                    )
                }
            }
            LibraryTab.ALBUMS -> {
                emptyIf(state.albums.isEmpty()) {
                    EmptyState(Icons.Outlined.Album, "Nenhum álbum", "Álbuns aparecem quando as músicas importadas trazem essa informação.")
                }
                items(state.albums, key = { it.id }) { a ->
                    TrackRow(
                        title = a.title,
                        subtitle = metaLine(a.artist ?: VARIOUS_ARTISTS, songCount(a.trackCount)),
                        artworkSeed = a.title,
                        artworkUrl = a.artworkUrl,
                        onClick = { onOpenCollection(CollectionKind.ALBUM, a.id, a.title) },
                        highlighted = playback.isFrom(PlaybackSource.collection(CollectionKind.ALBUM, a.id)),
                        modifier = rowModifier,
                    )
                }
            }
            LibraryTab.ARTISTS -> {
                emptyIf(state.artists.isEmpty()) {
                    EmptyState(Icons.Outlined.Person, "Nenhum artista", "Artistas aparecem conforme você importa músicas.")
                }
                items(state.artists, key = { it.id }) { a ->
                    TrackRow(
                        title = a.name,
                        subtitle = songCount(a.trackCount),
                        artworkSeed = a.name,
                        onClick = { onOpenCollection(CollectionKind.ARTIST, a.id, a.name) },
                        highlighted = playback.isFrom(PlaybackSource.collection(CollectionKind.ARTIST, a.id)),
                        modifier = rowModifier,
                    )
                }
            }
            LibraryTab.FAVORITES -> {
                emptyIf(state.favorites.isEmpty()) {
                    EmptyState(Icons.Outlined.FavoriteBorder, "Sem favoritos", "Toque no coração de uma música para salvá-la aqui.")
                }
                items(state.favorites, key = { it.id }) { track ->
                    TrackListItem(track, viewModel::toggleFavorite, rowModifier)
                }
            }
        }
    }
}

private fun LazyListScope.emptyIf(condition: Boolean, content: @Composable () -> Unit) {
    if (condition) item { content() }
}
