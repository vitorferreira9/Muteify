package com.muteify.app.feature.settings

import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.BuildConfig
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.appViewModel
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.AppLanguage
import com.muteify.app.core.common.AppLocale
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.playlistCount
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.ProfileAvatar
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.SingleChoiceDialog
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.download.DownloadStorage
import com.muteify.app.data.update.UpdateState
import com.muteify.app.feature.common.NameDialog
import com.muteify.app.navigation.BottomBarClearance

@Composable
fun SettingsScreen() {
    val viewModel = appViewModel { SettingsViewModel(it.preferences, it.library, it.downloads) }
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    var confirmingClear by rememberSaveable { mutableStateOf(false) }
    val prefs by viewModel.state.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val loaded = prefs ?: return
    var editingName by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(R.string.settings_download_clear)) },
            text = {
                Text(stringResource(R.string.settings_download_clear_message, Formatter.formatShortFileSize(LocalContext.current, storage.bytes)))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingClear = false
                    viewModel.removeAllDownloads()
                }) { Text(stringResource(R.string.download_remove_action), color = MuteifyColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmingClear = false }) { Text(stringResource(R.string.action_cancel)) } },
            containerColor = MuteifyColors.SurfaceHigh,
        )
    }
    if (editingName) {
        NameDialog(
            title = stringResource(R.string.settings_your_name),
            placeholder = stringResource(R.string.settings_name_hint),
            confirmLabel = stringResource(R.string.action_save),
            initial = loaded.displayName,
            onDismiss = { editingName = false },
        ) {
            editingName = false
            viewModel.saveName(it)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.screen)
            .padding(BottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        ScreenTitle(stringResource(R.string.nav_settings))
        val statsText = stats?.let { (playlists, favorites) ->
            metaLine(playlistCount(playlists), pluralStringResource(R.plurals.favorite_count, favorites, favorites))
        }.orEmpty()
        ProfileCard(loaded.displayName, statsText, onEdit = { editingName = true })

        SectionLabel(stringResource(R.string.settings_general))
        SettingsGroup { LanguageRow() }

        SectionLabel(stringResource(R.string.settings_playback))
        SettingsGroup {
            SettingRow(
                icon = Icons.Outlined.MusicNote,
                title = stringResource(R.string.settings_audio_source),
                subtitle = stringResource(loaded.playbackProvider.description),
                trailing = { ValueText(loaded.playbackProvider.label) },
            )
            GroupDivider()
            SettingRow(
                icon = Icons.Outlined.Radio,
                title = stringResource(R.string.settings_autoplay),
                subtitle = stringResource(R.string.settings_autoplay_subtitle),
                checked = loaded.autoplay,
                onCheckedChange = viewModel::setAutoplay,
            )
        }

        DownloadsGroup(
            storage = storage,
            wifiOnly = loaded.downloadWifiOnly,
            onWifiOnly = viewModel::setDownloadWifiOnly,
            onClear = { confirmingClear = true },
        )

        UpdatesGroup(autoUpdate = loaded.autoUpdate, onAutoUpdate = viewModel::setAutoUpdate)

        SectionLabel(stringResource(R.string.settings_privacy))
        SettingsGroup {
            SettingRow(
                icon = Icons.Outlined.Lock,
                title = stringResource(R.string.settings_local_title),
                subtitle = stringResource(R.string.settings_local_subtitle),
            )
        }

        SectionLabel(stringResource(R.string.settings_about))
        SettingsGroup {
            SettingRow(Icons.Outlined.Info, stringResource(R.string.settings_version), trailing = { ValueText(BuildConfig.VERSION_NAME) })
            GroupDivider()
            SettingRow(
                icon = Icons.Outlined.Code,
                title = stringResource(R.string.settings_source_code),
                subtitle = "github.com/${AppInfo.REPOSITORY}",
                onClick = { uriHandler.openUri(AppInfo.REPOSITORY_URL) },
                trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = MuteifyColors.TextTertiary, modifier = Modifier.size(18.dp)) },
            )
            GroupDivider()
            SettingRow(Icons.Outlined.TextFields, stringResource(R.string.settings_typography), subtitle = "Plus Jakarta Sans · SIL OFL 1.1")
        }
    }
}

/** Offline playlists: what they weigh, the network rule, and removing everything. */
@Composable
private fun DownloadsGroup(storage: DownloadStorage, wifiOnly: Boolean, onWifiOnly: (Boolean) -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    SectionLabel(stringResource(R.string.settings_downloads))
    SettingsGroup {
        StorageSummary(storage)
        storage.playlists.forEach { playlist ->
            GroupDivider()
            SettingRow(
                icon = Icons.AutoMirrored.Outlined.QueueMusic,
                title = playlist.name,
                subtitle = songCount(playlist.songs),
                trailing = { ValueText(Formatter.formatShortFileSize(context, playlist.bytes)) },
            )
        }
        GroupDivider()
        SettingRow(
            icon = Icons.Outlined.Wifi,
            title = stringResource(R.string.settings_download_wifi),
            subtitle = stringResource(R.string.settings_download_wifi_subtitle),
            checked = wifiOnly,
            onCheckedChange = onWifiOnly,
        )
        if (storage.songs > 0) {
            GroupDivider()
            SettingRow(
                icon = Icons.Outlined.DeleteOutline,
                title = stringResource(R.string.settings_download_clear),
                onClick = onClear,
            )
        }
    }
}

/**
 * The total downloads weigh, large, with a bar of how much of the space still free they
 * take, and the song count and free space under it.
 */
