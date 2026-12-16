package com.muteify.app.feature.artist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.feature.common.RemoteSongRow
import com.muteify.app.feature.playlists.CollectionHeader
import com.muteify.app.navigation.AlbumRoute
import com.muteify.app.navigation.BottomBarClearance

/** An album, single or EP from YouTube Music, opened from an artist's page or a song. */
@Composable
fun AlbumScreen(
    route: AlbumRoute,
    onBack: () -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
) {
    val title = route.title
    val viewModel = appViewModel(key = "$route") {
        AlbumViewModel(it.catalog, it.radio, it.player, PlaybackSource.remote(route.browseId ?: "${route.artist}/$title")) {
            route.browseId ?: it.songPages.albumId(route.song, route.artist, route.album, route.trackId)
        }
    }
    val state by viewModel.page.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()

    val page = when (val s = state) {
        RemotePage.Loading -> return Column {
            BackRow(onBack)
            FullScreenMessage(stringResource(R.string.loading_named, title))
        }
        is RemotePage.Failed -> return Column {
            BackRow(onBack)
            EmptyState(Icons.Outlined.CloudOff, title, s.message.asString(), actionLabel = stringResource(R.string.action_retry), onAction = viewModel::load)
        }
        is RemotePage.Loaded -> s.page
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            CollectionHeader(
                title = page.title,
                // "Álbum • 2025": the kind goes above the title, the year below.
                eyebrow = page.kind?.substringBefore("•")?.trim() ?: stringResource(R.string.label_album),
                meta = metaLine(page.kind?.substringAfter("•", "")?.trim()?.ifEmpty { null }, page.meta?.replace(" • ", " · ")),
                artworkSeed = page.title,
                artworkUrl = page.thumbnailUrl,
                onBack = onBack,
            )
        }
        page.artist?.let { artist ->
            item {
                val open = page.artistBrowseId?.let { id -> { onOpenArtist(id, artist) } }
                Text(
                    artist,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (open != null) MuteifyColors.Lime else MuteifyColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = Spacing.screen).link(open),
                )
            }
        }
        if (page.tracks.isNotEmpty()) {
            item {
                Row(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) {
                    PrimaryButton(stringResource(R.string.action_play), onClick = { viewModel.play(0) })
                }
            }
        }
        itemsIndexed(page.tracks, key = { i, t -> "t-$i-${t.videoId}" }) { index, track ->
            RemoteSongRow(
                track,
                leadingIndex = index + 1,
                playing = playback.isFrom(viewModel.source) && playback.current?.videoId == track.videoId,
                onClick = { viewModel.play(index) },
                queueItem = { viewModel.queueItem(track) },
                showArtwork = false,
            )
        }
    }
}
