package com.muteify.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.data.explore.ExploreRepository
import com.muteify.app.data.youtube.YtChartPlaylist
import com.muteify.app.data.youtube.YtCharts
import com.muteify.app.data.youtube.YtGenre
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
    val charts: YtCharts? = null,
    val chartsFailed: Boolean = false,
    val genres: List<YtGenre> = emptyList(),
    /** browseId of the chart being opened. */
    val opening: String? = null,
    val error: UiText? = null,
)

/** Explore of the empty search: a country's charts and YouTube Music's genres. */
class ExploreViewModel(private val explore: ExploreRepository) : ViewModel() {

    private val _state = MutableStateFlow(ExploreUiState(country = explore.country, deviceCountry = explore.deviceCountry))
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    private var language: String? = null
    private var chartsJob: Job? = null

    /** Loads the pages in [language] (the app's), again when it changes. */
    fun start(language: String) {
        if (language == this.language) return
        this.language = language
        loadCharts()
        viewModelScope.launch {
            val genres = runCatchingCancellable { explore.genres(language) }.getOrElse { explore.fallbackGenres() }
            _state.update { it.copy(genres = genres) }
        }
    }

    fun selectCountry(country: String) {
        if (country == _state.value.country) return
        explore.country = country
        _state.update { it.copy(country = country, error = null) }
        loadCharts()
    }

    fun retry() = loadCharts()

    fun open(chart: YtChartPlaylist, onOpened: (Long) -> Unit) {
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
}
