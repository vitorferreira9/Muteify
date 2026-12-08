package com.muteify.app.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.update.Release
import com.muteify.app.data.update.UpdateState

/**
 * Offers a downloaded update over whatever screen is open. Also shown when Android could
 * install it silently: that only happens with the app in the background and nothing
 * playing, which may take days for someone who leaves the music on. "Depois" hides it
 * until the app process starts again.
 */
@Composable
fun UpdateDialog() {
    val updater = appContainer().updater
    val state by updater.state.collectAsStateWithLifecycle()
    val ready = state as? UpdateState.Ready ?: return
    var dismissed by rememberSaveable { mutableStateOf<String?>(null) }
    if (dismissed == ready.release.version) return
    // Re-read when the window gets focus back from the system page that grants the
    // install permission (in split or freeform windows the activity never pauses).
    val focused = LocalWindowInfo.current.isWindowFocused
    val canInstall = remember(focused) { updater.canInstall() }

    AlertDialog(
        onDismissRequest = { dismissed = ready.release.version },
        containerColor = MuteifyColors.SurfaceHigh,
        title = { Text(stringResource(R.string.update_new_version, ready.release.version)) },
        text = { ReleaseNotes(ready.release, permissionNeeded = !canInstall) },
        confirmButton = {
            TextButton(onClick = { if (updater.canInstall()) updater.installNow() else updater.openInstallPermission() }) {
                Text(stringResource(if (canInstall) R.string.update_action else R.string.action_allow), color = MuteifyColors.Lime)
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissed = ready.release.version }) {
                Text(stringResource(R.string.update_later), color = MuteifyColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun ReleaseNotes(release: Release, permissionNeeded: Boolean) {
    Column(
        Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            stringResource(R.string.update_ready_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MuteifyColors.TextSecondary,
        )
        release.notes.take(MAX_NOTES).forEach { note ->
            Text("• $note", style = MaterialTheme.typography.bodyMedium)
        }
        if (permissionNeeded) {
            Text(
                stringResource(R.string.update_permission_message),
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextTertiary,
            )
        }
    }
}

private const val MAX_NOTES = 8
