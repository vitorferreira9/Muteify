package com.muteify.app.feature.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.feature.share.PlaylistShareSheet

/** What [PlaylistOptions] shows first. */
enum class PlaylistOptionsStart { MENU, SHARE }

/**
 * Everything that can be done to a playlist, in a sheet like a song's: share, rename,
 * change the cover, pin, move to a folder, delete. Opened by touching and holding a playlist in the Library, or by
 * its "⋮". Renaming, deleting and sharing continue in their own dialogs; [onDismiss] when
 * all is closed. [onMove] and [onRemoveFromFolder] are left out where folders do not apply.
 */
@Composable
fun PlaylistOptions(
    playlist: PlaylistSummary,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onPin: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onMove: (() -> Unit)? = null,
    onRemoveFromFolder: (() -> Unit)? = null,
    start: PlaylistOptionsStart = PlaylistOptionsStart.MENU,
) {
    var step by remember(playlist.id) { mutableStateOf(if (start == PlaylistOptionsStart.SHARE) Step.SHARE else Step.MENU) }
    val chooseCover = rememberCoverPicker(playlist.id, onPicked = onDismiss)
    val covers = appContainer().playlistCovers
    when (step) {
        Step.MENU -> PlaylistSheet(
            playlist,
            onChooseCover = chooseCover,
            onRemoveCover = { onDismiss(); covers.remove(playlist.id) },
            onDismiss = onDismiss,
            onShare = { step = Step.SHARE },
            onRename = { step = Step.RENAME },
            onPin = { onDismiss(); onPin(!playlist.pinned) },
            onMove = onMove?.let { move -> { onDismiss(); move() } },
            onRemoveFromFolder = onRemoveFromFolder?.takeIf { playlist.folderId != null }?.let { remove -> { onDismiss(); remove() } },
            onDelete = { step = Step.DELETE },
        )
        Step.SHARE -> PlaylistShareSheet(playlist.id, playlist.name, onDone = onDismiss)
        Step.RENAME -> RenamePlaylistDialog(playlist.name, onDismiss = onDismiss) {
            onDismiss()
            onRename(it)
        }
        Step.DELETE -> DeletePlaylistDialog(playlist.name, onDismiss = onDismiss) {
            onDismiss()
            onDelete()
        }
    }
}

private enum class Step { MENU, SHARE, RENAME, DELETE }

@Composable
private fun PlaylistSheet(
    playlist: PlaylistSummary,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onChooseCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onPin: () -> Unit,
    onMove: (() -> Unit)?,
    onRemoveFromFolder: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    MuteifySheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = Spacing.md)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                GeneratedArtwork(
                    seed = playlistArtworkSeed(playlist.id),
                    label = playlist.name,
                    modifier = Modifier.size(52.dp),
                    cornerRadius = 6.dp,
                    showLabel = false,
                    imageUrl = playlist.artworkUrl,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (playlist.isLocal) songCount(playlist.trackCount) else metaLine(playlist.sourceLabel, songCount(playlist.trackCount)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
            SheetOption(stringResource(R.string.share_playlist), onClick = onShare, icon = Icons.Outlined.Share)
            SheetOption(stringResource(R.string.action_rename), onClick = onRename, icon = Icons.Outlined.Edit)
            SheetOption(stringResource(R.string.cover_choose), onClick = onChooseCover, icon = Icons.Outlined.Image)
            if (playlist.hasOwnCover) {
                SheetOption(stringResource(R.string.cover_remove), onClick = onRemoveCover, icon = Icons.Outlined.HideImage)
            }
            SheetOption(
                stringResource(if (playlist.pinned) R.string.unpin_from_library else R.string.pin_to_library),
                onClick = onPin,
                icon = Icons.Outlined.PushPin,
                iconTint = if (playlist.pinned) MuteifyColors.Lime else null,
            )
            if (onMove != null) {
                SheetOption(stringResource(R.string.move_to_folder), onClick = onMove, icon = Icons.AutoMirrored.Outlined.DriveFileMove)
            }
            if (onRemoveFromFolder != null) {
                SheetOption(stringResource(R.string.remove_from_folder), onClick = onRemoveFromFolder, icon = Icons.Outlined.FolderOff)
            }
            SheetOption(
                stringResource(R.string.delete_playlist),
                onClick = onDelete,
                icon = Icons.Outlined.DeleteOutline,
                color = MuteifyColors.Error,
                iconTint = MuteifyColors.Error,
            )
        }
    }
}

@Composable
private fun RenamePlaylistDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val name = rememberTextFieldState(current)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_playlist)) },
        text = { MuteifyTextField(name, stringResource(R.string.playlist_name), Modifier.fillMaxWidth(), maxLength = 80) },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text.toString().trim()) }, enabled = name.text.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

@Composable
private fun DeletePlaylistDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_playlist_title)) },
        text = { Text(stringResource(R.string.delete_playlist_message, name)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete), color = MuteifyColors.Error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}
