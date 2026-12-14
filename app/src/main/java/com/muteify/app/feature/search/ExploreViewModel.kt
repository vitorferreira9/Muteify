package com.muteify.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.data.explore.ExploreRepository
import com.muteify.app.data.explore.GenreCovers
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteChartPlaylist
import com.muteify.app.domain.catalog.RemoteCharts
import com.muteify.app.domain.catalog.RemoteGenre
import com.muteify.app.domain.catalog.RemotePodcast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    /** ISO code of the country whose charts are shown, or [ExploreRepository.GLOBAL]. */
    val country: String,
    /** The device's country, offered first; null when YouTube Music has no charts for it. */
    val deviceCountry: String?,
    /** Null while loading. */
    val charts: RemoteCharts? = null,
    val chartsFailed: Boolean = false,
    val genres: List<RemoteGenre> = emptyList(),
    /** Shows the catalog features now; empty while loading or when that fails. */
    val podcasts: List<RemotePodcast> = emptyList(),
    /** browseId of the chart being opened. */
    val opening: String? = null,
    val error: UiText? = null,
)

/** Explore of the empty search: a country's charts, popular podcasts and YouTube Music's genres. */
class ExploreViewModel(
    private val explore: ExploreRepository,
    private val catalog: MusicCatalog,
    private val covers: GenreCovers,
) : ViewModel() {

    /** A genre's cover already known, to draw it at once. */
    fun cachedCover(genre: String): String? = covers.cached(genre)

    /** A genre's cover, looked up when it is not known yet; null when there is none. */
    suspend fun cover(genre: String): String? = covers.cover(genre)

    private val _state = MutableStateFlow(ExploreUiState(country = explore.defaultCountry, deviceCountry = explore.deviceCountry))
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    private var language: String? = null
    private var chartsJob: Job? = null

    /** Loads the pages in [language] (the app's), again when it changes. */
    fun start(language: String) {
        if (language == this.language) return
        val first = this.language == null
        this.language = language
        if (first) {
            // The saved country is read once; the charts wait for it.
            viewModelScope.launch {
                val country = explore.country()
                _state.update { it.copy(country = country) }
                loadCharts()
            }
        } else {
            loadCharts()
        }
        viewModelScope.launch {
            val genres = runCatchingCancellable { explore.genres(language) }.getOrElse { explore.fallbackGenres() }
            _state.update { it.copy(genres = genres) }
        }
        viewModelScope.launch {
            val podcasts = runCatchingCancellable { catalog.popularPodcasts() }.getOrNull().orEmpty()
            _state.update { it.copy(podcasts = podcasts.take(MAX_PODCASTS)) }
        }
    }

    fun selectCountry(country: String) {
        if (country == _state.value.country) return
        viewModelScope.launch { explore.setCountry(country) }
        _state.update { it.copy(country = country, error = null) }
        loadCharts()
    }

    fun retry() = loadCharts()

    fun open(chart: RemoteChartPlaylist, onOpened: (Long) -> Unit) {
        if (_state.value.opening != null) return
        _state.update { it.copy(opening = chart.browseId, error = null) }
        viewModelScope.launch {
            try {
                onOpened(explore.open(chart))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.userMessage(UiText.of(R.string.error_chart, chart.title))) }
            } finally {
                _state.update { it.copy(opening = null) }
            }
        }
    }

    private fun loadCharts() {
        val language = language ?: return
        val country = _state.value.country
        chartsJob?.cancel()
        _state.update { it.copy(charts = null, chartsFailed = false) }
        chartsJob = viewModelScope.launch {
            runCatchingCancellable { explore.charts(country, language) }
                .onSuccess { charts -> _state.update { it.copy(charts = charts) } }
                .onFailure { _state.update { it.copy(chartsFailed = true) } }
        }
    }

    private companion object {
        const val MAX_PODCASTS = 20
    }
}
