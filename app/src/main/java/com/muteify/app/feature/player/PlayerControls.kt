package com.muteify.app.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.shuffleActionLabel
import com.muteify.app.core.design.shufflePainter
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.RepeatMode


@Composable
internal fun Controls(
    state: PlaybackState,
    controller: PlayerController,
    modifier: Modifier = Modifier,
    playSize: Int = 72,
    iconSize: Int = 40,
    showModes: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showModes) ModeButton(shufflePainter(state.shuffleMode), shuffleActionLabel(state.shuffleMode), active = state.shuffle, onClick = controller::cycleShuffle)
        IconButton(onClick = controller::previous, modifier = Modifier.size((iconSize + 16).dp)) {
            Icon(Icons.Filled.SkipPrevious, stringResource(R.string.action_previous), tint = MuteifyColors.OnMedia, modifier = Modifier.size(iconSize.dp))
        }
        PlayPauseIcon(state, controller::toggle, size = playSize, container = MuteifyColors.OnMedia, content = Color.Black)
        IconButton(onClick = controller::next, enabled = state.hasNext, modifier = Modifier.size((iconSize + 16).dp)) {
            Icon(
                Icons.Filled.SkipNext,
                stringResource(R.string.action_next),
                tint = if (state.hasNext) MuteifyColors.OnMedia else MuteifyColors.OnMediaDisabled,
                modifier = Modifier.size(iconSize.dp),
            )
        }
        if (showModes) ModeButton(
            rememberVectorPainter(if (state.repeat == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat),
            when (state.repeat) {
                RepeatMode.OFF -> stringResource(R.string.repeat_off)
                RepeatMode.ALL -> stringResource(R.string.repeat_all)
                RepeatMode.ONE -> stringResource(R.string.repeat_one)
            },
            active = state.repeat != RepeatMode.OFF,
            onClick = controller::cycleRepeat,
        )
    }
}

/** Shuffle and repeat: lime with a dot underneath when on. */
@Composable
private fun ModeButton(icon: Painter, label: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, label, tint = if (active) MuteifyColors.Lime else MuteifyColors.OnMedia, modifier = Modifier.size(26.dp))
            Box(
                Modifier
                    .padding(top = 3.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (active) MuteifyColors.Lime else Color.Transparent),
            )
        }
    }
}

/** Thin bar with a round thumb; tap or drag to seek. Right label shows time left. */
@Composable
internal fun SeekBar(state: PlaybackState, controller: PlayerController, modifier: Modifier = Modifier) {
    val duration = state.durationMs.takeIf { it > 0 } ?: state.current?.durationMs ?: 0L
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val seek = { f: Float -> if (duration > 0) controller.seekTo((f * duration).toLong()) }
    Column(modifier.fillMaxWidth()) {
        val seekLabel = stringResource(R.string.seek_action)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress(seekLabel) { seek(it.coerceIn(0f, 1f)); true }
                }
                .pointerInput(duration) {
                    detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let(seek)
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                        onHorizontalDrag = { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val track = Modifier.height(4.dp).clip(CircleShape)
            Box(track.fillMaxWidth().background(MuteifyColors.OnMediaDisabled))
            Box(track.fillMaxWidth(fraction).background(MuteifyColors.OnMedia))
            Box(
                Modifier
                    .offset(x = maxWidth * fraction - 7.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MuteifyColors.OnMedia),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatDuration((fraction * duration).toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MuteifyColors.OnMediaSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "-" + formatDuration(duration - (fraction * duration).toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MuteifyColors.OnMediaSecondary,
            )
        }
    }
}