@Composable
private fun StorageSummary(storage: DownloadStorage) {
    val context = LocalContext.current
    val share = if (storage.bytes + storage.freeBytes > 0) storage.bytes.toFloat() / (storage.bytes + storage.freeBytes) else 0f
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                Formatter.formatShortFileSize(context, storage.bytes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MuteifyColors.Lime,
            )
            Text(
                stringResource(R.string.settings_download_used),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MuteifyColors.SurfaceHighest)) {
            // At least a sliver, so a few MB still show as something.
            Box(
                Modifier
                    .fillMaxWidth(if (storage.bytes > 0) share.coerceIn(0.02f, 1f) else 0f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MuteifyColors.Lime),
            )
        }
        Text(
            metaLine(songCount(storage.songs), stringResource(R.string.settings_download_free, Formatter.formatShortFileSize(context, storage.freeBytes))),
            style = MaterialTheme.typography.bodySmall,
            color = MuteifyColors.TextSecondary,
        )
    }
}

/** Avatar, name and library counts; the pencil renames. */
@Composable
private fun ProfileCard(name: String, stats: String, onEdit: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(onClick = onEdit)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(name, size = 64.dp)
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(
                name.ifBlank { stringResource(R.string.settings_set_name) },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stats.isNotEmpty()) {
                Text(stats, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
            }
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Edit, stringResource(R.string.settings_edit_name), tint = MuteifyColors.TextSecondary)
        }
    }
}

@Composable
private fun UpdatesGroup(autoUpdate: Boolean, onAutoUpdate: (Boolean) -> Unit) {
    val updater = appContainer().updater
    if (!updater.enabled) return
    val state by updater.state.collectAsStateWithLifecycle()
    SectionLabel(stringResource(R.string.settings_updates))
    SettingsGroup {
        SettingRow(
            icon = Icons.Outlined.Autorenew,
            title = stringResource(R.string.settings_auto_update),
            subtitle = stringResource(R.string.settings_auto_update_subtitle),
            checked = autoUpdate,
            onCheckedChange = onAutoUpdate,
        )
        GroupDivider()
        val busy = state == UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
        val ready = state as? UpdateState.Ready
        SettingRow(
            icon = Icons.Outlined.SystemUpdate,
            title = when {
                ready != null -> stringResource(R.string.update_install_version, ready.release.version)
                busy -> stringResource(R.string.update_updating)
                else -> stringResource(R.string.update_check)
            },
            subtitle = updateStatus(state),
            onClick = when {
                busy -> null
                ready != null -> { { if (updater.canInstall()) updater.installNow() else updater.openInstallPermission() } }
                else -> updater::checkNow
            },
            highlight = ready != null,
            trailing = { if (busy) LoadingSpinner(size = 20.dp) },
        )
    }
}

@Composable
private fun updateStatus(state: UpdateState): String = when (state) {
    UpdateState.Idle -> stringResource(R.string.update_status_idle, BuildConfig.VERSION_NAME)
    UpdateState.Checking -> stringResource(R.string.update_status_checking)
    UpdateState.UpToDate -> stringResource(R.string.update_status_up_to_date, BuildConfig.VERSION_NAME)
    is UpdateState.Downloading -> stringResource(R.string.update_status_downloading, state.release.version, (state.progress * 100).toInt())
    is UpdateState.Ready -> stringResource(R.string.update_status_ready, state.release.version)
    is UpdateState.Installing -> stringResource(R.string.update_status_installing, state.release.version)
    is UpdateState.Failed -> state.message.asString()
}

/** The app's language; picking one recreates the screen in it. */
@Composable
private fun LanguageRow() {
    val activity = LocalActivity.current ?: return
    val current = remember { AppLocale.current(activity) }
    var picking by rememberSaveable { mutableStateOf(false) }
    SettingRow(
        icon = Icons.Outlined.Language,
        title = stringResource(R.string.settings_language),
        onClick = { picking = true },
        trailing = { ValueText(stringResource(current.label)) },
    )
    if (!picking) return
    SingleChoiceDialog(
        title = stringResource(R.string.settings_language),
        options = AppLanguage.entries,
        selected = current,
        label = { stringResource(it.label) },
        onSelect = { language ->
            picking = false
            if (language != current) AppLocale.set(activity, language)
        },
        onDismiss = { picking = false },
    )
}

/** Small heading above a group, in pale lime. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MuteifyColors.LimeSoft,
        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.lg, bottom = Spacing.xs),
    )
}

/** Rounded panel that holds rows of one section. */
@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface),
    ) { content() }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(Modifier.padding(start = 68.dp), color = MuteifyColors.Outline.copy(alpha = 0.5f))
}

@Composable
private fun ValueText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
}

/**
 * One row of a group: tinted icon, title and subtitle, and a trailing value, switch or arrow.
 * With [checked] the whole row toggles the switch; with [onClick] it is tappable.
 */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    checked: Boolean? = null,
    onCheckedChange: (Boolean) -> Unit = {},
    highlight: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val interaction = when {
        checked != null -> Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(interaction)
            .padding(horizontal = Spacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (highlight) MuteifyColors.Lime else MuteifyColors.SurfaceHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (highlight) MuteifyColors.OnLime else MuteifyColors.LimeSoft, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (highlight) MuteifyColors.Lime else Color.Unspecified)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
            }
        }
        Spacer(Modifier.width(Spacing.md))
        if (checked != null) {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = MuteifyColors.Lime, checkedThumbColor = MuteifyColors.Background),
            )
        }
        trailing()
    }
}
