package com.muteify.app.data.charts

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import com.muteify.app.R
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.data.importer.PlaylistLinkOpener
import com.muteify.app.data.importer.spotify.SpotifyImporter
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One of Spotify's public chart playlists shown on Home. */
data class Chart(val playlistId: String, val title: String, @StringRes val subtitle: Int) {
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
    private val opener: PlaylistLinkOpener,
    private val context: Context,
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
                    val image = runCatchingCancellable { spotify.preview(chart.playlistId).second }
                        .onFailure { Log.w(TAG, "cover of ${chart.title} failed", it) }
                        .getOrNull()
                    ChartCard(chart, image)
                }
            }.awaitAll()
        }
        _cards.value = loaded
        if (loaded.any { it.imageUrl != null }) loadedAt = clock()
    }

    /** Library id of the chart: the saved copy, or a new import. Throws on network errors. */
    suspend fun open(chart: Chart): Long =
        opener.open(chart.url, chart.title, context.getString(R.string.chart_description))

    companion object {
        private const val TAG = "MuteifyCharts"
        private val TTL_MS = 1.hours.inWholeMilliseconds
        val CHARTS = listOf(
            Chart("37i9dQZEVXbMXbN3EUUhlg", "Top 50 Brasil", R.string.chart_most_played_brazil),
            Chart("37i9dQZF1DX0FOF1IUWK1W", "Top Brasil", R.string.chart_hits_now),
            Chart("37i9dQZEVXbMDoHDwVN2tF", "Top 50 Global", R.string.chart_most_played_world),
            Chart("37i9dQZEVXbLRQDuF5jeBp", "Top 50 EUA", R.string.chart_most_played_usa),
            Chart("37i9dQZF1DXcBWIGoYBM5M", "Today's Top Hits", R.string.chart_international_hits),
        )
    }
}
