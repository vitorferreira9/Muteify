package com.muteify.app.feature.library

import com.muteify.app.feature.common.NewPlaylistDialog
import com.muteify.app.feature.common.NameDialog
import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import com.muteify.app.core.design.MuteifyColors
import androidx.compose.material3.Icon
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
    // Folder open in the playlists tab; a deleted folder closes itself.
    var openFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    val openFolder = state.folders.firstOrNull { it.id == openFolderId }?.takeIf { tab == LibraryTab.PLAYLISTS }
    BackHandler(enabled = openFolder != null) { openFolderId = null }
    val entries = remember(state.playlists, state.folders, openFolder?.id) {
        libraryEntries(state.playlists, state.folders, openFolder?.id)
    }
    var creatingFolder by rememberSaveable { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<PlaylistFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<PlaylistFolder?>(null) }
    var moving by remember { mutableStateOf<PlaylistSummary?>(null) }
    if (creatingFolder) {
        NameDialog("Nova pasta", "Nome da pasta", "Criar", onDismiss = { creatingFolder = false }) {
            creatingFolder = false
            viewModel.createFolder(it)
        }
    }
    renamingFolder?.let { folder ->
        NameDialog("Renomear pasta", "Nome da pasta", "Salvar", initial = folder.name, onDismiss = { renamingFolder = null }) {
            renamingFolder = null
            viewModel.renameFolder(folder, it)
        }
    }
    deletingFolder?.let { folder ->
        ConfirmDeleteFolderDialog(folder, onDismiss = { deletingFolder = null }) {
            deletingFolder = null
            viewModel.deleteFolder(folder)
        }
    }
    moving?.let { playlist ->
        MoveToFolderDialog(
            playlist,
            state.folders,
            onDismiss = { moving = null },
            onPick = { moving = null; viewModel.moveToFolder(playlist, it.id) },
            onCreate = { moving = null; viewModel.createFolder(it, playlist) },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            Row(
                Modifier.statusBarsPadding().padding(start = Spacing.screen, end = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScreenTitle("Biblioteca", Modifier.weight(1f))
                CreateMenu(onPlaylist = { creating = true }, onFolder = { creatingFolder = true })
            }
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
                val folder = openFolder
                if (folder == null) {
                    emptyIf(state.playlists.isEmpty() && state.folders.isEmpty()) {
                        EmptyState(
                            Icons.Outlined.LibraryAdd,
                            "Nenhuma playlist ainda",
                            "Importe uma lista de músicas para começar.",
                            actionLabel = "Importar",
                            onAction = onImport,
                        )
                    }
                } else {
                    item {
                        FolderHeader(
                            folder,
                            onBack = { openFolderId = null },
                            menu = {
                                FolderMenu(
                                    folder,
                                    onPin = { viewModel.setFolderPinned(folder, it) },
                                    onRename = { renamingFolder = folder },
                                    onDelete = { deletingFolder = folder },
                                )
                            },
                        )
                    }
                    emptyIf(folder.playlistCount == 0) {
                        EmptyState(
                            Icons.Outlined.Folder,
                            "Pasta vazia",
                            "Use o menu ⋮ de uma playlist e escolha \"Mover para pasta\".",
                        )
                    }
                }
                items(entries, key = { it.key }) { entry ->
                    when (entry) {
                        is LibraryEntry.Folder -> TrackRow(
                            title = entry.folder.name,
                            subtitle = folderCount(entry.folder.playlistCount),
                            artworkSeed = entry.folder.name,
                            onClick = { openFolderId = entry.folder.id },
                            pinned = entry.pinned,
                            artwork = { FolderArtwork() },
                            modifier = rowModifier,
                        ) {
                            FolderMenu(
                                entry.folder,
                                onPin = { viewModel.setFolderPinned(entry.folder, it) },
                                onRename = { renamingFolder = entry.folder },
                                onDelete = { deletingFolder = entry.folder },
                            )
                        }
                        is LibraryEntry.Playlist -> {
                            val p = entry.playlist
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
                                pinned = p.pinned,
                                modifier = rowModifier,
                            ) {
                                PlaylistRowMenu(
                                    p,
                                    onPin = { viewModel.setPinned(p, it) },
                                    onMove = { moving = p },
                                    onRemoveFromFolder = { viewModel.moveToFolder(p, null) },
                                )
                            }
                        }
                    }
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

private val LibraryEntry.key: String
    get() = when (this) {
        is LibraryEntry.Folder -> "folder-${folder.id}"
        is LibraryEntry.Playlist -> "playlist-${playlist.id}"
    }

/** Title row of an open folder: back arrow, name, count and its menu. */
@Composable
private fun FolderHeader(folder: PlaylistFolder, onBack: () -> Unit, menu: @Composable () -> Unit) {
    Row(
        Modifier.padding(start = Spacing.xs, end = Spacing.md, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar")
        }
        Column(Modifier.weight(1f)) {
            Text(folder.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(folderCount(folder.playlistCount), style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
        menu()
    }
}

private fun LazyListScope.emptyIf(condition: Boolean, content: @Composable () -> Unit) {
    if (condition) item { content() }
}
