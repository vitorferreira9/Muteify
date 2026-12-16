package com.muteify.app.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.QueueItem

/** Artists offered in a song's sheet; a longer list would bury the other options. */
private const val MAX_ARTISTS = 4

/**
 * The "⋮" button of a song. It opens a sheet with the song on top and its actions: like it,
 * add it to a playlist, play it next or add it to the queue, then any [moreActions] of the
 * screen (as [SheetOption]s). [queueItem] may suspend, for a search result that joins the
 * library first; a song not yet in the library is saved when it is liked or added to a
 * playlist. [trackId] is the song's library id when known, to show whether it is liked.
 * [state] opens the sheet: hoist it so that holding the song's row opens it too.
 * "Explore other versions" searches by [artist] (the subtitle when it is only the artist);
 * [showVersions] is false in the versions list itself. [credits] lead to the album and the
 * artists' pages; [showAlbum] is false on an album's own page.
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
    credits: SongCredits = SongCredits(title, artist, trackId = trackId ?: 0),
    showAlbum: Boolean = true,
    moreActions: @Composable (close: () -> Unit) -> Unit = {},
) {
    var open by state
    IconButton(onClick = { open = true }) {
        Icon(Icons.Filled.MoreVert, stringResource(R.string.track_options), tint = MuteifyColors.TextSecondary)
    }
    if (open) {
        TrackSheet(title, subtitle, artworkUrl, queueItem, enabled, trackId, artist.takeIf { showVersions }, credits, showAlbum, moreActions) { open = false }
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
    credits: SongCredits,
    showAlbum: Boolean,
    moreActions: @Composable (close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = appContainer().songActions
    val links = LocalSongLinks.current
    val song = remember(title, trackId, queueItem) { SongActions.Song(title, trackId, queueItem) }
    var choosingPlaylist by remember { mutableStateOf(false) }
    var exploringVersions by remember { mutableStateOf(false) }
    val liked by remember(trackId) { actions.observeIsFavorite(trackId) }.collectAsStateWithLifecycle(false)
    // Every action closes the sheet first; the work goes on in SongActions.
    fun act(action: () -> Unit) {
        onDismiss()
        action()
    }

    if (exploringVersions && versionsArtist != null) {
        VersionsSheet(title, versionsArtist, onDismiss)
        return
    }

    if (choosingPlaylist) {
        val playlists by remember { actions.observePlaylists() }.collectAsStateWithLifecycle(emptyList())
        AddToPlaylistDialog(
            trackTitle = title,
            playlists = playlists,
            onDismiss = onDismiss,
            onPick = { playlist -> act { actions.addToPlaylist(song, playlist) } },
            onCreate = { name -> act { actions.addToNewPlaylist(song, name) } },
        )
        return
    }

    MuteifySheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = Spacing.md)) {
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
                    val like = !liked
                    act { actions.setFavorite(song, like) }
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
                val enqueue = { next: Boolean -> act { actions.enqueue(song, next) } }
                SheetOption(stringResource(R.string.play_next), onClick = { enqueue(true) }, icon = Icons.AutoMirrored.Outlined.PlaylistPlay)
                SheetOption(stringResource(R.string.add_to_queue), onClick = { enqueue(false) }, icon = Icons.AutoMirrored.Outlined.QueueMusic)
            }
            if (links != null) {
                if (showAlbum) {
                    SheetOption(
                        stringResource(R.string.go_to_album),
                        onClick = { act { links.openAlbum(credits) } },
                        icon = Icons.Outlined.Album,
                    )
                }
                credits.artists.take(MAX_ARTISTS).forEach { name ->
                    SheetOption(
                        stringResource(R.string.go_to_artist, name),
                        onClick = { act { links.openArtist(credits, name) } },
                        icon = Icons.Outlined.Person,
                    )
                }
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
