package com.muteify.app.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.muteify.app.core.common.countOf
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.feature.common.NameDialog
import com.muteify.app.feature.common.PickRow

/** A row of the playlists tab: a folder or a playlist. */
sealed interface LibraryEntry {
    val pinned: Boolean

    /** Stable list key, unique across folders and playlists. */
    val key: String

    data class Folder(val folder: PlaylistFolder) : LibraryEntry {
        override val pinned get() = folder.pinned
        override val key get() = "folder-${folder.id}"
    }

    data class Playlist(val playlist: PlaylistSummary) : LibraryEntry {
        override val pinned get() = playlist.pinned
        override val key get() = "playlist-${playlist.id}"
    }
}

/**
 * What the playlists tab lists inside [folderId] (null: the top level). Pinned rows come
 * first, then folders, then playlists, each group keeping the given order (latest first).
 */
fun libraryEntries(playlists: List<PlaylistSummary>, folders: List<PlaylistFolder>, folderId: Long?): List<LibraryEntry> {
    val folderRows = if (folderId == null) folders.map(LibraryEntry::Folder) else emptyList()
    // A playlist whose folder is gone shows at the top level.
    val folderIds = folders.mapTo(HashSet()) { it.id }
    val playlistRows = playlists
        .filter { (it.folderId?.takeIf(folderIds::contains)) == folderId }
        .map(LibraryEntry::Playlist)
    val all = folderRows + playlistRows
    return all.filter { it.pinned } + all.filterNot { it.pinned }
}

/** Folder icon in place of a cover, the size of a list row's artwork. */
@Composable
fun FolderArtwork() {
    Box(
        Modifier.size(52.dp).clip(MaterialTheme.shapes.small).background(MuteifyColors.SurfaceHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Folder, null, tint = MuteifyColors.TextSecondary, modifier = Modifier.size(26.dp))
    }
}

/** Cover of the liked songs entry: a white heart on the brand gradient. */
@Composable
fun LikedSongsArtwork() {
    Box(
        Modifier.size(52.dp).clip(MaterialTheme.shapes.small)
            .background(Brush.linearGradient(listOf(MuteifyColors.Violet, MuteifyColors.Lavender))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Favorite, null, tint = MuteifyColors.OnMedia, modifier = Modifier.size(24.dp))
    }
}

/** An icon button that opens a dropdown; [content] gets a callback that closes it. */
@Composable
private fun MenuButton(button: @Composable () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { button() }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MuteifyColors.SurfaceHigh) {
            content { open = false }
        }
    }
}

@Composable
private fun MoreButton(description: String, content: @Composable (close: () -> Unit) -> Unit) =
    MenuButton({ Icon(Icons.Filled.MoreVert, description, tint = MuteifyColors.TextSecondary) }, content)

@Composable
private fun PinItem(pinned: Boolean, onToggle: () -> Unit) {
    DropdownMenuItem(
        text = { Text(if (pinned) "Desafixar" else "Fixar") },
        leadingIcon = { Icon(Icons.Outlined.PushPin, null, tint = if (pinned) MuteifyColors.Lime else MuteifyColors.TextPrimary) },
        onClick = onToggle,
    )
}

/** The "+" of the library title: a new playlist or a new folder. */
@Composable
fun CreateMenu(onPlaylist: () -> Unit, onFolder: () -> Unit) {
    MenuButton({ Icon(Icons.Outlined.Add, "Criar", tint = MuteifyColors.TextPrimary, modifier = Modifier.size(30.dp)) }) { close ->
        DropdownMenuItem(
            text = { Text("Playlist") },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null) },
            onClick = { close(); onPlaylist() },
        )
        DropdownMenuItem(
            text = { Text("Pasta") },
            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
            onClick = { close(); onFolder() },
        )
    }
}

/** Overflow menu of a playlist row: pin, move to a folder, take it out of its folder. */
@Composable
fun PlaylistRowMenu(
    playlist: PlaylistSummary,
    onPin: (Boolean) -> Unit,
    onMove: () -> Unit,
    onRemoveFromFolder: () -> Unit,
) {
    MoreButton("Opções de ${playlist.name}") { close ->
        PinItem(playlist.pinned) { close(); onPin(!playlist.pinned) }
        DropdownMenuItem(
            text = { Text("Mover para pasta") },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
            onClick = { close(); onMove() },
        )
        if (playlist.folderId != null) {
            DropdownMenuItem(
                text = { Text("Tirar da pasta") },
                leadingIcon = { Icon(Icons.Outlined.FolderOff, null) },
                onClick = { close(); onRemoveFromFolder() },
            )
        }
    }
}

/** Overflow menu of a folder: pin, rename, delete. */
@Composable
fun FolderMenu(folder: PlaylistFolder, onPin: (Boolean) -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    MoreButton("Opções da pasta ${folder.name}") { close ->
        PinItem(folder.pinned) { close(); onPin(!folder.pinned) }
        DropdownMenuItem(
            text = { Text("Renomear") },
            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
            onClick = { close(); onRename() },
        )
        DropdownMenuItem(
            text = { Text("Excluir pasta", color = MuteifyColors.Error) },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MuteifyColors.Error) },
            onClick = { close(); onDelete() },
        )
    }
}

/** Picks the folder for [playlist], or creates one for it. */
@Composable
fun MoveToFolderDialog(
    playlist: PlaylistSummary,
    folders: List<PlaylistFolder>,
    onDismiss: () -> Unit,
    onPick: (PlaylistFolder) -> Unit,
    onCreate: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog("Nova pasta", "Nome da pasta", "Criar", onDismiss = { creating = false }, onConfirm = onCreate)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mover \"${playlist.name}\"") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                item {
                    PickRow(onClick = { creating = true }) {
                        Icon(Icons.Outlined.CreateNewFolder, null, tint = MuteifyColors.Lime, modifier = Modifier.size(44.dp).padding(10.dp))
                        Text("Nova pasta", style = MaterialTheme.typography.titleSmall, color = MuteifyColors.Lime)
                    }
                }
                items(folders.filter { it.id != playlist.folderId }, key = { it.id }) { folder ->
                    PickRow(onClick = { onPick(folder) }) {
                        Icon(Icons.Outlined.Folder, null, tint = MuteifyColors.TextSecondary, modifier = Modifier.size(44.dp).padding(10.dp))
                        Column {
                            Text(folder.name, style = MaterialTheme.typography.titleSmall)
                            Text(folderCount(folder.playlistCount), style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

@Composable
fun ConfirmDeleteFolderDialog(folder: PlaylistFolder, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Excluir a pasta \"${folder.name}\"?") },
        text = { Text("As playlists dela voltam para a biblioteca; nenhuma é excluída.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Excluir", color = MuteifyColors.Error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

fun folderCount(count: Int) = countOf(count, "playlist", "playlists")
