package com.muteify.app.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.muteify.app.core.design.DefaultCoverColor
import com.muteify.app.core.design.rememberCoverColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.RepeatMode

private val MaxDetailsWidth = 560.dp
private val MaxCoverSide = 360.dp
private val HeaderHeight = 48.dp
private val LyricsPeek = 56.dp

/**
 * Full-screen player: the cover's color tints the background; the cover sits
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
    val lyrics = rememberLyrics(item)
    val openQueue = { showQueue = true }
    if (showQueue) QueueSheet(state, controller, onDismiss = { showQueue = false })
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
                LyricsCard(lyrics, state.positionMs, controller::seekTo, modifier)
            }
            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    NowPlayingHeader(state, onCollapse, openQueue)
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
                val pageHeight = maxHeight - LyricsPeek
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.fillMaxWidth().height(pageHeight)) {
                        NowPlayingHeader(state, onCollapse, openQueue)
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
    }
}

/** A square as large as the free space allows: in a short window it shrinks with the height. */
@Composable
private fun Cover(item: QueueItem) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = (minOf(maxWidth, maxHeight) * 0.92f).coerceAtMost(MaxCoverSide)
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
 * Spotify-style backdrop: the cover's main color (see [rememberCoverColor]) at the top,
 * fading into the app background, so the controls stay on a dark base. The color eases
 * from track to track.
 */
@Composable
private fun CoverBackdrop(artworkUrl: String?) {
    val target = rememberCoverColor(artworkUrl) ?: DefaultCoverColor
    val color by animateColorAsState(target, animationSpec = tween(600), label = "coverColor")
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to color,
                    0.45f to lerp(color, MuteifyColors.Background, 0.45f),
                    1f to MuteifyColors.Background,
                ),
            ),
    )
}

@Composable
private fun NowPlayingHeader(state: PlaybackState, onCollapse: () -> Unit, onOpenQueue: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(HeaderHeight), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCollapse) {
            Icon(Icons.Filled.KeyboardArrowDown, "Minimizar player", tint = Color.White)
        }
        Text(
            "Tocando agora",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.weight(1f),
        )
        Row(
            Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpenQueue).padding(horizontal = Spacing.sm, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = Color.White.copy(alpha = 0.6f))
            Spacer(Modifier.width(Spacing.xs))
            Text(
                "${state.index + 1} de ${state.queue.size}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.6f),
            )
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
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Favoritar",
                    tint = if (isFavorite) MuteifyColors.Magenta else Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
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
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, "Fila", tint = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

