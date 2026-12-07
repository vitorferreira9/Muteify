package com.muteify.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muteify.app.BuildConfig
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.appContainer
import com.muteify.app.appViewModel
import com.muteify.app.data.update.UpdateState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.local.UserPreferences
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.domain.model.PlaybackProvider
import com.muteify.app.feature.common.MuteifyTextField
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: UserPreferencesRepository) : ViewModel() {
    fun setAutoplay(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoplay(enabled) }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoUpdate(enabled) }
    }

    fun setPlaybackProvider(provider: PlaybackProvider) {
        viewModelScope.launch { preferences.setPlaybackProvider(provider) }
    }

    val state: StateFlow<UserPreferences?> =
        preferences.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveName(name: String) {
        viewModelScope.launch { preferences.setDisplayName(name) }
    }
}

@Composable
fun SettingsScreen() {
    val viewModel = appViewModel { SettingsViewModel(it.preferences) }
    val prefs by viewModel.state.collectAsStateWithLifecycle()
    val loaded = prefs ?: return
    val name = rememberTextFieldState(loaded.displayName)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.screen)
            .padding(BottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        ScreenTitle("Ajustes")
        SettingsCard("Perfil") {
            MuteifyTextField(
                state = name,
                placeholder = "Seu nome",
                maxLength = 40,
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton(
                "Salvar nome",
                onClick = { viewModel.saveName(name.text.toString()) },
                enabled = name.text.trim() != loaded.displayName,
            )
        }
        SettingsCard("Reprodução") {
            Text("Provedor de áudio", style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
            PlaybackProvider.entries.forEach { provider ->
                ProviderOption(
                    provider,
                    selected = provider == loaded.playbackProvider,
                    onSelect = { viewModel.setPlaybackProvider(provider) },
                )
            }
            SwitchRow(
                title = "Reprodução automática",
                subtitle = "Quando a fila acaba, continua com músicas parecidas, como uma rádio.",
                checked = loaded.autoplay,
                onCheckedChange = viewModel::setAutoplay,
            )
        }
        UpdatesCard(autoUpdate = loaded.autoUpdate, onAutoUpdate = viewModel::setAutoUpdate)
        SettingsCard("Privacidade") {
            Text(
                "Sem conta e sem servidor: playlists, favoritos e preferências ficam só neste aparelho e não entram no backup em nuvem do Android.",
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
            )
        }
        SettingsCard("Sobre") {
            InfoRow("Versão", BuildConfig.VERSION_NAME)
            InfoRow("Fonte", "Plus Jakarta Sans · SIL OFL 1.1")
        }
    }
}

@Composable
private fun UpdatesCard(autoUpdate: Boolean, onAutoUpdate: (Boolean) -> Unit) {
    val updater = appContainer().updater
    if (!updater.enabled) return
    val state by updater.state.collectAsStateWithLifecycle()
    SettingsCard("Atualizações") {
        SwitchRow(
            title = "Atualizar automaticamente",
            subtitle = "Baixa novas versões do GitHub e instala quando nada está tocando.",
            checked = autoUpdate,
            onCheckedChange = onAutoUpdate,
        )
        Text(updateStatus(state), style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
        when (val s = state) {
            is UpdateState.Ready -> PrimaryButton(
                "Instalar versão ${s.release.version}",
                onClick = { if (updater.canInstall()) updater.installNow() else updater.openInstallPermission() },
            )
            UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> Unit
            else -> PrimaryButton("Verificar atualizações", onClick = updater::checkNow)
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = MuteifyColors.Lime, checkedThumbColor = MuteifyColors.Background),
        )
    }
}

private fun updateStatus(state: UpdateState): String = when (state) {
    UpdateState.Idle -> "Versão ${BuildConfig.VERSION_NAME}."
    UpdateState.Checking -> "Procurando atualizações…"
    UpdateState.UpToDate -> "Você está na versão mais recente (${BuildConfig.VERSION_NAME})."
    is UpdateState.Downloading -> "Baixando a versão ${state.release.version}… ${(state.progress * 100).toInt()}%"
    is UpdateState.Ready -> "A versão ${state.release.version} está pronta para instalar."
    is UpdateState.Installing -> "Instalando a versão ${state.release.version}…"
    is UpdateState.Failed -> state.message
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MuteifyColors.Surface, MaterialTheme.shapes.large)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProviderOption(provider: PlaybackProvider, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = MuteifyColors.Lime),
        )
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(provider.label, style = MaterialTheme.typography.titleSmall)
            Text(provider.description, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
    }
}
