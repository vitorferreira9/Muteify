package com.muteify.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import android.media.AudioManager
import com.muteify.app.core.common.AppLocale
import com.muteify.app.core.database.MuteifyDatabase
import com.muteify.app.core.network.createHttpClient
import com.muteify.app.core.playback.LocalAudioPlayer
import com.muteify.app.core.playback.PlaybackService
import com.muteify.app.core.playback.PlaybackStore
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.data.ai.AiSettings
import com.muteify.app.data.ai.Assistant
import com.muteify.app.data.ai.AssistantTools
import com.muteify.app.data.ai.Wire
import com.muteify.app.data.charts.ChartsRepository
import com.muteify.app.data.cover.PlaylistCovers
import com.muteify.app.data.download.DownloadRepository
import com.muteify.app.data.download.DownloadRunner
import com.muteify.app.data.download.RangeDownloader
import com.muteify.app.data.explore.ExploreRepository
import com.muteify.app.data.explore.GenreCovers
import com.muteify.app.data.importer.LinkImporter
import com.muteify.app.data.importer.PlaylistLinkOpener
import com.muteify.app.data.importer.shared.SharedPlaylistImporter
import com.muteify.app.data.importer.spotify.SpotifyImporter
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.lyrics.LyricsRepository
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.radio.PlaylistSuggestions
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.share.PlaylistSharer
import com.muteify.app.data.sync.PlaylistSyncService
import com.muteify.app.data.update.AppUpdater
import com.muteify.app.data.versions.SongPages
import com.muteify.app.data.versions.SongVersions
import com.muteify.app.data.youtube.YouTubeAudioStreams
import com.muteify.app.data.youtube.YouTubeMusicClient
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.feature.common.SongActions
import com.muteify.app.navigation.AppShortcuts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

/** Room for covers on disk; once loaded they show offline and are not downloaded again. */
private const val COVER_CACHE_BYTES = 256L * 1024 * 1024

/**
 * Manual dependency container. The graph is small, so a DI framework would add build
 * time and code generation without paying for itself yet.
 */
class AppContainer(application: Application) {
    /** Application context, for strings resolved outside the UI (in the current language). */
    val context: Context = application
    val database: MuteifyDatabase by lazy { MuteifyDatabase.create(application) }
    val library: LibraryRepository by lazy { LibraryRepository(database) }
    val preferences: UserPreferencesRepository by lazy { UserPreferencesRepository(application) }
    val http: OkHttpClient by lazy { createHttpClient(application) }
    /** Work that must outlive a screen, such as matching a playlist after it is saved. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** The online catalog; YouTube Music behind [MusicCatalog]. */
    val catalog: MusicCatalog by lazy { YouTubeMusicClient(http) }
    val spotify: SpotifyImporter by lazy { SpotifyImporter(http) }
    val linkImporter: LinkImporter by lazy {
        LinkImporter(spotify = spotify, youtube = YouTubeImporter(catalog), shared = SharedPlaylistImporter(catalog))
    }
    private val playlistLinks: PlaylistLinkOpener by lazy { PlaylistLinkOpener(linkImporter, library) }
    val charts: ChartsRepository by lazy { ChartsRepository(spotify, playlistLinks, context) }
    val matching: MatchingService by lazy {
        MatchingService(database.providerSourceDao(), database.trackDao(), catalog, applicationScope)
    }
    val playlistSync: PlaylistSyncService by lazy {
        PlaylistSyncService(library, linkImporter, matching, applicationScope)
    }
    val lyrics: LyricsRepository by lazy { LyricsRepository(http, application.cacheDir) }
    val genreCovers: GenreCovers by lazy { GenreCovers(application, catalog) }
    val explore: ExploreRepository by lazy { ExploreRepository(application, catalog, playlistLinks, preferences) }
    val radio: MusicRadio by lazy { MusicRadio(catalog, library, preferences, matching) }
    val versions: SongVersions by lazy { SongVersions(catalog) }
    val songPages: SongPages by lazy { SongPages(catalog, library::albumOf) }
    val playlistCovers: PlaylistCovers by lazy { PlaylistCovers(context, library, applicationScope) }
    val suggestions: PlaylistSuggestions by lazy { PlaylistSuggestions(catalog, matching) }
    /** Offline playlists: what is kept, and the files on the device. */
    val downloads: DownloadRepository by lazy {
        DownloadRepository(application, database.downloadDao(), preferences, applicationScope)
    }
    /** Fetches queued downloads; run by [com.muteify.app.data.download.DownloadWorker]. */
    val downloadRunner: DownloadRunner by lazy {
        DownloadRunner(database.downloadDao(), matching, YouTubeAudioStreams(http), RangeDownloader(http), downloads.directory)
    }
    val player: PlayerController by lazy {
        PlayerController(matching, offline = downloads, local = LocalAudioPlayer(application)).apply {
            val store = PlaybackStore(application)
            store.load()?.let(::restore)
            restoreShuffleModes(store.loadShuffleModes())
            store.observe(applicationScope, state)
            store.observeShuffleModes(applicationScope, shuffleModes)
            AppShortcuts.follow(application, state, applicationScope)
            onActive = { PlaybackService.start(application) }
            autoplay = radio
            onPlayed = { trackId, positionMs, completed, source ->
                applicationScope.launch { library.recordPlay(trackId, positionMs, completed, source) }
            }
        }
    }
    /** Builds the links that share a playlist with another Muteify. */
    val sharer: PlaylistSharer by lazy { PlaylistSharer(library, matching) }
    val songActions: SongActions by lazy { SongActions(context, library, player, radio, applicationScope) }
    /** The chat that controls the app through a model the user connects. */
    val assistant: Assistant by lazy {
        val audio = context.getSystemService(AudioManager::class.java)
        Assistant(AiSettings(context), Wire(http), AssistantTools(catalog, library, player, radio, audio))
    }
    val updater: AppUpdater by lazy {
        AppUpdater(application, http, preferences, applicationScope, isPlaying = { player.state.value.isPlaying })
    }
}

class MuteifyApplication : Application(), SingletonImageLoader.Factory {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // Keeps kept playlists' downloads in step with their songs, and resumes unfinished ones.
        container.downloads.start()
        container.playlistCovers.sweep()
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLocale.wrap(base))

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("covers").toOkioPath())
                    .maxSizeBytes(COVER_CACHE_BYTES)
                    .build()
            }
            .build()
}

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as MuteifyApplication).container

/** Creates a ViewModel with access to the [AppContainer]. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = (LocalContext.current.applicationContext as MuteifyApplication).container
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
