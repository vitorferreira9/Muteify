package com.muteify.app.feature.library

import com.muteify.app.core.common.songCount
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.appViewModel
import com.muteify.app.core.design.FullScreenMessage
import com.muteify.app.core.design.Spacing
import com.muteify.app.feature.common.TrackListItem
import com.muteify.app.feature.playlists.CollectionHeader
import com.muteify.app.navigation.BottomBarClearance
import com.muteify.app.navigation.CollectionKind

@Composable
fun CollectionScreen(kind: String, id: Long, title: String, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "$kind-$id") { CollectionViewModel(it.library, kind, id) }
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val list = tracks ?: return FullScreenMessage("Carregando…")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = BottomBarClearance,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item {
            CollectionHeader(
                title = title,
                eyebrow = if (kind == CollectionKind.ARTIST) "Artista" else "Álbum",
                meta = "${songCount(list.size)}",
                artworkSeed = title,
                onBack = onBack,
            )
        }
        itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
            TrackListItem(track, viewModel::toggleFavorite, Modifier.padding(horizontal = Spacing.md), index = index + 1)
        }
    }
}
