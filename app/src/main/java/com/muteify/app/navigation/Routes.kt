package com.muteify.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val tab: String = LibraryTab.PLAYLISTS)
@Serializable data object ImportRoute
@Serializable data object SettingsRoute
@Serializable data class PlaylistRoute(val playlistId: Long)
@Serializable data class CollectionRoute(val kind: String, val id: Long, val title: String)

object LibraryTab {
    const val PLAYLISTS = "playlists"
    const val ALBUMS = "albums"
    const val ARTISTS = "artists"
    const val FAVORITES = "favorites"
}

object CollectionKind {
    const val ARTIST = "artist"
    const val ALBUM = "album"
}

enum class TopLevelDestination(val label: String, val icon: ImageVector, val route: Any) {
    HOME("Início", Icons.Outlined.Home, HomeRoute),
    SEARCH("Buscar", Icons.Outlined.Search, SearchRoute),
    LIBRARY("Biblioteca", Icons.Outlined.LibraryMusic, LibraryRoute()),
    IMPORT("Importar", Icons.Outlined.AddCircleOutline, ImportRoute),
    SETTINGS("Ajustes", Icons.Outlined.Settings, SettingsRoute),
}
