package com.muteify.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.muteify.app.appContainer
import com.muteify.app.core.design.ambientGlow
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.feature.artist.AlbumScreen
import com.muteify.app.feature.artist.ArtistScreen
import com.muteify.app.feature.assistant.AssistantScreen
import com.muteify.app.feature.common.LocalSongLinks
import com.muteify.app.feature.common.SongLinks
import com.muteify.app.feature.home.HomeScreen
import com.muteify.app.feature.importer.ImportScreen
import com.muteify.app.feature.importer.SharedLinks
import com.muteify.app.feature.library.CollectionScreen
import com.muteify.app.feature.library.LibraryScreen
import com.muteify.app.feature.player.HiddenPlayerHost
import com.muteify.app.feature.player.NowPlayingScreen
import com.muteify.app.feature.player.PlayerBar
import com.muteify.app.feature.player.rememberYouTubePlayerView
import com.muteify.app.feature.playlists.PlaylistDetailScreen
import com.muteify.app.feature.podcast.PodcastScreen
import com.muteify.app.feature.search.SearchScreen
import com.muteify.app.feature.settings.SettingsScreen
import com.muteify.app.feature.share.CopiedLinkPrompt
import kotlinx.coroutines.launch

/**
 * Room left at the bottom of every screen so content can scroll clear of the bar, which is
 * drawn over it, and of the mini player.
 */
val BottomBarClearance: PaddingValues
    @Composable get() = PaddingValues(
        bottom = BottomBarHeight + MiniPlayerSpace +
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )

/** Mini player height plus the gap around it. */
private val MiniPlayerSpace = 88.dp

