package com.muteify.app.feature.podcast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PlayingIndicator
import com.muteify.app.core.design.Spacing
import com.muteify.app.domain.catalog.RemoteEpisode
import com.muteify.app.feature.artist.BackRow
import com.muteify.app.feature.artist.RemotePage
import com.muteify.app.feature.playlists.CollectionHeader
import com.muteify.app.navigation.BottomBarClearance

/** A podcast from YouTube Music: what it is and its episodes, newest first. */
@Composable
fun PodcastScreen(browseId: String, title: String, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "podcast-$browseId") { PodcastViewModel(it.catalog, it.player, browseId) }
    val state by viewModel.page.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val loadingMore by viewModel.loadingMore.collectAsStateWithLifecycle()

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

    val listState = rememberLazyListState()
    // Older episodes load as the end of the list comes into view.
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, page.more) { if (nearEnd && page.more != null) viewModel.loadMore() }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            CollectionHeader(
                title = page.podcast.title,
                eyebrow = stringResource(R.string.label_podcast),
                meta = page.podcast.author.orEmpty(),
                artworkSeed = page.podcast.title,
                artworkUrl = page.podcast.thumbnailUrl,
                onBack = onBack,
            )
        }
        page.description?.let { description ->
            item { Description(description) }
        }
        item {
            Text(
                stringResource(R.string.podcast_episodes),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            )
        }
        items(page.episodes, key = { it.videoId }) { episode ->
            EpisodeRow(
                episode,
                playing = playback.isFrom(viewModel.source) && playback.current?.videoId == episode.videoId,
                onClick = { viewModel.play(episode) },
            )
        }
        if (loadingMore) {
            item {
                Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MuteifyColors.Lime, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

/** The show's description, three lines until tapped. */
@Composable
private fun Description(text: String) {
    var expanded by remember { mutableStateOf(false) }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MuteifyColors.TextSecondary,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(horizontal = Spacing.screen)
            .clip(Corners.Small)
            .clickable { expanded = !expanded },
    )
}

/** An episode: its wide thumbnail, title, when it came out, how long and the start of its notes. */
@Composable
private fun EpisodeRow(episode: RemoteEpisode, playing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm)
            .clip(Corners.Row)
            .clickable(onClick = onClick)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        GeneratedArtwork(
            seed = episode.title,
            label = episode.title,
            modifier = Modifier.size(width = 128.dp, height = 72.dp),
            cornerRadius = 10.dp,
            showLabel = false,
            imageUrl = episode.thumbnailUrl,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (playing) PlayingIndicator()
                Text(
                    episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (playing) MuteifyColors.Lime else MuteifyColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                metaLine(episode.published?.replace(" • ", " · "), episode.durationMs?.let(::formatDuration)),
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            episode.description?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
