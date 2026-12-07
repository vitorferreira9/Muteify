package com.muteify.app.feature.player

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import kotlinx.coroutines.delay

private val Durations = listOf(5, 15, 30, 45, 60, 90)

/**
 * Moon button under the controls: sets a timer that pauses the music. While one is on it
 * turns lime and shows the minutes left, or "Fim" when it stops at the end of the song.
 */
@Composable
fun SleepTimerButton(state: PlaybackState, controller: PlayerController, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val minutesLeft by produceState<Int?>(null, state.sleepAt) {
        val at = state.sleepAt
        while (at != null) {
            value = (((at - SystemClock.elapsedRealtime()).coerceAtLeast(0) + 59_999) / 60_000).toInt()
            delay(1_000)
        }
        value = null
    }
    val on = state.sleepTimerOn
    val tint = if (on) MuteifyColors.Lime else Color.White.copy(alpha = 0.85f)
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .clickable { open = true }
            .padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(
            Icons.Outlined.Bedtime,
            contentDescription = if (on) "Timer para dormir ligado" else "Timer para dormir",
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        val label = when {
            state.sleepAtEndOfTrack -> "Fim"
            minutesLeft != null -> "$minutesLeft min"
            else -> null
        }
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
    }
    if (open) SleepTimerSheet(state, controller, onDismiss = { open = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerSheet(state: PlaybackState, controller: PlayerController, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MuteifyColors.SurfaceHigh,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Spacing.lg)) {
            Text(
                "Timer para dormir",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            )
            Durations.forEach { minutes ->
                Option(if (minutes < 60) "$minutes minutos" else if (minutes == 60) "1 hora" else "1 hora e 30 minutos") {
                    controller.setSleepTimer(minutes)
                    onDismiss()
                }
            }
            Option("Fim da música", selected = state.sleepAtEndOfTrack) {
                controller.sleepAtEndOfTrack()
                onDismiss()
            }
            if (state.sleepTimerOn) {
                Option("Desligar timer", color = MuteifyColors.Error) {
                    controller.cancelSleepTimer()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun Option(label: String, selected: Boolean = false, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (selected) MuteifyColors.Lime else color, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Outlined.Check, null, tint = MuteifyColors.Lime)
    }
}
