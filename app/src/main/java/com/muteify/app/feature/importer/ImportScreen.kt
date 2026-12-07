package com.muteify.app.feature.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.SecondaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.navigation.BottomBarClearance
import kotlinx.coroutines.launch

@Composable
fun ImportScreen(onSaved: (playlistId: Long) -> Unit) {
    val viewModel = appViewModel { ImportViewModel(it.linkImporter, it.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedPlaylistId) {
        state.savedPlaylistId?.let {
            viewModel.consumeSaved()
            onSaved(it)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            ScreenTitle(
                "Importar",
                Modifier.statusBarsPadding().padding(horizontal = Spacing.screen),
                subtitle = "Cole o link de uma playlist, álbum ou música",
            )
        }
        val preview = state.preview
        if (preview == null) {
            linkForm(state, viewModel)
        } else {
            preview(preview, state, viewModel)
        }
    }
}

private fun LazyListScope.linkForm(state: ImportUiState, viewModel: ImportViewModel) {
    item {
        val clipboard = LocalClipboard.current
        val scope = rememberCoroutineScope()
        Column(Modifier.padding(horizontal = Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MuteifyTextField(
                    state = viewModel.link,
                    placeholder = "https://open.spotify.com/playlist/…",
                    leadingIcon = Icons.Outlined.Link,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    onKeyboardAction = { viewModel.load() },
                    modifier = Modifier.weight(1f),
                )
                CircleIconButton(Icons.Outlined.ContentPaste, "Colar link", {
                    scope.launch {
                        val text = clipboard.getClipEntry()?.clipData
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.text?.toString()
                        if (!text.isNullOrBlank()) viewModel.paste(text)
                    }
                })
            }
            state.error?.let { Text(it, color = MuteifyColors.Error, style = MaterialTheme.typography.bodySmall) }
            if (state.loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = MuteifyColors.Lime, strokeWidth = 2.dp)
                    Text("Lendo a playlist…", style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
                }
            } else {
                PrimaryButton(
                    "Buscar playlist",
                    onClick = viewModel::load,
                    enabled = viewModel.link.text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Funciona com", style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
                Text(
                    MusicProvider.entries.joinToString(" · ") { it.label },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                )
                Text(
                    "Só playlists públicas. O Muteify guarda título, artista, duração e capa; nada de áudio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextTertiary,
                )
            }
        }
    }
}

private fun LazyListScope.preview(preview: ImportedPlaylist, state: ImportUiState, viewModel: ImportViewModel) {
    item {
        Column(Modifier.padding(horizontal = Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                GeneratedArtwork(
                    seed = preview.sourceUrl,
                    label = preview.title,
                    imageUrl = preview.artworkUrl,
                    modifier = Modifier.size(120.dp),
                    cornerRadius = 22.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(preview.provider.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MuteifyColors.Lime)
                    Text(preview.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(preview.owner, songCount(preview.tracks.size)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            notices(preview).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.Lavender)
            }
            MuteifyTextField(
                state = viewModel.name,
                placeholder = "Nome da playlist",
                maxLength = ImportViewModel.NAME_MAX,
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { Text(it, color = MuteifyColors.Error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PrimaryButton(
                    if (state.saving) "Salvando…" else "Salvar playlist",
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton("Outro link", onClick = viewModel::reset, enabled = !state.saving)
            }
        }
    }
    itemsIndexed(preview.tracks) { index, track ->
        TrackRow(
            title = track.title,
            subtitle = listOfNotNull(track.artist, track.album).joinToString(" · "),
            artworkSeed = track.album ?: track.artist,
            artworkUrl = track.artworkUrl,
            leadingIndex = index + 1,
            modifier = Modifier.padding(horizontal = Spacing.md),
        ) {
            track.durationMs?.let {
                Text(formatDuration(it), style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
            }
        }
    }
}

/** Warnings about what could not be read, so a partial import is never silent. */
private fun notices(preview: ImportedPlaylist): List<String> = buildList {
    if (preview.truncated) {
        val total = preview.totalAvailable
        add(
            when {
                preview.provider == MusicProvider.SPOTIFY && total != null ->
                    "Sem login o Spotify mostra só as primeiras ${preview.tracks.size} de $total músicas."
                preview.provider == MusicProvider.SPOTIFY ->
                    "Sem login o Spotify mostra no máximo ${preview.tracks.size} músicas; a playlist pode ter mais."
                else -> "Playlist muito longa: foram lidas as primeiras ${preview.tracks.size + preview.skipped}."
            },
        )
    }
    if (preview.skipped > 0) {
        add(
            if (preview.skipped == 1) {
                "1 item privado ou indisponível foi ignorado."
            } else {
                "${preview.skipped} itens privados ou indisponíveis foram ignorados."
            },
        )
    }
}
