package com.muteify.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.muteify.app.R
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val tab: String = LibraryTab.PLAYLISTS)
@Serializable data object ImportRoute
@Serializable data object SettingsRoute
@Serializable data object AssistantRoute
@Serializable data class PlaylistRoute(val playlistId: Long)
@Serializable data class CollectionRoute(val kind: String, val id: Long, val title: String)
/** An artist's YouTube Music page. Without a [browseId] it is found by [name], helped by one of their songs. */
@Serializable data class ArtistRoute(val browseId: String? = null, val name: String = "", val song: String? = null)
/** An album, single or EP on YouTube Music. Without a [browseId] it is the album of [song], [album] when known. */
@Serializable data class AlbumRoute(
    val browseId: String? = null,
    val title: String = "",
    val song: String = "",
    val artist: String = "",
    val album: String? = null,
    val trackId: Long = 0,
)
/** A podcast show on YouTube Music and its episodes. */
@Serializable data class PodcastRoute(val browseId: String, val title: String)

object LibraryTab {
    const val PLAYLISTS = "playlists"
    const val ALBUMS = "albums"
    const val FAVORITES = "favorites"
}

object CollectionKind {
    const val ARTIST = "artist"
    const val ALBUM = "album"
}

/** A bottom bar tab; [selectedIcon] is the filled variant shown while it is open. */
enum class TopLevelDestination(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector, val route: Any) {
    HOME(R.string.nav_home, Icons.Outlined.Home, Icons.Filled.Home, HomeRoute),
    SEARCH(R.string.nav_search, Icons.Outlined.Search, Icons.Filled.Search, SearchRoute),
    LIBRARY(R.string.nav_library, Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic, LibraryRoute()),
    IMPORT(R.string.nav_import, Icons.Outlined.AddCircleOutline, Icons.Filled.AddCircle, ImportRoute),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings, SettingsRoute),
}
