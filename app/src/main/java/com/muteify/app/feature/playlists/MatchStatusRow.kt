package com.muteify.app.feature.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SecondaryButton
import com.muteify.app.core.design.Spacing

/** How many tracks of a playlist have a playback source. */
data class MatchProgress(val total: Int, val resolved: Int, val matched: Int, val running: Boolean) {
    val missing: Int get() = resolved - matched
}

@Composable
fun MatchStatusRow(progress: MatchProgress, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (progress.total == 0) return
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MuteifyColors.Surface)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (progress.running) {
                CircularProgressIndicator(Modifier.size(16.dp), color = MuteifyColors.Lime, strokeWidth = 2.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (progress.running) {
                        "Procurando no YouTube Music… ${progress.resolved} de ${progress.total}"
                    } else {
                        "${progress.matched} de ${progress.total} prontas para tocar"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                if (!progress.running && progress.missing > 0) {
                    Text(
                        if (progress.missing == 1) "1 não foi encontrada com segurança." else "${progress.missing} não foram encontradas com segurança.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuteifyColors.TextSecondary,
                    )
                }
            }
            if (!progress.running && progress.missing > 0) {
                SecondaryButton("Tentar de novo", onClick = onRetry)
            }
        }
        if (progress.running) {
            LinearProgressIndicator(
                progress = { progress.resolved.toFloat() / progress.total },
                modifier = Modifier.fillMaxWidth(),
                color = MuteifyColors.Lime,
                trackColor = MuteifyColors.SurfaceHigh,
            )
        }
    }
}