@Composable
fun MuteifyApp(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    // The tab a screen was opened from: a playlist opened from Home keeps Home selected.
    val current = remember(backStack) { backStack?.let(navController::tabOf) }
    val onSelectTab = { destination: TopLevelDestination ->
        // Tapping the open tab again goes back to its first page, as Spotify does.
        if (destination == current) {
            navController.popBackStack(destination.route::class, inclusive = false)
        } else {
            navController.navigateTopLevel(destination)
        }
        Unit
    }

    // A link shared from Spotify or YouTube opens Import, which reads it.
    val sharedLink by SharedLinks.pending.collectAsStateWithLifecycle()
    LaunchedEffect(sharedLink) {
        if (sharedLink != null && current != TopLevelDestination.IMPORT) navController.navigateTopLevel(TopLevelDestination.IMPORT)
    }

    // A launcher shortcut opens its screen.
    val openRequest by OpenRequests.pending.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        when (request) {
            // Replaces an open Library, which would otherwise keep the tab it shows.
            OpenRequests.Request.Liked -> navController.navigate(LibraryRoute(LibraryTab.FAVORITES)) {
                popUpTo<LibraryRoute> { inclusive = true }
            }
            OpenRequests.Request.Search -> navController.navigateTopLevel(TopLevelDestination.SEARCH)
            OpenRequests.Request.Import -> navController.navigateTopLevel(TopLevelDestination.IMPORT)
            is OpenRequests.Request.Playlist -> navController.navigate(PlaylistRoute(request.id)) { launchSingleTop = true }
        }
        OpenRequests.consume(request)
    }

    val controller = appContainer().player
    val playback by controller.state.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }
    // A song's album and artists open over the tab on screen, and Now Playing steps aside.
    val songLinks = remember(navController) {
        SongLinks(
            openAlbum = { song ->
                expanded = false
                navController.navigate(
                    AlbumRoute(song.albumId, song.album ?: song.title, song.title, song.artist, song.album, song.trackId),
                )
            },
            openArtist = { song, name ->
                expanded = false
                navController.navigate(ArtistRoute(song.artistIds[name], name, song.title))
            },
        )
    }
    // A new queue opens Now Playing, and so does tapping the song already playing;
    // shuffling or skipping inside the queue does not.
    // In the assistant's chat music starts under the conversation, which stays on screen.
    val inAssistant = backStack?.destination?.hasRoute(AssistantRoute::class) == true
    LaunchedEffect(playback.session, playback.expandRequest) {
        val chatting = navController.currentDestination?.hasRoute(AssistantRoute::class) == true
        if (playback.session > 0 && !chatting) expanded = true
    }
    // A link, code or shortcut from outside opens its screen, so Now Playing steps aside.
    LaunchedEffect(sharedLink, openRequest) { if (sharedLink != null || openRequest != null) expanded = false }
    // Created at launch, not on the first play: the IFrame API is loaded and ready by the
    // time a song is picked, which saves a few seconds on the first track.
    val video = rememberYouTubePlayerView(controller)
    val playing = playback.current

    CompositionLocalProvider(LocalSongLinks provides songLinks) {
        Box(Modifier.fillMaxSize().ambientGlow()) {
            // Off screen, first so nothing in the UI ever sits under it; it only supplies audio.
            HiddenPlayerHost(video)
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize()) {
                    // Phone-width column on tablets and desktop-mode windows keeps lines readable.
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize(),
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                onOpenPlaylist = { navController.navigate(PlaylistRoute(it)) },
                                onOpenLibrary = { tab -> navController.navigate(LibraryRoute(tab)) },
                                onImport = { navController.navigateTopLevel(TopLevelDestination.IMPORT) },
                                onOpenCollection = { kind, id, title -> navController.navigate(CollectionRoute(kind, id, title)) },
                                onOpenSettings = { navController.navigateTopLevel(TopLevelDestination.SETTINGS) },
                                onOpenAssistant = { navController.navigate(AssistantRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<SearchRoute> {
                            SearchScreen(
                                onOpenPlaylist = { navController.navigate(PlaylistRoute(it)) },
                                onOpenArtist = { id, name -> navController.navigate(ArtistRoute(id, name)) },
                                onOpenPodcast = { id, title -> navController.navigate(PodcastRoute(id, title)) },
                            )
                        }
                        composable<LibraryRoute> { entry ->
                            LibraryScreen(
                                initialTab = entry.toRoute<LibraryRoute>().tab,
                                onOpenPlaylist = { navController.navigate(PlaylistRoute(it)) },
                                onOpenCollection = { kind, id, title -> navController.navigate(CollectionRoute(kind, id, title)) },
                                onImport = { navController.navigateTopLevel(TopLevelDestination.IMPORT) },
                            )
                        }
                        composable<ImportRoute> {
                            ImportScreen(
                                onSaved = { playlistId ->
                                    navController.navigate(PlaylistRoute(playlistId)) {
                                        popUpTo<ImportRoute> { inclusive = true }
                                    }
                                },
                            )
                        }
                        composable<SettingsRoute> { SettingsScreen() }
                        composable<AssistantRoute> {
                            AssistantScreen(
                                onBack = { navController.popBackStack() },
                                onOpenPlaylist = { navController.navigate(PlaylistRoute(it)) },
                                dock = {
                                    playback.current?.let { song ->
                                        PlayerDock(
                                            playback,
                                            song.trackId,
                                            controller,
                                            onExpand = { expanded = true },
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                        )
                                    }
                                },
                            )
                        }
                        composable<PlaylistRoute> { entry ->
                            PlaylistDetailScreen(
                                playlistId = entry.toRoute<PlaylistRoute>().playlistId,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable<ArtistRoute> { entry ->
                            val route = entry.toRoute<ArtistRoute>()
                            ArtistScreen(
                                route = route,
                                onBack = { navController.popBackStack() },
                                onOpenAlbum = { id, title -> navController.navigate(AlbumRoute(id, title)) },
                                onOpenArtist = { id, name -> navController.navigate(ArtistRoute(id, name)) },
                            )
                        }
                        composable<AlbumRoute> { entry ->
                            val route = entry.toRoute<AlbumRoute>()
                            AlbumScreen(
                                route = route,
                                onBack = { navController.popBackStack() },
                                onOpenArtist = { id, name -> navController.navigate(ArtistRoute(id, name)) },
                            )
                        }
                        composable<PodcastRoute> { entry ->
                            val route = entry.toRoute<PodcastRoute>()
                            PodcastScreen(
                                browseId = route.browseId,
                                title = route.title,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable<CollectionRoute> { entry ->
                            val route = entry.toRoute<CollectionRoute>()
                            CollectionScreen(
                                kind = route.kind,
                                id = route.id,
                                title = route.title,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
                if (!inAssistant) {
                    MuteifyBottomBar(current = current, onSelect = onSelectTab, modifier = Modifier.align(Alignment.BottomCenter))
                }
                // Mini player floats just above the bottom navigation, like mobile music apps. It is
                // drawn after the bar so the bar's fade never covers it.
                if (playing != null && !expanded && !inAssistant) {
                    PlayerDock(
                        playback,
                        playing.trackId,
                        controller,
                        onExpand = { expanded = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 8.dp, end = 8.dp, bottom = BottomBarHeight + 4.dp),
                    )
                }
                // "Playlist copied, import it?" for a link or code copied in another app.
                CopiedLinkPrompt(
                    enabled = current != TopLevelDestination.IMPORT && !expanded && !inAssistant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            start = 8.dp,
                            end = 8.dp,
                            bottom = BottomBarHeight + 4.dp + if (playing != null) MiniPlayerSpace else 0.dp,
                        ),
                )
            }
            if (playing != null && expanded) {
                NowPlayingPage(playback, playing.trackId, controller, onCollapse = { expanded = false })
            }
        }
    }
}


private fun NavHostController.navigateTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Key in an entry's saved state for the tab it was opened from; survives restoreState. */
private const val TAB_KEY = "muteify.tab"

/**
 * The tab [entry] belongs to: itself when it is a tab's first page, else the tab of the
 * entry it was opened from, remembered in its saved state the first time it is shown.
 */
private fun NavHostController.tabOf(entry: NavBackStackEntry): TopLevelDestination? {
    entry.topLevel()?.let { return it }
    entry.savedStateHandle.get<String>(TAB_KEY)?.let { return TopLevelDestination.valueOf(it) }
    val previous = previousBackStackEntry ?: return null
    val tab = previous.topLevel()
        ?: previous.savedStateHandle.get<String>(TAB_KEY)?.let(TopLevelDestination::valueOf)
        ?: return null
    entry.savedStateHandle[TAB_KEY] = tab.name
    return tab
}

private fun NavBackStackEntry.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { destination.hasRoute(it.route::class) }

@Composable
private fun favoriteState(trackId: Long): Pair<Boolean, () -> Unit> {
    val container = appContainer()
    val library = container.library
    val favorite by remember(trackId) { library.observeIsFavorite(trackId) }.collectAsStateWithLifecycle(false)
    // A suggestion is saved once it starts; until then there is nothing to favorite. The
    // write runs in the application's scope, so collapsing the player does not cancel it.
    return favorite to {
        if (trackId > 0) container.applicationScope.launch { library.setFavorite(trackId, !favorite) }
    }
}

@Composable
private fun PlayerDock(state: PlaybackState, trackId: Long, controller: PlayerController, onExpand: () -> Unit, modifier: Modifier) {
    val (favorite, toggle) = favoriteState(trackId)
    PlayerBar(state, controller, favorite, toggle, onExpand, modifier)
}

@Composable
private fun NowPlayingPage(state: PlaybackState, trackId: Long, controller: PlayerController, onCollapse: () -> Unit) {
    val (favorite, toggle) = favoriteState(trackId)
    NowPlayingScreen(state, controller, favorite, toggle, onCollapse)
}
