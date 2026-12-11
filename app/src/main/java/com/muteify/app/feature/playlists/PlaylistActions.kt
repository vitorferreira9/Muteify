package com.muteify.app.feature.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.shuffleActionLabel
import com.muteify.app.core.design.shufflePainter
import com.muteify.app.core.playback.ShuffleMode

/**
 * Action row under the playlist header: secondary actions ([leading]) on the left, shuffle and
 * the round play/pause on the right, like mobile music apps.
 */
@Composable
fun PlaylistActions(
    playingThis: Boolean,
    isPlaying: Boolean,
    shuffle: ShuffleMode,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
) {
    val showPause = playingThis && isPlaying
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        leading()
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onShuffle, modifier = Modifier.size(48.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val on = shuffle != ShuffleMode.OFF
                Icon(
                    shufflePainter(shuffle),
                    contentDescription = shuffleActionLabel(shuffle),
                    tint = if (on) MuteifyColors.Lime else MuteifyColors.TextSecondary,
                    modifier = Modifier.size(28.dp),
                )
                Box(
                    Modifier
                        .padding(top = 3.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (on) MuteifyColors.Lime else Color.Transparent),
                )
            }
        }
        Box(
            Modifier
                .padding(start = Spacing.sm)
                .size(56.dp)
                .alpha(if (canPlay) 1f else 0.4f)
                .clip(CircleShape)
                .background(MuteifyColors.Lime)
                .clickable(enabled = canPlay, onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (showPause) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(if (showPause) R.string.playlist_pause else R.string.playlist_play),
                tint = MuteifyColors.OnLime,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}
