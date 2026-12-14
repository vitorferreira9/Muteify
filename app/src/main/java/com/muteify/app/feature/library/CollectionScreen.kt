package com.muteify.app.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.R
import com.muteify.app.appViewModel
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingRow
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.TrackRow
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.feature.common.TrackMenu
import com.muteify.app.feature.playlists.CollectionHeader
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind

/**
 * An artist or album of the library. An artist's page also has a mix button and the
 * artist's popular songs on YouTube Music, including those not in the library.
 */
@Composable
fun CollectionScreen(kind: String, id: Long, title: String, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "$kind-$id") { CollectionViewModel(it.library, it.player, it.radio, kind, id, title) }
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val popular by viewModel.popular.collectAsStateWithLifecycle()
    val mixLoading by viewModel.mixLoading.collectAsStateWithLifecycle()
    val mixError by viewModel.mixError.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val list = tracks ?: return FullScreenMessage(stringResource(R.string.loading))
    val artist = kind == CollectionKind.ARTIST

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            CollectionHeader(
                title = title,
                eyebrow = stringResource(if (artist) R.string.label_artist else R.string.label_album),
                meta = songCount(list.size),
                artworkSeed = title,
                artworkUrl = list.firstNotNullOfOrNull { it.artworkUrl },
                onBack = onBack,
            )
        }
        if (artist) {
            item {
                Column(
                    Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    if (mixLoading) {
                        LoadingSpinner(size = 32.dp)
                    } else {
                        PrimaryButton(stringResource(R.string.play_mix_named, viewModel.artistName), onClick = viewModel::playMix)
                    }
                    mixError?.let {
                        Text(it.asString(), style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
                    }
                }
            }
            when (val p = popular) {
                PopularSongs.Loading -> item { LoadingRow() }
                is PopularSongs.Loaded -> if (p.songs.isNotEmpty()) {
                    item { ListSectionHeader(stringResource(R.string.label_popular)) }
                    itemsIndexed(p.songs, key = { _, s -> "pop-${s.videoId}" }) { index, song ->
                        val menu = remember { mutableStateOf(false) }
                        TrackRow(
                            title = song.title,
                            subtitle = metaLine(song.artist, song.durationMs?.let(::formatDuration)),
                            artworkSeed = song.artist,
                            artworkUrl = song.artworkUrl,
                            leadingIndex = index + 1,
                            onClick = { viewModel.playPopular(index) },
                            onLongClick = { menu.value = true },
                            highlighted = playback.isFrom(viewModel.popularSource) &&
                                playback.current?.videoId == song.videoId,
                            modifier = Modifier.padding(horizontal = Spacing.md),
                        ) {
                            TrackMenu(song.title, song.artist, song.artworkUrl, queueItem = { song }, state = menu)
                        }
                    }
                }
                PopularSongs.Failed -> item {
                    Text(
                        stringResource(R.string.error_popular),
                        style = MaterialTheme.typography.bodySmall,
                        color = MuteifyColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                    )
                }
            }
            if (list.isNotEmpty()) {
                item { ListSectionHeader(stringResource(R.string.in_your_library)) }
            }
        }
        itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
            TrackListItem(
                track,
                Modifier.padding(horizontal = Spacing.md),
                index = index + 1,
                playing = playback.isCurrent(viewModel.source, track.id),
                onClick = { viewModel.play(index) },
            )
        }
    }
}
