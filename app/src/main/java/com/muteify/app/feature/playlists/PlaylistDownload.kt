package com.muteify.app.feature.playlists

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.download.AudioQuality
import com.muteify.app.data.download.PlaylistDownloadStatus

/**
 * The playlist's download button, in three looks: an outlined arrow (not downloaded), a ring
 * filling up around a stop square (downloading), and a lime disc (all downloaded).
 */
@Composable
fun DownloadButton(status: PlaylistDownloadStatus, onClick: () -> Unit) {
    val progress by animateFloatAsState(status.progress, label = "download progress")
    IconButton(onClick = onClick) {
        when {
            status.downloading -> Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(26.dp),
                    color = MuteifyColors.Lime,
                    trackColor = MuteifyColors.SurfaceHighest,
                    strokeWidth = 2.5.dp,
                    strokeCap = StrokeCap.Round,
                )
                Icon(
                    Icons.Filled.Stop,
                    stringResource(R.string.download_downloading, (progress * 100).toInt()),
                    tint = MuteifyColors.Lime,
                    modifier = Modifier.size(12.dp),
                )
            }
            status.complete -> Box(
                Modifier.size(26.dp).clip(CircleShape).background(MuteifyColors.Lime),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ArrowDownward,
                    stringResource(R.string.download_downloaded),
                    tint = MuteifyColors.OnLime,
                    modifier = Modifier.size(18.dp),
                )
            }
            else -> Icon(
                Icons.Outlined.ArrowCircleDown,
                stringResource(R.string.download_action),
                tint = MuteifyColors.TextSecondary,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Progress, or what is on the device, under the playlist's actions; nothing when not kept. */
@Composable
fun DownloadStatusLine(status: PlaylistDownloadStatus, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (!status.kept) return
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, status.bytes)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val text = when {
            status.downloading && status.done == 0 && status.progress == 0f -> stringResource(R.string.download_status_preparing)
            status.downloading -> stringResource(R.string.download_status_progress, status.done, status.total, size)
            else -> stringResource(R.string.download_status_done, songCount(status.done), size)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (status.complete) MuteifyColors.Lime else MuteifyColors.TextSecondary,
            )
            if (status.failed > 0 && !status.downloading) {
                Text(
                    "· " + pluralStringResource(R.plurals.download_failed_count, status.failed, status.failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextTertiary,
                )
                Text(
                    stringResource(R.string.download_retry),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.Lime,
                    modifier = Modifier.clickable(onClick = onRetry),
                )
            }
        }
        if (status.downloading) {
            val progress by animateFloatAsState(status.progress, label = "download line")
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = MuteifyColors.Lime,
                trackColor = MuteifyColors.SurfaceHighest,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
    }
}

/**
 * Asks the quality before downloading: one tap on a quality starts it. Each line shows the
 * rough size of the whole playlist at that quality, from its total duration.
 */
@Composable
fun DownloadQualitySheet(totalDurationMs: Long, onDismiss: () -> Unit, onPick: (AudioQuality) -> Unit) {
    val context = LocalContext.current
    MuteifySheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.download_title))
        Text(
            stringResource(R.string.download_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MuteifyColors.TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.sm),
        )
        AudioQuality.entries.forEach { quality ->
            val recommended = quality == AudioQuality.DEFAULT
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(quality) }
                    .padding(horizontal = Spacing.screen, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (recommended) MuteifyColors.Lime else MuteifyColors.SurfaceHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ArrowDownward,
                        null,
                        tint = if (recommended) MuteifyColors.OnLime else MuteifyColors.LimeSoft,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(quality.label), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(quality.description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MuteifyColors.TextSecondary,
                    )
                }
                if (totalDurationMs > 0) {
                    Text(
                        stringResource(R.string.download_estimate, Formatter.formatShortFileSize(context, quality.estimateBytes(totalDurationMs))),
                        style = MaterialTheme.typography.labelMedium,
                        color = MuteifyColors.TextTertiary,
                    )
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().padding(bottom = Spacing.md))
    }
}

/** Confirms deleting a playlist's downloaded songs (also how a running download is stopped). */
@Composable
fun RemoveDownloadDialog(playlistName: String, status: PlaylistDownloadStatus, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val size = Formatter.formatShortFileSize(LocalContext.current, status.bytes)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.download_remove_title)) },
        text = { Text(stringResource(R.string.download_remove_message, playlistName, size)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.download_remove_action), color = MuteifyColors.Error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MuteifyColors.SurfaceHigh,
    )
}
