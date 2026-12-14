package com.muteify.app.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.MoreVert
import com.muteify.app.feature.playlists.PlaylistOptions
import com.muteify.app.navigation.AppShortcuts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatTotalDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.common.variousArtists
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.MuteifyChip
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.feature.common.NameDialog
import com.muteify.app.feature.common.NewPlaylistDialog
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind
import com.muteify.app.navigation.LibraryTab

private val tabs = listOf(
    LibraryTab.PLAYLISTS to R.string.label_playlists,
    LibraryTab.ALBUMS to R.string.label_albums,
)

/** Seed of the Liked songs cover, kept in one language so its colors never change. */
private const val LIKED_SEED = "Músicas curtidas"

@Composable
fun LibraryScreen(
    initialTab: String,
    onOpenPlaylist: (Long) -> Unit,
    onOpenCollection: (kind: String, id: Long, title: String) -> Unit,
    onImport: () -> Unit,
) {
    val viewModel = appViewModel { c -> LibraryViewModel(c.library, c.player) { id -> AppShortcuts.removePlaylist(c.context, id) } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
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
    // Liked songs open like a folder from the playlists tab, not from a chip of their own.
    BackHandler(enabled = tab == LibraryTab.FAVORITES) { tab = LibraryTab.PLAYLISTS }
    val entries = remember(state.playlists, state.folders, openFolder?.id) {
        libraryEntries(state.playlists, state.folders, openFolder?.id)
    }
    var creatingFolder by rememberSaveable { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<PlaylistFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<PlaylistFolder?>(null) }
    var moving by remember { mutableStateOf<PlaylistSummary?>(null) }
    // Playlist whose options sheet is open: touch and hold its row, or tap its "⋮".
    var optionsFor by remember { mutableStateOf<PlaylistSummary?>(null) }
    optionsFor?.let { playlist ->
        PlaylistOptions(
            playlist,
            onDismiss = { optionsFor = null },
            onRename = { viewModel.renamePlaylist(playlist, it) },
            onPin = { viewModel.setPinned(playlist, it) },
            onDelete = { viewModel.deletePlaylist(playlist) },
            onMove = { moving = playlist },
            onRemoveFromFolder = { viewModel.moveToFolder(playlist, null) },
        )
    }
    val folderMenu: @Composable (PlaylistFolder) -> Unit = { folder ->
        FolderMenu(
            folder,
            onPin = { viewModel.setFolderPinned(folder, it) },
            onRename = { renamingFolder = folder },
            onDelete = { deletingFolder = folder },
        )
    }
    if (creatingFolder) {
        NameDialog(stringResource(R.string.new_folder), stringResource(R.string.folder_name), stringResource(R.string.action_create), onDismiss = { creatingFolder = false }) {
            creatingFolder = false
            viewModel.createFolder(it)
        }
    }
    renamingFolder?.let { folder ->
        NameDialog(stringResource(R.string.rename_folder), stringResource(R.string.folder_name), stringResource(R.string.action_save), initial = folder.name, onDismiss = { renamingFolder = null }) {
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
                ScreenTitle(stringResource(R.string.nav_library), Modifier.weight(1f))
                CreateMenu(onPlaylist = { creating = true }, onFolder = { creatingFolder = true })
            }
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.screen),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.padding(bottom = Spacing.md),
            ) {
                items(tabs) { (id, label) ->
                    val selected = tab == id || (id == LibraryTab.PLAYLISTS && tab == LibraryTab.FAVORITES)
                    MuteifyChip(stringResource(label), selected = selected, onClick = { tab = id })
                }
            }
        }
        if (state.loading) return@LazyColumn
        when (tab) {
            LibraryTab.PLAYLISTS -> {
                val folder = openFolder
                if (folder == null) {
                    item(key = "liked") {
                        TrackRow(
                            title = stringResource(R.string.liked_songs),
                            subtitle = metaLine(stringResource(R.string.label_playlist), songCount(state.favorites.size)),
                            artworkSeed = LIKED_SEED,
                            onClick = { tab = LibraryTab.FAVORITES },
                            pinned = true,
                            artwork = { LikedSongsArtwork() },
                            modifier = rowModifier,
                        )
                    }
                    emptyIf(state.playlists.isEmpty() && state.folders.isEmpty()) {
                        EmptyState(
                            Icons.Outlined.LibraryAdd,
                            stringResource(R.string.library_empty_title),
                            stringResource(R.string.library_empty_message),
                            actionLabel = stringResource(R.string.action_import),
                            onAction = onImport,
                        )
                    }
                } else {
                    item {
                        SubpageHeader(
                            folder.name,
                            folderCount(folder.playlistCount),
                            onBack = { openFolderId = null },
                            menu = { folderMenu(folder) },
                        )
                    }
                    emptyIf(folder.playlistCount == 0) {
                        EmptyState(
                            Icons.Outlined.Folder,
                            stringResource(R.string.folder_empty_title),
                            stringResource(R.string.folder_empty_message),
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
                        ) { folderMenu(entry.folder) }
                        is LibraryEntry.Playlist -> {
                            val p = entry.playlist
                            TrackRow(
                                title = p.name,
                                subtitle = metaLine(
                                    p.sourceLabel,
                                    songCount(p.trackCount),
                                    formatTotalDuration(p.totalDurationMs).takeIf { p.totalDurationMs > 0 },
                                ),
                                artworkSeed = playlistArtworkSeed(p.id),
                                artworkUrl = p.artworkUrl,
                                onClick = { onOpenPlaylist(p.id) },
                                onLongClick = { optionsFor = p },
                                highlighted = playback.isFrom(PlaybackSource.playlist(p.id)),
                                pinned = p.pinned,
                                modifier = rowModifier,
                            ) {
                                IconButton(onClick = { optionsFor = p }) {
                                    Icon(Icons.Filled.MoreVert, stringResource(R.string.playlist_options, p.name), tint = MuteifyColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
            LibraryTab.ALBUMS -> {
                emptyIf(state.albums.isEmpty()) {
                    EmptyState(Icons.Outlined.Album, stringResource(R.string.albums_empty_title), stringResource(R.string.albums_empty_message))
                }
                items(state.albums, key = { it.id }) { a ->
                    TrackRow(
                        title = a.title,
                        subtitle = metaLine(a.artist ?: variousArtists(), songCount(a.trackCount)),
                        artworkSeed = a.title,
                        artworkUrl = a.artworkUrl,
                        onClick = { onOpenCollection(CollectionKind.ALBUM, a.id, a.title) },
                        highlighted = playback.isFrom(PlaybackSource.collection(CollectionKind.ALBUM, a.id)),
                        modifier = rowModifier,
                    )
                }
            }
            LibraryTab.FAVORITES -> {
                item {
                    SubpageHeader(
                        stringResource(R.string.liked_songs),
                        songCount(state.favorites.size),
                        onBack = { tab = LibraryTab.PLAYLISTS },
                    )
                }
                emptyIf(state.favorites.isEmpty()) {
                    EmptyState(Icons.Outlined.FavoriteBorder, stringResource(R.string.favorites_empty_title), stringResource(R.string.favorites_empty_message))
                }
                items(state.favorites, key = { it.id }) { track ->
                    TrackListItem(track, rowModifier)
                }
            }
        }
    }
}

/** Title row of an open folder or the liked songs: back arrow, name, count and an optional menu. */
@Composable
private fun SubpageHeader(title: String, subtitle: String, onBack: () -> Unit, menu: @Composable () -> Unit = {}) {
    Row(
        Modifier.padding(start = Spacing.xs, end = Spacing.md, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
        menu()
    }
}

private fun LazyListScope.emptyIf(condition: Boolean, content: @Composable () -> Unit) {
    if (condition) item { content() }
}
