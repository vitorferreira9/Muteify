package com.muteify.app.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.common.formatDuration
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.SectionHeader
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
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val list = tracks ?: return FullScreenMessage("Carregando…")
    val artist = kind == CollectionKind.ARTIST

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            CollectionHeader(
                title = title,
                eyebrow = if (artist) "Artista" else "Álbum",
                meta = songCount(list.size),
                artworkSeed = title,
                artworkUrl = list.firstNotNullOfOrNull { it.artworkUrl },
                onBack = onBack,
            )
        }
        if (artist) {
            item {
                Box(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) {
                    if (mixLoading) {
                        CircularProgressIndicator(color = MuteifyColors.Lime, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    } else {
                        PrimaryButton("Tocar Mix ${viewModel.artistName}", onClick = viewModel::playMix)
                    }
                }
            }
            when (val p = popular) {
                PopularSongs.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MuteifyColors.Lime, strokeWidth = 3.dp)
                    }
                }
                is PopularSongs.Loaded -> if (p.songs.isNotEmpty()) {
                    item { SectionHeader("Populares", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) }
                    itemsIndexed(p.songs, key = { _, s -> "pop-${s.videoId}" }) { index, song ->
                        TrackRow(
                            title = song.title,
                            subtitle = listOfNotNull(song.artist, song.durationMs?.let(::formatDuration)).joinToString(" · "),
                            artworkSeed = song.artist,
                            artworkUrl = song.artworkUrl,
                            leadingIndex = index + 1,
                            onClick = { viewModel.playPopular(index) },
                            highlighted = playback.current?.videoId == song.videoId ||
                                (playback.current?.title == song.title && playback.current?.artist == song.artist),
                            modifier = Modifier.padding(horizontal = Spacing.md),
                        ) {
                            TrackMenu(queueItem = { song })
                        }
                    }
                }
                PopularSongs.Failed -> item {
                    Text(
                        "Não foi possível carregar as músicas populares agora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuteifyColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                    )
                }
            }
            if (list.isNotEmpty()) {
                item { SectionHeader("Na sua biblioteca", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) }
            }
        }
        itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
            TrackListItem(
                track,
                viewModel::toggleFavorite,
                Modifier.padding(horizontal = Spacing.md),
                index = index + 1,
                playing = playback.current?.trackId == track.id,
                onClick = { viewModel.play(index) },
            )
        }
    }
}
