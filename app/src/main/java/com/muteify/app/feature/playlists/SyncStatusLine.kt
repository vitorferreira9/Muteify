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
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.sync.SyncStatus

/** One line saying what the last resync with the source did. */
@Composable
fun SyncStatusLine(status: SyncStatus?, source: String, modifier: Modifier = Modifier) {
    val (text, color) = when (status) {
        null -> return
        SyncStatus.Running -> "Atualizando com o $source…" to MuteifyColors.TextSecondary
        SyncStatus.UpToDate -> "Em dia com o $source." to MuteifyColors.TextSecondary
        is SyncStatus.Updated -> changeText(status) to MuteifyColors.Lime
        is SyncStatus.Failed -> status.message to MuteifyColors.Error
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (status == SyncStatus.Running) {
            CircularProgressIndicator(Modifier.size(14.dp), color = MuteifyColors.Lime, strokeWidth = 2.dp)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun changeText(change: SyncStatus.Updated): String {
    val parts = buildList {
        if (change.added > 0) add(if (change.added == 1) "1 nova" else "${change.added} novas")
        if (change.removed > 0) add(if (change.removed == 1) "1 removida" else "${change.removed} removidas")
    }
    return if (parts.isEmpty()) "Ordem atualizada." else "Atualizada: ${parts.joinToString(", ")}."
}
