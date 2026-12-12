package com.muteify.app.feature.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.lyrics.Lyrics

/** Lyrics of the song on screen, as the card under Now Playing shows them. */
sealed interface LyricsUiState {
    data object Loading : LyricsUiState
    data object Missing : LyricsUiState
    data class Found(val lyrics: Lyrics) : LyricsUiState
}

/** Looks up the lyrics of [item] once per track. */
@Composable
fun rememberLyrics(item: QueueItem): LyricsUiState {
    val repository = appContainer().lyrics
    val state by produceState<LyricsUiState>(LyricsUiState.Loading, item.trackId, item.videoId) {
        // Podcast episodes have no lyrics, nor a library track to keep them on.
        if (item.episode) {
            value = LyricsUiState.Missing
            return@produceState
        }
        value = LyricsUiState.Loading
        value = repository.lyricsFor(item.trackId, item.title, item.artist, item.durationMs)
            ?.let { LyricsUiState.Found(it) } ?: LyricsUiState.Missing
    }
    return state
}

private val SyncedHeight = 380.dp

/**
 * Card below the player controls, on the cover's [color] like the mini player. Synced lyrics
 * follow the song, with the line being sung in full white; tapping a line jumps there. Plain
 * lyrics are shown whole. Once lyrics are found, [onExpand] opens them full screen.
 */
@Composable
fun LyricsCard(
    lyrics: LyricsUiState,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    color: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(Corners.Panel)
            .background(color)
            .padding(vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs).height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.lyrics_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MuteifyColors.OnMedia,
                modifier = Modifier.weight(1f),
            )
            val expandable = (lyrics as? LyricsUiState.Found)?.lyrics.let { it is Lyrics.Synced || it is Lyrics.Plain }
            if (expandable) {
                IconButton(onClick = onExpand) {
                    Icon(
                        Icons.Filled.OpenInFull,
                        stringResource(R.string.lyrics_expand),
                        tint = MuteifyColors.OnMedia,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        when (lyrics) {
            LyricsUiState.Loading -> Note(stringResource(R.string.lyrics_loading))
            LyricsUiState.Missing -> Note(stringResource(R.string.lyrics_missing))
            is LyricsUiState.Found -> when (val l = lyrics.lyrics) {
                is Lyrics.Synced -> SyncedLines(l, positionMs, onSeek, Modifier.height(SyncedHeight), SyncedHeight)
                is Lyrics.Plain -> Text(
                    l.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MuteifyColors.OnMedia,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
                Lyrics.Instrumental -> Note(stringResource(R.string.lyrics_instrumental))
            }
        }
        Text(
            stringResource(R.string.lyrics_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MuteifyColors.OnMediaMuted,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
    }
}

@Composable
internal fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MuteifyColors.OnMediaSecondary,
        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    )
}

/**
 * Synced lines, scrolled so the line being sung sits near the top. With [scrollable] the
 * listener may scroll freely; the next line change brings the sung line back.
 */
@Composable
internal fun SyncedLines(
    lyrics: Lyrics.Synced,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    viewportHeight: Dp,
    scrollable: Boolean = false,
) {
    val current = lyrics.lineAt(positionMs)
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (!listState.isScrollInProgress) listState.animateScrollToItem((current - 1).coerceAtLeast(0))
    }
    LazyColumn(
        state = listState,
        userScrollEnabled = scrollable,
        contentPadding = PaddingValues(bottom = viewportHeight / 2),
        modifier = modifier.fillMaxWidth(),
    ) {
        itemsIndexed(lyrics.lines) { i, line ->
            val color by animateColorAsState(
                when {
                    i == current -> MuteifyColors.OnMedia
                    i < current -> MuteifyColors.OnMediaMuted
                    else -> MuteifyColors.OnMediaFaint
                },
                label = "lyric line",
            )
            Text(
                line.text.ifBlank { "♪" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(line.timeMs) }
                    .padding(horizontal = Spacing.lg, vertical = 6.dp),
            )
        }
    }
}
