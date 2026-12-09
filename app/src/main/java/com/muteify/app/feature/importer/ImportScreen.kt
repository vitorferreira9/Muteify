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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.LoadingSpinner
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
    val viewModel = appViewModel { ImportViewModel(it.linkImporter, it.library, it.context) }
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
                stringResource(R.string.action_import),
                Modifier.statusBarsPadding().padding(horizontal = Spacing.screen),
                subtitle = stringResource(R.string.import_subtitle),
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
                CircleIconButton(Icons.Outlined.ContentPaste, stringResource(R.string.import_paste_link), {
                    scope.launch {
                        val text = clipboard.getClipEntry()?.clipData
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.text?.toString()
                        if (!text.isNullOrBlank()) viewModel.paste(text)
                    }
                })
            }
            state.error?.let { ErrorText(it.asString()) }
            if (state.loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    LoadingSpinner(size = 20.dp)
                    Text(stringResource(R.string.import_reading), style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
                }
            } else {
                PrimaryButton(
                    stringResource(R.string.import_fetch),
                    onClick = viewModel::load,
                    enabled = viewModel.link.text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.import_works_with), style = MaterialTheme.typography.labelMedium, color = MuteifyColors.TextTertiary)
                Text(
                    MusicProvider.entries.joinToString(" · ") { it.label },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                )
                Text(
                    stringResource(R.string.import_privacy_note, AppInfo.NAME),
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
                        metaLine(preview.owner, songCount(preview.tracks.size)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            notices(preview).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.LimeSoft)
            }
            MuteifyTextField(
                state = viewModel.name,
                placeholder = stringResource(R.string.playlist_name),
                maxLength = ImportViewModel.NAME_MAX,
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { ErrorText(it.asString()) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PrimaryButton(
                    stringResource(if (state.saving) R.string.import_saving else R.string.import_save),
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(stringResource(R.string.import_other_link), onClick = viewModel::reset, enabled = !state.saving)
            }
        }
    }
    itemsIndexed(preview.tracks) { index, track ->
        TrackRow(
            title = track.title,
            subtitle = metaLine(track.artist, track.album),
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
@Composable
private fun notices(preview: ImportedPlaylist): List<String> = buildList {
    if (preview.truncated) {
        val total = preview.totalAvailable
        add(
            when {
                preview.provider == MusicProvider.SPOTIFY && total != null ->
                    stringResource(R.string.import_spotify_truncated_total, preview.tracks.size, total)
                preview.provider == MusicProvider.SPOTIFY ->
                    stringResource(R.string.import_spotify_truncated, preview.tracks.size)
                else -> stringResource(R.string.import_truncated, preview.tracks.size + preview.skipped)
            },
        )
    }
    if (preview.skipped > 0) {
        add(pluralStringResource(R.plurals.import_skipped, preview.skipped, preview.skipped))
    }
}
