package com.muteify.app.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.RepeatMode
import com.muteify.app.feature.common.rememberReorderState

/**
 * The play queue: the song playing now, then what comes next. Tap a song to jump to it, hold
 * and drag to reorder, or remove it with the X. Songs added by autoplay are marked.
 */
@Composable
fun QueueSheet(state: PlaybackState, controller: PlayerController, onDismiss: () -> Unit) {
    val current = state.current ?: return
    val upcoming = state.queue.drop(state.index + 1)
    val autoplayOn = appContainer().preferences.preferences.collectAsStateWithLifecycle(null).value?.autoplay == true
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState, upcoming, keyOf = { it.uid }) { from, to ->
        controller.moveInQueue(state.index + 1 + from, state.index + 1 + to)
    }
    MuteifySheet(onDismiss) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f).navigationBarsPadding(),
        ) {
            item(key = "now-title") { SheetTitle(stringResource(R.string.now_playing)) }
            item(key = "now") { QueueRow(current, playing = true, onClick = {}) }
            item(key = "next-title") {
                SheetTitle(
                    when {
                        upcoming.isNotEmpty() && upcoming.all { it.suggested } -> stringResource(R.string.queue_up_next_autoplay)
                        upcoming.isNotEmpty() -> stringResource(R.string.queue_up_next)
                        state.repeat == RepeatMode.ALL -> stringResource(R.string.queue_up_next_restart)
                        autoplayOn -> stringResource(R.string.queue_up_next_similar)
                        else -> stringResource(R.string.queue_nothing_next)
                    },
                )
            }
            itemsIndexed(reorder.shown, key = { _, item -> item.uid }) { i, item ->
                QueueRow(
                    item,
                    playing = false,
                    onClick = { controller.skipTo(state.index + 1 + upcoming.indexOfFirst { it.uid == item.uid }) },
                    onRemove = { controller.removeFromQueue(state.index + 1 + upcoming.indexOfFirst { it.uid == item.uid }) },
                    modifier = reorder.itemModifier(this, item.uid),
                )
            }
        }
    }
}

@Composable
private fun QueueRow(
    item: QueueItem,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(enabled = !playing, onClick = onClick)
            .padding(start = Spacing.screen, end = Spacing.xs, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        GeneratedArtwork(
            seed = item.artist,
            label = item.title,
            modifier = Modifier.size(48.dp),
            cornerRadius = 6.dp,
            showLabel = false,
            imageUrl = item.artworkUrl,
        )
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (playing) MuteifyColors.Lime else MuteifyColors.OnMedia,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.suggested) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = stringResource(if (item.smart) R.string.shuffle_smart else R.string.queue_suggested),
                        tint = MuteifyColors.Lime,
                        modifier = Modifier.padding(end = 4.dp).size(14.dp),
                    )
                }
                Text(
                    item.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, stringResource(R.string.queue_remove), tint = MuteifyColors.TextSecondary)
            }
            Icon(
                Icons.Filled.DragHandle,
                contentDescription = stringResource(R.string.queue_drag),
                tint = MuteifyColors.TextSecondary,
                modifier = Modifier.padding(end = Spacing.sm),
            )
        }
    }
}
