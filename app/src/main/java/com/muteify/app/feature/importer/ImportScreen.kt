package com.muteify.app.feature.importer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
import com.muteify.app.core.common.formatTotalDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.GroupDivider
import com.muteify.app.core.design.GroupLabel
import com.muteify.app.core.design.GroupRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.logo
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.RowGroup
import com.muteify.app.core.design.ScreenTitle
import com.muteify.app.core.design.SecondaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.design.animatedCoverColor
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.feature.common.MuteifyTextField
import com.muteify.app.navigation.BottomBarClearance
import kotlinx.coroutines.launch

private val PreviewCoverSize = 200.dp
private val PreviewCoverShape = RoundedCornerShape(20.dp)

@Composable
fun ImportScreen(onSaved: (playlistId: Long) -> Unit) {
    val viewModel = appViewModel { ImportViewModel(it.linkImporter, it.library) { text -> text.resolve(it.context) } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shared by SharedLinks.pending.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedPlaylistId) {
        state.savedPlaylistId?.let {
            viewModel.consumeSaved()
            onSaved(it)
        }
    }
    LaunchedEffect(shared) {
        shared?.let {
            SharedLinks.consume(it)
            viewModel.paste(it)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val preview = state.preview
        if (preview == null) {
            item { LinkForm(state, viewModel) }
        } else {
            preview(preview, state, viewModel)
        }
    }
}

/**
 * Built like Search and Settings: the title, a pill field for the link, a tip card that pastes
 * the copied link in one tap, then grouped rows on how to copy a link, where from, and what
 * is kept.
 */
@Composable
private fun LinkForm(state: ImportUiState, viewModel: ImportViewModel) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val pasteFromClipboard: () -> Unit = {
        scope.launch {
            val text = clipboard.getClipEntry()?.clipData
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.text?.toString()
            if (text.isNullOrBlank()) viewModel.clipboardEmpty() else viewModel.paste(text)
        }
    }
    var scanning by remember { mutableStateOf(false) }
    if (scanning) {
        QrScanner(
            onResult = { text ->
                scanning = false
                viewModel.paste(SharedLinks.linkIn(text) ?: text)
            },
            onDismiss = { scanning = false },
        )
    }
    val typed = viewModel.link.text.toString()
    val detected = remember(typed) { runCatching { ImportLinkParser.parse(typed) }.getOrNull() }

    Column(
        Modifier.statusBarsPadding().padding(horizontal = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        ScreenTitle(stringResource(R.string.action_import))
        MuteifyTextField(
            state = viewModel.link,
            placeholder = stringResource(R.string.import_link_hint),
            leadingIcon = Icons.Outlined.Link,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            onKeyboardAction = { viewModel.load() },
            modifier = Modifier.fillMaxWidth(),
            trailing = if (typed.isNotBlank()) {
                { FetchButton(enabled = detected != null && !state.loading, onClick = viewModel::load) }
            } else {
                null
            },
        )
        when {
            state.loading -> Row(
                Modifier.padding(horizontal = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                LoadingSpinner(size = 16.dp)
                Text(stringResource(R.string.import_reading), style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
            }
            state.error != null -> ErrorText(state.error.asString(), Modifier.padding(horizontal = Spacing.xs))
            detected != null -> DetectedTag(detected)
        }

        ActionCard(
            Icons.Outlined.ContentPaste,
            stringResource(R.string.import_paste_title),
            stringResource(R.string.import_paste_hint),
            onClick = pasteFromClipboard,
            enabled = !state.loading,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        ActionCard(
            Icons.Outlined.QrCodeScanner,
            stringResource(R.string.import_scan_title),
            stringResource(R.string.import_scan_detail),
            onClick = { scanning = true },
            enabled = !state.loading,
        )

        GroupLabel(stringResource(R.string.import_how_title))
        RowGroup {
            GroupRow(Icons.Outlined.LibraryMusic, stringResource(R.string.import_how_step1))
            GroupDivider()
            GroupRow(Icons.Outlined.Share, stringResource(R.string.import_how_step2))
            GroupDivider()
            GroupRow(Icons.Outlined.ContentCopy, stringResource(R.string.import_how_step3, AppInfo.NAME))
        }

        GroupLabel(stringResource(R.string.import_sources_title))
        RowGroup {
            MusicProvider.entries.forEachIndexed { index, provider ->
                if (index > 0) GroupDivider()
                GroupRow(
                    icon = null,
                    logo = painterResource(provider.logo),
                    title = provider.label,
                    subtitle = stringResource(
                        if (provider == MusicProvider.YOUTUBE) R.string.import_source_youtube_kinds else R.string.import_source_music_kinds,
                    ),
                )
            }
        }

        GroupLabel(stringResource(R.string.settings_privacy))
        RowGroup {
            GroupRow(
                icon = Icons.Outlined.Lock,
                title = stringResource(R.string.import_privacy_title),
                subtitle = stringResource(R.string.import_privacy_subtitle, AppInfo.NAME),
            )
        }
    }
}

/** Round arrow at the end of the field; lime once the link is one the importer reads. */
@Composable
private fun FetchButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (enabled) MuteifyColors.Lime else MuteifyColors.SurfaceHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = stringResource(R.string.import_fetch),
            tint = if (enabled) MuteifyColors.OnLime else MuteifyColors.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Same card as Search's lyrics tip: a tap pastes the copied link and reads it at once. */
@Composable
private fun ActionCard(
    icon: ImageVector,
    title: String,
    hint: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MuteifyColors.Lime), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MuteifyColors.OnLime, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
    }
}

private const val MUTEIFY = "Muteify"

/** "Spotify · Playlist": what the typed link points at, before it is read. */
@Composable
private fun DetectedTag(link: ImportLink) {
    val (provider, kind) = when (link) {
        is ImportLink.Shared -> null to R.string.import_kind_playlist
        is ImportLink.Spotify -> MusicProvider.SPOTIFY to when (link.kind) {
            ImportLink.Spotify.Kind.PLAYLIST -> R.string.import_kind_playlist
            ImportLink.Spotify.Kind.ALBUM -> R.string.import_kind_album
            ImportLink.Spotify.Kind.TRACK -> R.string.import_kind_song
        }
        is ImportLink.YouTube ->
            (if (link.music) MusicProvider.YOUTUBE_MUSIC else MusicProvider.YOUTUBE) to
                when (link) {
                    is ImportLink.YouTube.Playlist -> R.string.import_kind_playlist
                    is ImportLink.YouTube.Video -> R.string.import_kind_video
                }
    }
    Row(
        Modifier.padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(provider?.logo ?: R.drawable.muteify_logo), null, Modifier.size(16.dp))
        Text(
            metaLine(provider?.label ?: MUTEIFY, stringResource(kind)),
            style = MaterialTheme.typography.labelMedium,
            color = MuteifyColors.LimeSoft,
        )
    }
}

private fun LazyListScope.preview(preview: ImportedPlaylist, state: ImportUiState, viewModel: ImportViewModel) {
    item { PreviewHeader(preview, state, viewModel) }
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

/**
 * The playlist about to be saved, drawn like a playlist page: the cover's color washes down
 * from the top, the cover sits large in the middle, then the name to save it under and the
 * actions. Anything that could not be read is said in a panel, never left silent.
 */
@Composable
private fun PreviewHeader(preview: ImportedPlaylist, state: ImportUiState, viewModel: ImportViewModel) {
    val tint = animatedCoverColor(preview.artworkUrl)
    val totalMs = preview.tracks.sumOf { it.durationMs ?: 0L }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to tint, 0.6f to tint.copy(alpha = 0.18f), 1f to Color.Transparent))
            .statusBarsPadding()
            .padding(horizontal = Spacing.screen)
            .padding(top = Spacing.xl, bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            GeneratedArtwork(
                seed = preview.sourceUrl,
                label = preview.title,
                imageUrl = preview.artworkUrl,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .shadow(28.dp, PreviewCoverShape, ambientColor = tint, spotColor = tint)
                    .size(PreviewCoverSize),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // A playlist shared from another Muteify shows as Muteify's, not YouTube Music's.
                Image(painterResource(if (preview.shared) R.drawable.muteify_logo else preview.provider.logo), null, Modifier.size(16.dp))
                Text(if (preview.shared) MUTEIFY else preview.provider.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                preview.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metaLine(
                    preview.owner,
                    songCount(preview.tracks.size),
                    formatTotalDuration(totalMs).takeIf { totalMs > 0 },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val notices = notices(preview)
        if (notices.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Corners.Panel)
                    .background(Color.Black.copy(alpha = 0.32f))
                    .padding(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(Icons.Outlined.Info, null, tint = MuteifyColors.LimeSoft, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    notices.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.LimeSoft)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                stringResource(R.string.playlist_name),
                style = MaterialTheme.typography.labelMedium,
                color = MuteifyColors.TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.xs),
            )
            MuteifyTextField(
                state = viewModel.name,
                placeholder = stringResource(R.string.playlist_name),
                maxLength = ImportViewModel.NAME_MAX,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
