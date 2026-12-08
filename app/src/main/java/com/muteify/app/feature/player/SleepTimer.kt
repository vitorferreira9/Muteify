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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.SheetTitle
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
    val tint = if (on) MuteifyColors.Lime else MuteifyColors.OnMediaStrong
    Row(
        modifier
            .clip(Corners.Pill)
            .clickable { open = true }
            .padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(
            Icons.Outlined.Bedtime,
            contentDescription = stringResource(if (on) R.string.sleep_timer_on else R.string.sleep_timer),
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        val label = when {
            state.sleepAtEndOfTrack -> stringResource(R.string.sleep_end_short)
            else -> minutesLeft?.let { stringResource(R.string.sleep_minutes_short, it) }
        }
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
    }
    if (open) SleepTimerSheet(state, controller, onDismiss = { open = false })
}

@Composable
private fun SleepTimerSheet(state: PlaybackState, controller: PlayerController, onDismiss: () -> Unit) {
    MuteifySheet(onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Spacing.lg)) {
            SheetTitle(stringResource(R.string.sleep_timer))
            Durations.forEach { minutes ->
                SheetOption(durationLabel(minutes), onClick = {
                    controller.setSleepTimer(minutes)
                    onDismiss()
                })
            }
            SheetOption(stringResource(R.string.sleep_end_of_track), selected = state.sleepAtEndOfTrack, onClick = {
                controller.sleepAtEndOfTrack()
                onDismiss()
            })
            if (state.sleepTimerOn) {
                SheetOption(stringResource(R.string.sleep_off), color = MuteifyColors.Error, onClick = {
                    controller.cancelSleepTimer()
                    onDismiss()
                })
            }
        }
    }
}

/** "5 minutes", "1 hour", "1 hour and 30 minutes". */
@Composable
private fun durationLabel(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    val hourText = pluralStringResource(R.plurals.hours, hours, hours)
    return when {
        hours == 0 -> pluralStringResource(R.plurals.minutes, minutes, minutes)
        rest == 0 -> hourText
        else -> stringResource(R.string.sleep_hours_minutes, hourText, pluralStringResource(R.plurals.minutes, rest, rest))
    }
}
