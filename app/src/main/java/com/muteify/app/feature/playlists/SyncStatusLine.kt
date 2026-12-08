package com.muteify.app.feature.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.asString
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.sync.SyncStatus

/** One line saying what the last resync with the source did. */
@Composable
fun SyncStatusLine(status: SyncStatus?, source: String, modifier: Modifier = Modifier) {
    val (text, color) = when (status) {
        null -> return
        SyncStatus.Running -> stringResource(R.string.sync_running, source) to MuteifyColors.TextSecondary
        SyncStatus.UpToDate -> stringResource(R.string.sync_up_to_date, source) to MuteifyColors.TextSecondary
        is SyncStatus.Updated -> changeText(status) to MuteifyColors.Lime
        is SyncStatus.Failed -> status.message.asString() to MuteifyColors.Error
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (status == SyncStatus.Running) {
            CircularProgressIndicator(Modifier.size(14.dp), color = MuteifyColors.Lime, strokeWidth = 2.dp)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

@Composable
private fun changeText(change: SyncStatus.Updated): String {
    val parts = buildList {
        if (change.added > 0) add(pluralStringResource(R.plurals.sync_added, change.added, change.added))
        if (change.removed > 0) add(pluralStringResource(R.plurals.sync_removed, change.removed, change.removed))
    }
    return if (parts.isEmpty()) stringResource(R.string.sync_reordered) else stringResource(R.string.sync_updated, parts.joinToString(", "))
}
