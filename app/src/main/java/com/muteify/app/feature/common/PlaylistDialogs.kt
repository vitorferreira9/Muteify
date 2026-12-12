package com.muteify.app.feature.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.domain.model.PlaylistSummary

/** Asks for the name of a new playlist of the user's own. */
@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) =
    NameDialog(stringResource(R.string.new_playlist), stringResource(R.string.playlist_name), stringResource(R.string.action_create), onDismiss = onDismiss, onConfirm = onCreate)

/** Asks for a name (a new folder, a rename); [initial] fills the field. */
@Composable
fun NameDialog(
    title: String,
    placeholder: String,
    confirmLabel: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val name = rememberTextFieldState(initial)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { MuteifyTextField(name, placeholder, Modifier.fillMaxWidth(), maxLength = 80) },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text.toString().trim()) }, enabled = name.text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

/**
 * Picks one of the user's own playlists for a track, or creates a new one for it. Imported
 * playlists are left out: their next sync would drop anything added by hand.
 */
@Composable
fun AddToPlaylistDialog(
    trackTitle: String,
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onPick: (PlaylistSummary) -> Unit,
    onCreate: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NewPlaylistDialog(onDismiss = { creating = false }, onCreate = onCreate)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.add_to_playlist))
                Text(
                    trackTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                item {
                    PickRow(onClick = { creating = true }) {
                        Icon(Icons.Outlined.Add, null, tint = MuteifyColors.Lime, modifier = Modifier.size(44.dp).padding(10.dp))
                        Text(stringResource(R.string.new_playlist), style = MaterialTheme.typography.titleSmall, color = MuteifyColors.Lime)
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    PickRow(onClick = { onPick(playlist) }) {
                        GeneratedArtwork(
                            seed = playlistArtworkSeed(playlist.id),
                            label = playlist.name,
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 6.dp,
                            showLabel = false,
                            imageUrl = playlist.artworkUrl,
                        )
                        Column {
                            Text(playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                // Imported playlists name their source: the song joins it as one of the user's.
                                if (playlist.isLocal) songCount(playlist.trackCount) else "${playlist.sourceLabel} · ${songCount(playlist.trackCount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MuteifyColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}

@Composable
internal fun PickRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Corners.Compact).clickable(onClick = onClick).padding(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) { content() }
}
