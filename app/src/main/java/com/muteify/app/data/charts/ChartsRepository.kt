package com.muteify.app.data.charts

import android.util.Log
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.importer.LinkImporter
import com.muteify.app.data.importer.spotify.SpotifyImporter
import com.muteify.app.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One of Spotify's public chart playlists shown on Home. */
data class Chart(val playlistId: String, val title: String, val subtitle: String) {
    val url: String get() = "https://open.spotify.com/playlist/$playlistId"
}

/** A chart with the cover Spotify currently gives it (null until loaded or when it fails). */
data class ChartCard(val chart: Chart, val imageUrl: String?)

/**
 * Spotify's chart playlists ("Top 50 - Brasil" and others). Covers are read from the public
 * embed once per [TTL_MS]; opening a chart imports it like any Spotify link (or reuses the
 * copy already saved), so it then syncs like any imported playlist.
 */
class ChartsRepository(
    private val spotify: SpotifyImporter,
    private val importer: LinkImporter,
    private val library: LibraryRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _cards = MutableStateFlow(CHARTS.map { ChartCard(it, null) })
    val cards: StateFlow<List<ChartCard>> = _cards.asStateFlow()

    private val mutex = Mutex()
    private var loadedAt = 0L

    /** Loads covers unless they were loaded recently. */
    suspend fun refresh() = mutex.withLock {
        if (clock() - loadedAt < TTL_MS) return@withLock
        val loaded = coroutineScope {
            CHARTS.map { chart ->
                async {
                    val image = try {
                        spotify.preview(chart.playlistId).second
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "cover of ${chart.title} failed", e)
                        null
                    }
                    ChartCard(chart, image)
                }
            }.awaitAll()
        }
        _cards.value = loaded
        if (loaded.any { it.imageUrl != null }) loadedAt = clock()
    }

    /** Library id of the chart: the saved copy, or a new import. Throws on network errors. */
    suspend fun open(chart: Chart): Long {
        library.playlistIdBySource(chart.url)?.let { return it }
        val playlist = importer.import(ImportLinkParser.parse(chart.url))
        return library.saveImportedPlaylist(
            name = chart.title,
            provider = playlist.provider,
            sourceUrl = playlist.sourceUrl,
            items = playlist.tracks,
            description = "Parada do Spotify",
            artworkUrl = playlist.artworkUrl,
        )
    }

    companion object {
        private const val TAG = "MuteifyCharts"
        private const val TTL_MS = 60 * 60 * 1000L
        val CHARTS = listOf(
            Chart("37i9dQZEVXbMXbN3EUUhlg", "Top 50 Brasil", "As mais tocadas no Brasil"),
            Chart("37i9dQZF1DX0FOF1IUWK1W", "Top Brasil", "Os hits do momento"),
            Chart("37i9dQZEVXbMDoHDwVN2tF", "Top 50 Global", "As mais tocadas no mundo"),
            Chart("37i9dQZEVXbLRQDuF5jeBp", "Top 50 EUA", "As mais tocadas nos EUA"),
            Chart("37i9dQZF1DXcBWIGoYBM5M", "Today's Top Hits", "Hits internacionais"),
        )
    }
}
