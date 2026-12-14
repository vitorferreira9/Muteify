package com.muteify.app.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/*
 * Android Studio previews of the design system, on the app's black background. They are
 * private and unused at runtime, so release builds strip them.
 */

/** The app's theme and background around a preview, with room between its items. */
@Composable
private fun PreviewSurface(content: @Composable ColumnScope.() -> Unit) {
    MuteifyTheme {
        Column(
            modifier = Modifier
                .background(MuteifyColors.Background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Preview(name = "Buttons and chips", widthDp = 360)
@Composable
private fun ButtonsPreview() = PreviewSurface {
    PrimaryButton("Import playlist", onClick = {}, modifier = Modifier.fillMaxWidth())
    SecondaryButton("Cancel", onClick = {}, modifier = Modifier.fillMaxWidth())
    PrimaryButton("Disabled", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MuteifyChip("Playlists", selected = true, onClick = {})
        MuteifyChip("Albums", selected = false, onClick = {})
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircleIconButton(Icons.Outlined.Share, contentDescription = "Share", onClick = {})
        CircleIconButton(Icons.Outlined.Download, contentDescription = "Download", onClick = {}, container = MuteifyColors.Lime, tint = MuteifyColors.OnLime)
        FavoriteButton(isFavorite = true, onToggle = {})
        FavoriteButton(isFavorite = false, onToggle = {})
        ProfileAvatar("Ana Souza")
    }
}

@Preview(name = "Track rows", widthDp = 360)
@Composable
private fun TrackRowsPreview() = PreviewSurface {
    TrackRow(title = "Song title", subtitle = "Artist • 3:41", artworkSeed = "song-1", leadingIndex = 1)
    TrackRow(title = "Playing now", subtitle = "Artist • 4:02", artworkSeed = "song-2", leadingIndex = 2, highlighted = true)
    TrackRow(title = "Road trip", subtitle = "Playlist • 42 songs", artworkSeed = "playlist-3", pinned = true)
}

@Preview(name = "Headers and groups", widthDp = 360)
@Composable
private fun HeadersPreview() = PreviewSurface {
    ScreenTitle("Library", subtitle = "12 playlists")
    SectionHeader("Recently played", actionLabel = "See all", onAction = {})
    GroupLabel("Playback")
    RowGroup {
        GroupRow(icon = Icons.Outlined.Notifications, title = "Notifications", checked = true)
        GroupDivider()
        GroupRow(icon = Icons.Outlined.Download, title = "Downloads", subtitle = "1.2 GB on the device", onClick = {})
    }
}

@Preview(name = "Feedback", widthDp = 360)
@Composable
private fun FeedbackPreview() = PreviewSurface {
    EmptyState(
        icon = Icons.Outlined.LibraryMusic,
        title = "No playlists yet",
        message = "Paste a Spotify or YouTube Music link to bring one in.",
        actionLabel = "Import",
        onAction = {},
    )
    LoadingRow()
    ErrorText("Could not reach YouTube Music.")
    PlayingIndicator()
}

@Preview(name = "Generated artwork", widthDp = 360)
@Composable
private fun ArtworkPreview() = PreviewSurface {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GeneratedArtwork(seed = "playlist-1", label = "Chill", modifier = Modifier.size(96.dp))
        GeneratedArtwork(seed = "playlist-2", label = "Workout", modifier = Modifier.size(96.dp))
        GeneratedArtwork(seed = "playlist-3", label = "Rock", modifier = Modifier.size(96.dp), showLabel = false)
    }
}
