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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.data.versions.SongVersion
import com.muteify.app.data.versions.VersionKind
import kotlinx.coroutines.CancellationException

private sealed interface VersionsState {
    data object Loading : VersionsState
    data class Loaded(val versions: List<SongVersion>) : VersionsState
    data class Failed(val message: UiText) : VersionsState
}

/**
 * "Explore other versions" of a song: the studio recording, its video, live and acoustic
 * takes, remixes and covers on YouTube Music. Tapping one plays it; holding it, or its "⋮",
 * opens its own song sheet to add it to a playlist or the queue.
 */
@Composable
internal fun VersionsSheet(title: String, artist: String, onDismiss: () -> Unit) {
    val container = appContainer()
    val player = container.player
    val playback by player.state.collectAsState()
    val playingVideo = playback.queue.getOrNull(playback.index)?.videoId
    var state by remember(title, artist) { mutableStateOf<VersionsState>(VersionsState.Loading) }
    LaunchedEffect(title, artist) {
        state = try {
            VersionsState.Loaded(container.versions.find(title, artist))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            VersionsState.Failed(e.userMessage(UiText.of(R.string.error_search)))
        }
    }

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
                            VersionRow(
                                version = version,
                                playing = version.song.videoId == playingVideo,
                                onPlay = {
                                    player.play(container.radio.queueItems(listOf(version.song), exactVersion = true), 0, PlaybackSource.SEARCH)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionRow(version: SongVersion, playing: Boolean, onPlay: () -> Unit) {
    val radio = appContainer().radio
    val song = version.song
    val menu = remember { mutableStateOf(false) }
    TrackRow(
        title = song.title,
        subtitle = metaLine(stringResource(version.kind.label()), song.artistLine, song.durationMs?.let(::formatDuration)),
        artworkSeed = song.artists.firstOrNull() ?: song.title,
        artworkUrl = song.thumbnailUrl,
        onClick = onPlay,
        onLongClick = { menu.value = true },
        highlighted = playing,
        modifier = Modifier.padding(horizontal = Spacing.md),
    ) {
        TrackMenu(
            song.title,
            song.artistLine,
            song.thumbnailUrl,
            queueItem = { radio.queueItems(listOf(song), exactVersion = true).single() },
            state = menu,
            showVersions = false,
        )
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
