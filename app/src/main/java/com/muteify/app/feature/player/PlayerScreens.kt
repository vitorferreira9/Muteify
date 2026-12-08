package com.muteify.app.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerStatus

/** Size the off-screen player is laid out at; the IFrame refuses to start when smaller. */
internal val MinPlayerSize = 200.dp

@Composable
internal fun PlayPauseIcon(
    state: PlaybackState,
    onClick: () -> Unit,
    size: Int,
    container: Color = MuteifyColors.Lime,
    content: Color = MuteifyColors.OnLime,
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (state.status == PlayerStatus.RESOLVING || state.status == PlayerStatus.BUFFERING) {
            CircularProgressIndicator(Modifier.size((size / 2).dp), color = content, strokeWidth = 2.dp)
        } else {
            Icon(
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(if (state.isPlaying) R.string.action_pause else R.string.action_play),
                tint = content,
                modifier = Modifier.size((size / 2).dp),
            )
        }
    }
}
