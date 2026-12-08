package com.muteify.app.core.playback

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.muteify.app.R

/** What kind of thing the music comes out of; picks the icon. */
enum class OutputKind { PHONE, HEADPHONES, SPEAKER, CAR, WATCH, OTHER }

/** A place the music can play: the phone itself or a connected (or paired) device. */
data class AudioOutput(
    val key: String,
    val name: String,
    val kind: OutputKind,
    val connected: Boolean,
)

/** Connected outputs, the one in use first; plus paired Bluetooth devices not connected now. */
data class AudioOutputs(val active: AudioOutput, val connected: List<AudioOutput>, val paired: List<AudioOutput>)

/** Whether Muteify may read Bluetooth device names ("Nearby devices", Android 12+). */
fun Context.hasBluetoothPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

/** The permission to request before listing Bluetooth devices, or null when none is needed. */
val BluetoothPermission: String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

/**
 * The audio outputs, kept current as devices connect and disconnect. [refreshKey] reads
 * them again, for example once the Bluetooth permission is granted.
 */
@Composable
fun rememberAudioOutputs(refreshKey: Any? = null): AudioOutputs {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    var outputs by remember(refreshKey) { mutableStateOf(readOutputs(context, audio)) }
    DisposableEffect(audio, refreshKey) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                outputs = readOutputs(context, audio)
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                outputs = readOutputs(context, audio)
            }
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
    return outputs
}

private fun phone(context: Context) =
    AudioOutput("phone", context.getString(R.string.output_this_phone), OutputKind.PHONE, connected = true)

/**
 * Media goes to the most recently connected external device, in Android's order:
 * Bluetooth, then wired or USB, then the phone's speaker.
 */
private fun readOutputs(context: Context, audio: AudioManager): AudioOutputs {
    val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val external = devices
        .filter { it.type in MediaOutputTypes }
        .sortedBy { MediaOutputTypes.indexOf(it.type) }
        .map { it.toOutput(context) }
        .distinctBy { it.key }
    val connected = external + phone(context)
    val connectedNames = external.map { it.name }.toSet()
    val paired = pairedBluetooth(context).filter { it.name !in connectedNames }
    return AudioOutputs(active = connected.first(), connected = connected, paired = paired)
}

/** Output types that play media, most preferred first. */
private val MediaOutputTypes = buildList {
    add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(AudioDeviceInfo.TYPE_BLE_BROADCAST)
    add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
    add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
    add(AudioDeviceInfo.TYPE_USB_HEADSET)
    add(AudioDeviceInfo.TYPE_USB_DEVICE)
    add(AudioDeviceInfo.TYPE_HDMI)
}

private fun AudioDeviceInfo.toOutput(context: Context): AudioOutput {
    val bluetooth = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    val label = productName?.toString()?.trim().orEmpty()
    val name = when {
        label.isNotEmpty() && !label.equals(Build.MODEL, ignoreCase = true) -> label
        bluetooth -> context.getString(R.string.output_bluetooth)
        type == AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        else -> context.getString(R.string.output_wired)
    }
    val kind = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> OutputKind.SPEAKER
        type == AudioDeviceInfo.TYPE_HDMI || type == AudioDeviceInfo.TYPE_USB_DEVICE -> OutputKind.OTHER
        else -> kindFromName(name) ?: OutputKind.HEADPHONES
    }
    return AudioOutput(key = "$type:$name", name = name, kind = kind, connected = true)
}

/** Bonded Bluetooth audio devices; empty without the permission or Bluetooth. */
@SuppressLint("MissingPermission")
private fun pairedBluetooth(context: Context): List<AudioOutput> {
    if (!context.hasBluetoothPermission()) return emptyList()
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
    val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
    return bonded.mapNotNull { device ->
        val major = device.bluetoothClass?.majorDeviceClass
        if (major != null && major != BluetoothClass.Device.Major.AUDIO_VIDEO && major != BluetoothClass.Device.Major.WEARABLE) {
            return@mapNotNull null
        }
        val name = runCatching { (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null) ?: device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val kind = when (device.bluetoothClass?.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> OutputKind.CAR
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> OutputKind.SPEAKER
            BluetoothClass.Device.WEARABLE_WRIST_WATCH -> OutputKind.WATCH
            else -> kindFromName(name) ?: OutputKind.HEADPHONES
        }
        AudioOutput(key = "bt:${device.address}", name = name, kind = kind, connected = false)
    }.sortedBy { it.name.lowercase() }
}

private fun kindFromName(name: String): OutputKind? {
    val n = name.lowercase()
    return when {
        listOf("car", "carro", "auto", "sync", "uconnect", "multimedia").any { it in n } -> OutputKind.CAR
        listOf("speaker", "jbl", "flip", "charge", "boom", "soundlink", "echo", "caixa", "bar").any { it in n } -> OutputKind.SPEAKER
        listOf("buds", "pods", "fone", "head", "ear", "wh-", "wf-").any { it in n } -> OutputKind.HEADPHONES
        else -> null
    }
}

/**
 * Opens Android's media output switcher, where the user moves the music to another
 * connected device. Falls back to the Bluetooth settings where there is none.
 */
fun Context.openOutputSwitcher() {
    if (!SystemOutputSwitcherDialogController.showDialog(this)) openBluetoothSettings()
}

/** Bluetooth settings, to connect a paired device: apps cannot connect one themselves. */
fun Context.openBluetoothSettings() {
    startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
