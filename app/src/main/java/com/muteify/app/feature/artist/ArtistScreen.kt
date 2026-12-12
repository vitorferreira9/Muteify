package com.muteify.app.feature.artist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.EmptyState
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.SecondaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.domain.catalog.RemoteArtistPage
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.feature.common.Carousel
import com.muteify.app.feature.common.CoverCard
import com.muteify.app.feature.common.TrackMenu
import com.muteify.app.navigation.BottomBarClearance

/** How many top songs show before "Ver mais". */
private const val TOP_SONGS = 5

/**
 * An artist as YouTube Music shows them, opened from search: banner, play and mix, popular
 * songs, albums, singles and similar artists.
 */
@Composable
fun ArtistScreen(
    browseId: String,
    name: String,
    onBack: () -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
) {
    val viewModel = appViewModel(key = "artist-$browseId") { ArtistViewModel(it.catalog, it.radio, it.player, browseId) }
    val state by viewModel.page.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val loadingMore by viewModel.loadingMore.collectAsStateWithLifecycle()
    val mixLoading by viewModel.mixLoading.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()

    when (val s = state) {
        RemotePage.Loading -> Column {
            BackRow(onBack)
            FullScreenMessage(stringResource(R.string.loading_named, name))
        }
        is RemotePage.Failed -> Column {
            BackRow(onBack)
            EmptyState(Icons.Outlined.CloudOff, name, s.message.asString(), actionLabel = stringResource(R.string.action_retry), onAction = viewModel::load)
        }
        is RemotePage.Loaded -> ArtistContent(
            page = s.page,
            songs = allSongs ?: s.page.topSongs.take(TOP_SONGS),
            canShowMore = allSongs == null && (s.page.topSongsBrowseId != null || s.page.topSongs.size > TOP_SONGS),
            loadingMore = loadingMore,
            mixLoading = mixLoading,
            playback = playback,
            viewModel = viewModel,
            onBack = onBack,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
        )
    }
}

@Composable
private fun ArtistContent(
    page: RemoteArtistPage,
    songs: List<RemoteSong>,
    canShowMore: Boolean,
    loadingMore: Boolean,
    mixLoading: Boolean,
    playback: PlaybackState,
    viewModel: ArtistViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenArtist: (String, String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item { Banner(page, onBack) }
        if (songs.isNotEmpty()) {
            item {
                Row(
                    Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrimaryButton(stringResource(R.string.action_play), onClick = { viewModel.play(0) })
                    if (mixLoading) LoadingSpinner(size = 32.dp) else SecondaryButton(stringResource(R.string.mix_named, page.name), onClick = viewModel::playMix)
                }
            }
            item { ListSectionHeader(stringResource(R.string.label_popular)) }
            itemsIndexed(songs, key = { _, s -> "song-${s.videoId}" }) { index, song ->
                SongRow(song, index, playing = playback.isFrom(viewModel.source) && playback.current?.videoId == song.videoId,
                    onClick = { viewModel.play(index) }, queueItem = { viewModel.queueItem(song) })
            }
            if (canShowMore) {
                item {
                    Box(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs)) {
                        if (loadingMore) LoadingRow() else SecondaryButton(stringResource(R.string.action_see_more), onClick = viewModel::showMore)
                    }
                }
            }
        }
        page.shelves.forEach { shelf ->
            item(key = "shelf-${shelf.title}") {
                Box(Modifier.padding(top = Spacing.lg)) {
                    Carousel(shelf.title) {
                        items(shelf.albums, key = { it.browseId }) { album ->
                            CoverCard(
                                seed = album.title,
                                title = album.title,
                                subtitle = album.subtitle,
                                imageUrl = album.thumbnailUrl,
                                onClick = { onOpenAlbum(album.browseId, album.title) },
                            )
                        }
                    }
                }
            }
        }
        if (page.related.isNotEmpty()) {
            item(key = "related") {
                Box(Modifier.padding(top = Spacing.lg)) {
                    Carousel(stringResource(R.string.artist_fans_also_like)) {
                        items(page.related, key = { it.browseId }) { artist ->
                            CoverCard(
                                seed = artist.name,
                                title = artist.name,
                                subtitle = artist.subtitle ?: stringResource(R.string.label_artist),
                                imageUrl = artist.thumbnailUrl,
                                onClick = { onOpenArtist(artist.browseId, artist.name) },
                                round = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The artist's photo across the top, fading into the page, with the name over it. */
@Composable
private fun Banner(page: RemoteArtistPage, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(1.25f)) {
        GeneratedArtwork(seed = page.name, label = page.name, modifier = Modifier.fillMaxSize(), cornerRadius = 0.dp, showLabel = false)
        AsyncImage(
            model = page.bannerUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.35f),
                    0.45f to Color.Transparent,
                    1f to MuteifyColors.Background,
                ),
            ),
        )
        CircleIconButton(
            Icons.AutoMirrored.Outlined.ArrowBack,
            stringResource(R.string.action_back),
            onBack,
            modifier = Modifier.statusBarsPadding().padding(Spacing.screen),
            container = MuteifyColors.Scrim,
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = Spacing.screen)) {
            Text(
                page.name,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            page.listeners?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
            }
        }
    }
}

/** A numbered song of an artist or album page, with the usual "⋮" menu. */
@Composable
internal fun SongRow(
    song: RemoteSong,
    index: Int,
    playing: Boolean,
    onClick: () -> Unit,
    queueItem: () -> QueueItem,
    showArtwork: Boolean = true,
) {
    val menu = remember { mutableStateOf(false) }
    TrackRow(
        title = song.title,
        subtitle = metaLine(song.artistLine, song.durationMs?.let(::formatDuration)),
        artworkSeed = song.artists.firstOrNull() ?: song.title,
        artworkUrl = song.thumbnailUrl,
        leadingIndex = index + 1,
        // Every track of an album shares its cover, already shown in the header.
        artwork = if (showArtwork) null else ({}),
        onClick = onClick,
        onLongClick = { menu.value = true },
        highlighted = playing,
        modifier = Modifier.padding(horizontal = Spacing.md),
    ) {
        TrackMenu(song.title, song.artistLine, song.thumbnailUrl, queueItem = { queueItem() }, state = menu)
    }
}

/** Back button alone, while the page loads or after it failed. */
@Composable
internal fun BackRow(onBack: () -> Unit) {
    Box(Modifier.statusBarsPadding().padding(horizontal = Spacing.screen, vertical = Spacing.sm)) {
        CircleIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
    }
}

/** A clickable line, for the album's artist. */
internal fun Modifier.link(onClick: (() -> Unit)?): Modifier = if (onClick == null) this else clickable(onClick = onClick)
