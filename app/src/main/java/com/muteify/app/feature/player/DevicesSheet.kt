package com.muteify.app.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.muteify.app.R
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetOption
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.playback.AudioOutput
import com.muteify.app.core.playback.AudioOutputs
import com.muteify.app.core.playback.BluetoothPermission
import com.muteify.app.core.playback.OutputKind
import com.muteify.app.core.playback.hasBluetoothPermission
import com.muteify.app.core.playback.openBluetoothSettings
import com.muteify.app.core.playback.openOutputSwitcher
import com.muteify.app.core.playback.rememberAudioOutputs

/**
 * "Where is it playing?" button under the controls: the phone icon when the music plays
 * here, the device name in lime when it goes to headphones, a speaker or a car. Opens
 * [DevicesSheet]; the first tap asks for the Bluetooth permission, as Spotify does.
 * [compact] shows only the icon (lime when away from the phone), for the mini player.
 */
@Composable
fun DevicesButton(modifier: Modifier = Modifier, compact: Boolean = false) {
    val context = LocalContext.current
    var permissionVersion by rememberSaveable { mutableIntStateOf(0) }
    val outputs = rememberAudioOutputs(refreshKey = permissionVersion)
    var open by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        permissionVersion++
        open = true
    }
    // After two refusals Android stops asking: the app's settings page is the only way left.
    val requestPermission: () -> Unit = {
        val activity = context.findActivity()
        val blocked = denied && BluetoothPermission != null && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, BluetoothPermission)
        if (blocked) context.openAppSettings() else BluetoothPermission?.let(askPermission::launch) ?: Unit
    }
    val active = outputs.active
    val external = active.kind != OutputKind.PHONE
    Row(
        modifier
            .clip(Corners.Pill)
            .clickable {
                if (BluetoothPermission != null && !context.hasBluetoothPermission()) {
                    askPermission.launch(BluetoothPermission)
                } else {
                    open = true
                }
            }
            .padding(if (compact) 10.dp else Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            if (external) active.kind.icon else Icons.Filled.DevicesOther,
            contentDescription = stringResource(R.string.devices_description, active.name),
            tint = if (external) MuteifyColors.Lime else MuteifyColors.OnMediaStrong,
            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
        )
        if (external && !compact) {
            Text(
                active.name,
                style = MaterialTheme.typography.labelLarge,
                color = MuteifyColors.Lime,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp),
            )
        }
    }
    if (open) {
        DevicesSheet(
            outputs,
            hasPermission = context.hasBluetoothPermission(),
            onRequestPermission = requestPermission,
            onDismiss = { open = false },
        )
    }
}

/**
 * Where the music plays and where else it can go. Android only lets the system move
 * media between connected devices, so choosing one opens its output switcher; a paired
 * device that is not connected opens the Bluetooth settings.
 */
@Composable
private fun DevicesSheet(
    outputs: AudioOutputs,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    MuteifySheet(onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = Spacing.lg),
        ) {
            SheetTitle(stringResource(R.string.devices_playing_on))
            OutputRow(outputs.active, subtitle = stringResource(R.string.now_playing), active = true, onClick = null)

            val others = outputs.connected.drop(1)
            if (others.isNotEmpty()) {
                SheetTitle(stringResource(R.string.devices_connected))
                others.forEach { output ->
                    OutputRow(output, subtitle = stringResource(R.string.devices_tap_to_play), active = false, onClick = { context.openOutputSwitcher() })
                }
            }
            SheetOption(stringResource(R.string.devices_switch_output), icon = Icons.Filled.SwapHoriz, onClick = { context.openOutputSwitcher() })

            if (outputs.paired.isNotEmpty()) {
                SheetTitle(stringResource(R.string.devices_paired))
                outputs.paired.forEach { output ->
                    OutputRow(output, subtitle = stringResource(R.string.devices_tap_to_connect), active = false, onClick = { context.openBluetoothSettings() })
                }
            }
            if (!hasPermission) PermissionCard(onRequestPermission)
            SheetOption(stringResource(R.string.devices_bluetooth_settings), icon = Icons.Filled.Bluetooth, onClick = { context.openBluetoothSettings() })
        }
    }
}

@Composable
private fun OutputRow(output: AudioOutput, subtitle: String, active: Boolean, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val tint = if (active) MuteifyColors.Lime else MuteifyColors.OnMedia
        Icon(
            output.kind.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(44.dp)
                .background((if (active) MuteifyColors.Lime else MuteifyColors.OnMedia).copy(alpha = 0.12f), CircleShape)
                .padding(10.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(output.name, style = MaterialTheme.typography.titleSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MuteifyColors.TextSecondary)
    }
}


@Composable
private fun PermissionCard(onRequestPermission: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
            .fillMaxWidth()
            .background(MuteifyColors.LimeDeep.copy(alpha = 0.22f), Corners.Panel)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(stringResource(R.string.devices_permission_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.devices_permission_message),
            style = MaterialTheme.typography.bodySmall,
            color = MuteifyColors.TextSecondary,
        )
        TextButton(onClick = onRequestPermission) { Text(stringResource(R.string.action_allow), color = MuteifyColors.Lime) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private val OutputKind.icon: ImageVector
    get() = when (this) {
        OutputKind.PHONE -> Icons.Filled.PhoneAndroid
        OutputKind.HEADPHONES -> Icons.Filled.Headphones
        OutputKind.SPEAKER -> Icons.Filled.Speaker
        OutputKind.CAR -> Icons.Filled.DirectionsCar
        OutputKind.WATCH -> Icons.Filled.Watch
        OutputKind.OTHER -> Icons.Filled.Bluetooth
    }
