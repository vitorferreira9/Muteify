package com.muteify.app.core.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.muteify.app.R
import com.muteify.app.core.playback.ShuffleMode

/** The shuffle arrows; Smart Shuffle trades an arm for a sparkle, as on Spotify. */
@Composable
fun shufflePainter(mode: ShuffleMode): Painter =
    if (mode == ShuffleMode.SMART) painterResource(R.drawable.ic_shuffle_smart) else rememberVectorPainter(Icons.Filled.Shuffle)

/** What tapping the shuffle button does next: off, then shuffle, then Smart Shuffle. */
@Composable
fun shuffleActionLabel(mode: ShuffleMode): String = stringResource(
    when (mode) {
        ShuffleMode.OFF -> R.string.shuffle_on
        ShuffleMode.ON -> R.string.shuffle_smart_on
        ShuffleMode.SMART -> R.string.shuffle_off
    },
)
