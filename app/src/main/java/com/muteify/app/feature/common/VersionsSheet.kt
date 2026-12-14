package com.muteify.app.feature.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.versions.VersionKind

/**
 * "Explore other versions" of a song: the studio recording, its video, live and acoustic
 * takes, remixes and covers on YouTube Music. Tapping one plays it; holding it, or its "⋮",
 * opens its own song sheet to add it to a playlist or the queue.
 */
@Composable
internal fun VersionsSheet(title: String, artist: String, onDismiss: () -> Unit) {
    val viewModel = appViewModel(key = "versions-$artist-$title") {
        VersionsViewModel(it.versions, it.radio, it.player, title, artist)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val playingVideo = playback.current?.videoId

    MuteifySheet(onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = Spacing.md)) {
            SheetTitle(stringResource(R.string.versions_title))
            Text(
                metaLine(title, artist),
                style = MaterialTheme.typography.bodyMedium,
                color = MuteifyColors.TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.sm),
            )
            when (val current = state) {
                VersionsState.Loading -> LoadingRow()
                is VersionsState.Failed -> ErrorText(current.message.asString(), Modifier.padding(Spacing.screen))
                is VersionsState.Loaded -> if (current.versions.isEmpty()) {
                    Text(
                        stringResource(R.string.versions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuteifyColors.TextSecondary,
                        modifier = Modifier.padding(Spacing.screen),
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(current.versions, key = { it.song.videoId }) { version ->
                            RemoteSongRow(
                                song = version.song,
                                playing = version.song.videoId == playingVideo,
                                onClick = {
                                    viewModel.play(version)
                                    onDismiss()
                                },
                                queueItem = { viewModel.queueItem(version) },
                                subtitle = metaLine(stringResource(version.kind.label()), version.song.subtitle),
                                showVersions = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun VersionKind.label(): Int = when (this) {
    VersionKind.STUDIO -> R.string.version_studio
    VersionKind.VIDEO -> R.string.version_video
    VersionKind.LIVE -> R.string.version_live
    VersionKind.ACOUSTIC -> R.string.version_acoustic
    VersionKind.REMIX -> R.string.version_remix
    VersionKind.INSTRUMENTAL -> R.string.version_instrumental
    VersionKind.COVER -> R.string.version_cover
}
