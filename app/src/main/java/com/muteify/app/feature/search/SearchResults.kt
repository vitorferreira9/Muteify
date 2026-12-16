package com.muteify.app.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PlayingIndicator
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.domain.catalog.RemoteArtist
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.model.Track
import com.muteify.app.feature.common.ArtistLinks
import com.muteify.app.feature.common.LocalSongLinks
import com.muteify.app.feature.common.RemoteSongRow
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.feature.common.artworkSeed
import com.muteify.app.feature.common.credits
import com.muteify.app.feature.common.subtitle

/* Rows and cards of the Search screen: recent searches, hints and results. */

@Composable
internal fun ClearButton(onClick: () -> Unit) {
    Icon(
        Icons.Outlined.Close,
        contentDescription = stringResource(R.string.search_clear),
        tint = MuteifyColors.TextSecondary,
        modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onClick),
    )
}

/** A YouTube Music result is the song playing when it was started from search with the same title and cover. */
internal fun PlaybackState.isRemote(item: RemoteSong): Boolean =
    isFrom(PlaybackSource.SEARCH) && current?.title == item.title && current?.artworkUrl == item.thumbnailUrl

@Composable
internal fun RecentHeader(onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = onClear) { Text(stringResource(R.string.action_clear), color = MuteifyColors.TextSecondary) }
    }
}

@Composable
internal fun RecentRow(text: String, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = Spacing.screen, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.History, null, tint = MuteifyColors.TextTertiary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.md))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.Close, stringResource(R.string.search_remove_recent, text), tint = MuteifyColors.TextTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

/** Tells that a half-remembered line is enough. */
@Composable
internal fun LyricsHint(modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MuteifyColors.Lime), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lyrics, null, tint = MuteifyColors.OnLime, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(stringResource(R.string.search_lyrics_tip_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.search_lyrics_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextSecondary,
            )
        }
    }
}

/**
 * Big card for the first result: cover, title, artist and a round play button. It plays the
 * song; its title opens the album, and its artists their pages.
 */
@Composable
internal fun TopResultCard(item: RemoteSong, playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedArtwork(
            seed = item.artworkSeed,
            label = item.title,
            modifier = Modifier.size(88.dp),
            cornerRadius = 12.dp,
            showLabel = false,
            imageUrl = item.thumbnailUrl,
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val credits = remember(item) { item.credits() }
            val links = LocalSongLinks.current
            Text(
                item.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (playing) MuteifyColors.Lime else MuteifyColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (links == null) {
                    Modifier
                } else {
                    Modifier.clickable(onClickLabel = stringResource(R.string.go_to_album)) { links.openAlbum(credits) }
                },
            )
            ArtistLinks(credits, MaterialTheme.typography.bodyLarge, MuteifyColors.TextSecondary)
        }
        Spacer(Modifier.width(Spacing.md))
        if (playing) {
            PlayingIndicator()
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MuteifyColors.Lime), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, stringResource(R.string.play_named, item.title), tint = MuteifyColors.OnLime, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** Best result when the query names an artist: round photo, name and "Artista". */
@Composable
internal fun ArtistResultCard(artist: RemoteArtist, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedArtwork(
            seed = artist.name,
            label = artist.name,
            modifier = Modifier.size(88.dp),
            cornerRadius = 44.dp,
            showLabel = false,
            imageUrl = artist.thumbnailUrl,
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metaLine(stringResource(R.string.label_artist), artist.subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.open_named, artist.name), tint = MuteifyColors.TextSecondary)
    }
}

/** A song found by its lyrics: the usual row, then the line that matched. */
@Composable
internal fun LyricResultRow(
    match: LyricResult,
    playing: Boolean,
    onClick: () -> Unit,
    more: @Composable (menu: MutableState<Boolean>) -> Unit,
) {
    val item = match.item
    val menu = remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .padding(horizontal = Spacing.md)
            .clip(Corners.Row)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu.value = true
                },
                onLongClickLabel = stringResource(R.string.track_options),
            ),
    ) {
        TrackRow(
            title = item.title,
            subtitle = item.subtitle,
            artworkSeed = item.artworkSeed,
            artworkUrl = item.thumbnailUrl,
            highlighted = playing,
        ) { more(menu) }
        Row(
            Modifier.padding(start = Spacing.sm, end = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.FormatQuote, null, tint = MuteifyColors.Lime, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.xs))
            Text(
                match.line,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MuteifyColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CheckingLyrics() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(size = 18.dp)
        Spacer(Modifier.width(Spacing.md))
        Text(stringResource(R.string.search_checking_lyrics), style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
    }
}

/** What users uploaded for the query, in place of the other results. */
internal fun LazyListScope.alternativeResults(
    state: Alternatives,
    playback: PlaybackState,
    onPlay: (RemoteSong) -> Unit,
    queueItem: (RemoteSong) -> QueueItem,
) {
    when (state) {
        Alternatives.Off -> Unit
        Alternatives.Loading -> item { LoadingRow() }
        is Alternatives.Failed -> item {
            EmptyState(Icons.Outlined.CloudOff, stringResource(R.string.search_alternative_title), state.message.asString())
        }
        is Alternatives.Loaded -> if (state.items.isEmpty()) {
            item {
                EmptyState(
                    Icons.Outlined.SearchOff,
                    stringResource(R.string.search_nothing_found),
                    stringResource(R.string.search_alternative_empty),
                )
            }
        } else {
            item { ListSectionHeader(stringResource(R.string.search_alternative_title)) }
            items(state.items, key = { "alt-${it.videoId}" }) { song ->
                RemoteSongRow(
                    song,
                    playing = playback.current?.videoId == song.videoId,
                    onClick = { onPlay(song) },
                    queueItem = { queueItem(song) },
                    showVersions = false,
                )
            }
        }
    }
}

/** Songs shown per local section; the rest are a search away. */
private const val MAX_LOCAL = 5

/** A titled list of local songs, at most [MAX_LOCAL]; nothing when [tracks] is empty. */
internal fun LazyListScope.localTracks(
    @StringRes title: Int,
    keyPrefix: String,
    tracks: List<Track>,
    playback: PlaybackState,
    onPlay: (Track) -> Unit,
) {
    if (tracks.isEmpty()) return
    item(key = "$keyPrefix-header") { ListSectionHeader(stringResource(title)) }
    items(tracks.take(MAX_LOCAL), key = { "$keyPrefix-${it.id}" }) { track ->
        TrackListItem(
            track,
            Modifier.padding(horizontal = Spacing.md),
            playing = playback.isCurrent(PlaybackSource.SEARCH, track.id),
            onClick = { onPlay(track) },
        )
    }
}
