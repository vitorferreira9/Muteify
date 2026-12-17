package com.muteify.app.feature.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.design.FavoriteButton
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.feature.common.ArtistLinks
import com.muteify.app.feature.common.LocalSongLinks
import com.muteify.app.feature.common.credits

private val MaxDetailsWidth = 560.dp
private val MaxCoverSide = 480.dp
private val HeaderHeight = 48.dp
private val LyricsPeek = 56.dp

/** Side in pixels of the cover stretched over the screen where Android cannot blur. */
private const val TinyCover = 12

/**
 * Full-screen player: the track's cover, blurred, fills the background; the cover sits
 * centered and the controls are anchored near the bottom. Scrolling down shows the lyrics;
 * the queue opens from the header or the button under the controls. The YouTube player
 * itself is kept off screen by the app shell (see [HiddenPlayerHost]).
 */
@Composable
fun NowPlayingScreen(
    state: PlaybackState,
    controller: PlayerController,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onCollapse: () -> Unit,
) {
    val item = state.current ?: return
    BackHandler(onBack = onCollapse)
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val viewModel = appViewModel { NowPlayingViewModel(it.lyrics, it.preferences) }
    val lyrics = rememberLyrics(viewModel, item)
    val autoplayOn by viewModel.autoplayOn.collectAsStateWithLifecycle()
    val openQueue = { showQueue = true }
    if (showQueue) QueueSheet(state, controller, autoplayOn, onDismiss = { showQueue = false })
    Box(
        Modifier
            .fillMaxSize()
            .background(MuteifyColors.Background)
            .clickable(enabled = false) {},
    ) {
        CoverBackdrop(item.artworkUrl)
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        ) {
            val wide = maxWidth > maxHeight
            val lyricsCard = @Composable { modifier: Modifier ->
                // Podcast episodes have no lyrics: no card at all.
                if (!item.episode) {
                    LyricsCard(lyrics, state.positionMs, controller::seekTo, { showLyrics = true }, modifier)
                }
            }
            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    NowPlayingHeader(state.context, onCollapse)
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) { Cover(item) }
                        Column(
                            Modifier.weight(1f).widthIn(max = MaxDetailsWidth).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                        ) {
                            NowPlayingDetails(state, item, controller, isFavorite, onToggleFavorite, openQueue, Modifier)
                            lyricsCard(Modifier.padding(bottom = Spacing.xl))
                        }
                    }
                }
            } else {
                // The player fills the screen but for the top of the lyrics card, which peeks
                // in to show there is more below.
                val pageHeight = if (item.episode) maxHeight else maxHeight - LyricsPeek
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.fillMaxWidth().height(pageHeight)) {
                        NowPlayingHeader(state.context, onCollapse)
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Cover(item) }
                        NowPlayingDetails(
                            state, item, controller, isFavorite, onToggleFavorite, openQueue,
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .widthIn(max = MaxDetailsWidth)
                                .padding(bottom = Spacing.lg),
                        )
                    }
                    lyricsCard(Modifier.widthIn(max = MaxDetailsWidth).padding(bottom = Spacing.xl))
                }
            }
        }
        val lyricsOpen = showLyrics && !item.episode && lyrics is LyricsUiState.Found
        AnimatedVisibility(
            visible = lyricsOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            LyricsFullScreen(item, lyrics, state, controller) { showLyrics = false }
        }
    }
}

/** A square as large as the free space allows: in a short window it shrinks with the height. */
@Composable
private fun Cover(item: QueueItem) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight * 0.96f).coerceAtMost(MaxCoverSide)
        GeneratedArtwork(
            seed = item.artist,
            label = item.title,
            modifier = Modifier.size(side),
            cornerRadius = 12.dp,
            showLabel = false,
            imageUrl = item.artworkUrl,
        )
    }
}

/**
 * Blurred cover under a dark scrim, behind the player and its lyrics. Before Android 12, which
 * has no blur, a tiny copy of the cover is stretched instead: smoothed, it looks much the same.
 */
@Composable
internal fun CoverBackdrop(artworkUrl: String?) {
    if (artworkUrl != null) {
        val context = LocalContext.current
        val model = remember(artworkUrl) {
            val request = ImageRequest.Builder(context).data(artworkUrl)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) request.size(TinyCover)
            request.build()
        }
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(48.dp),
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MuteifyColors.CoverFallback.copy(alpha = 0.8f),
                        MuteifyColors.Background.copy(alpha = 0.55f),
                        MuteifyColors.Background.copy(alpha = 0.92f),
                    ),
                ),
            ),
    )
}

/** The collapse arrow and, centered, the album, playlist or artist the queue came from. */
@Composable
private fun NowPlayingHeader(context: PlaybackContext?, onCollapse: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(HeaderHeight), contentAlignment = Alignment.Center) {
        IconButton(onClick = onCollapse, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.player_minimize), tint = MuteifyColors.OnMedia)
        }
        if (context != null) {
            Column(
                Modifier.padding(horizontal = HeaderHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(
                        when (context.kind) {
                            PlaybackContext.Kind.ALBUM -> R.string.playing_from_album
                            PlaybackContext.Kind.PLAYLIST -> R.string.playing_from_playlist
                            PlaybackContext.Kind.ARTIST -> R.string.playing_from_artist
                            PlaybackContext.Kind.PODCAST -> R.string.playing_from_podcast
                        },
                    ).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MuteifyColors.OnMediaStrong,
                    maxLines = 1,
                )
                Text(
                    context.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.OnMedia,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NowPlayingDetails(
    state: PlaybackState,
    item: QueueItem,
    controller: PlayerController,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier,
) {
    val links = LocalSongLinks.current
    val credits = remember(item) { item.credits() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.OnMedia,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (links == null || item.episode) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = stringResource(R.string.go_to_album)) { links.openAlbum(credits) }
                    },
                )
                if (item.episode) {
                    Text(
                        item.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = MuteifyColors.OnMediaSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    ArtistLinks(credits, MaterialTheme.typography.titleMedium, MuteifyColors.OnMediaSecondary)
                }
            }
            // Episodes are not library songs, so they cannot be favorited.
            if (!item.episode) FavoriteButton(isFavorite, onToggleFavorite, tint = MuteifyColors.OnMedia, iconSize = 28.dp)
        }
        SeekBar(state, controller)
        Controls(state, controller)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DevicesButton()
            Row(verticalAlignment = Alignment.CenterVertically) {
                SleepTimerButton(state, controller)
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.queue), tint = MuteifyColors.OnMediaStrong)
                }
            }
        }
    }
}

