package com.muteify.app.feature.common

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.QueueItem
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The "⋮" button of a song. It opens a sheet with the song on top and its actions: like it,
 * add it to a playlist, play it next or add it to the queue, then any [moreActions] of the
 * screen (as [SheetOption]s). [queueItem] may suspend, for a search result that joins the
 * library first; a song not yet in the library is saved when it is liked or added to a
 * playlist. [trackId] is the song's library id when known, to show whether it is liked.
 * [state] opens the sheet: hoist it so that holding the song's row opens it too.
 * "Explore other versions" searches by [artist] (the subtitle when it is only the artist);
 * [showVersions] is false in the versions list itself.
 */
@Composable
fun TrackMenu(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    queueItem: suspend () -> QueueItem,
    enabled: Boolean = true,
    trackId: Long? = null,
    state: MutableState<Boolean> = remember { mutableStateOf(false) },
    artist: String = subtitle,
    showVersions: Boolean = true,
    moreActions: @Composable (close: () -> Unit) -> Unit = {},
) {
    var open by state
    IconButton(onClick = { open = true }) {
        Icon(Icons.Filled.MoreVert, stringResource(R.string.track_options), tint = MuteifyColors.TextSecondary)
    }
    if (open) {
        TrackSheet(title, subtitle, artworkUrl, queueItem, enabled, trackId, artist.takeIf { showVersions }, moreActions) { open = false }
    }
}

@Composable
private fun TrackSheet(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    queueItem: suspend () -> QueueItem,
    enabled: Boolean,
    trackId: Long?,
    /** The artist to search other versions by; null hides the option. */
    versionsArtist: String?,
    moreActions: @Composable (close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val container = appContainer()
    val player = container.player
    val library = container.library
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosingPlaylist by remember { mutableStateOf(false) }
    var exploringVersions by remember { mutableStateOf(false) }
    val liked by remember(trackId) { trackId?.let(library::observeIsFavorite) ?: flowOf(false) }.collectAsState(false)
    val toast = { text: String -> Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    // A suggestion or search result joins the library only when the user keeps it.
    val savedId: suspend () -> Long = {
        trackId ?: queueItem().let { if (it.isSaved) it.trackId else container.radio.trackIdFor(it) }
    }

    if (exploringVersions && versionsArtist != null) {
        VersionsSheet(title, versionsArtist, onDismiss)
        return
    }

    if (choosingPlaylist) {
        val playlists by library.observeLocalPlaylists().collectAsState(emptyList())
        AddToPlaylistDialog(
            trackTitle = title,
            playlists = playlists,
            onDismiss = onDismiss,
            onPick = { playlist ->
                onDismiss()
                scope.launch {
                    library.addTrackToPlaylist(playlist.id, savedId())
                    toast(context.getString(R.string.search_added_to, playlist.name))
                }
            },
            onCreate = { name ->
                onDismiss()
                scope.launch {
                    library.addTrackToPlaylist(library.createPlaylist(name), savedId())
                    toast(context.getString(R.string.search_playlist_created, name))
                }
            },
        )
        return
    }

    MuteifySheet(onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = Spacing.md)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                GeneratedArtwork(
                    seed = subtitle.ifBlank { title },
                    label = title,
                    modifier = Modifier.size(52.dp),
                    cornerRadius = 6.dp,
                    showLabel = false,
                    imageUrl = artworkUrl,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MuteifyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = Spacing.sm), color = MuteifyColors.Outline.copy(alpha = 0.5f))
            SheetOption(
                stringResource(if (liked) R.string.favorite_remove else R.string.favorite_add),
                onClick = {
                    onDismiss()
                    scope.launch {
                        library.setFavorite(savedId(), !liked)
                        toast(context.getString(if (liked) R.string.toast_unliked else R.string.toast_liked))
                    }
                },
                icon = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                iconTint = if (liked) MuteifyColors.Lime else null,
            )
            SheetOption(
                stringResource(R.string.add_to_playlist),
                onClick = { choosingPlaylist = true },
                icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
            )
            if (enabled) {
                val enqueue = { next: Boolean ->
                    onDismiss()
                    scope.launch {
                        val item = queueItem()
                        if (next) player.playNext(item) else player.addToQueue(item)
                        Toast.makeText(context, if (next) R.string.toast_play_next else R.string.toast_added_to_queue, Toast.LENGTH_SHORT).show()
                    }
                    Unit
                }
                SheetOption(stringResource(R.string.play_next), onClick = { enqueue(true) }, icon = Icons.AutoMirrored.Outlined.PlaylistPlay)
                SheetOption(stringResource(R.string.add_to_queue), onClick = { enqueue(false) }, icon = Icons.AutoMirrored.Outlined.QueueMusic)
            }
            if (versionsArtist != null) {
                SheetOption(
                    stringResource(R.string.versions_explore),
                    onClick = { exploringVersions = true },
                    icon = Icons.Outlined.LibraryMusic,
                )
            }
            moreActions(onDismiss)
        }
    }
}
