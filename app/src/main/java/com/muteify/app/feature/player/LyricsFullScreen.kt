package com.muteify.app.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.lyrics.Lyrics

private val MaxLyricsWidth = 640.dp

/**
 * Lyrics over the whole screen, on the blurred cover as the player: the song on top, the lyrics in the
 * middle (synced lines follow the song and may be scrolled), seek bar and playback below.
 */
@Composable
fun LyricsFullScreen(
    item: QueueItem,
    lyrics: LyricsUiState,
    state: PlaybackState,
    controller: PlayerController,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(MuteifyColors.Background)
            .clickable(enabled = false) {},
    ) {
        CoverBackdrop(item.artworkUrl)
        Content(item, lyrics, state, controller, onClose)
    }
}

@Composable
private fun Content(
    item: QueueItem,
    lyrics: LyricsUiState,
    state: PlaybackState,
    controller: PlayerController,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = MaxLyricsWidth), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.lyrics_collapse), tint = MuteifyColors.OnMedia)
            }
            Column(Modifier.weight(1f).padding(start = Spacing.xs)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.OnMedia,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.OnMediaSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = MaxLyricsWidth)
                .padding(vertical = Spacing.lg),
        ) {
            val l = (lyrics as? LyricsUiState.Found)?.lyrics
            when (l) {
                is Lyrics.Synced -> SyncedLines(
                    l, state.positionMs, controller::seekTo,
                    Modifier.fillMaxSize(), maxHeight, scrollable = true,
                )
                is Lyrics.Plain -> Text(
                    l.text,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.OnMedia,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
                )
                else -> Note(stringResource(R.string.lyrics_missing))
            }
        }
        Column(
            Modifier.fillMaxWidth().widthIn(max = MaxLyricsWidth),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SeekBar(state, controller)
            Controls(state, controller, playSize = 64, iconSize = 36, showModes = false)
        }
    }
}
