package com.muteify.app.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muteify.app.R

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xxl, horizontal = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MuteifyColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MuteifyColors.Lavender, modifier = Modifier.size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MuteifyColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            PrimaryButton(actionLabel, onAction, Modifier.padding(top = Spacing.sm))
        }
    }
}

/** The app's progress spinner: lime, with a stroke that suits its size. */
@Composable
fun LoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp? = null,
    color: Color = MuteifyColors.Lime,
) {
    val stroke = if (size != null && size <= 24.dp) 2.dp else 3.dp
    CircularProgressIndicator(
        modifier = if (size != null) modifier.size(size) else modifier,
        color = color,
        strokeWidth = stroke,
    )
}

/** A spinner centered in a list, while a section loads. */
@Composable
fun LoadingRow(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
        LoadingSpinner()
    }
}

/** A short error under the thing that failed. */
@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.Error, modifier = modifier)
}

/** Lime equalizer that marks the song or playlist playing now. */
@Composable
fun PlayingIndicator(modifier: Modifier = Modifier) {
    Icon(
        Icons.Filled.GraphicEq,
        contentDescription = stringResource(R.string.now_playing),
        tint = MuteifyColors.Lime,
        modifier = modifier.size(width = 24.dp, height = 16.dp),
    )
}

@Composable
fun FullScreenMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MuteifyColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}
