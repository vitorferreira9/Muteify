package com.muteify.app.feature.home

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.charts.Chart
import com.muteify.app.data.charts.ChartCard
import com.muteify.app.data.charts.ChartsRepository
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.MixSeed
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeFilter(@StringRes val label: Int) {
    ALL(R.string.filter_all), PLAYLISTS(R.string.label_playlists), ALBUMS(R.string.label_albums), TRACKS(R.string.label_songs)
}

data class HomeUiState(
    val loading: Boolean = true,
    val displayName: String = "",
    val filter: HomeFilter = HomeFilter.ALL,
    val playlists: List<PlaylistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    /** What the user listened to lately, latest first. */
    val recentlyPlayed: List<Track> = emptyList(),
) {
    val isLibraryEmpty: Boolean get() = !loading && playlists.isEmpty() && recentTracks.isEmpty()
    fun shows(section: HomeFilter) = filter == HomeFilter.ALL || filter == section
}

class HomeViewModel(
    private val library: LibraryRepository,
    preferences: UserPreferencesRepository,
    private val charts: ChartsRepository,
    private val player: PlayerController,
    private val radio: MusicRadio,
) : ViewModel() {
    val playback: StateFlow<PlaybackState> = player.state

    /** "Mix <artist>" cards: radios of the artists played most lately. */
    val mixes: StateFlow<List<MixSeed>> =
        library.observeMixSeeds(limit = 6).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Artist whose mix is being put together, for a spinner on its card. */
    private val _openingMix = MutableStateFlow<Long?>(null)
    val openingMix: StateFlow<Long?> = _openingMix.asStateFlow()
    private val _mixError = MutableStateFlow<UiText?>(null)
    val mixError: StateFlow<UiText?> = _mixError.asStateFlow()

    fun playMix(mix: MixSeed) {
        if (_openingMix.value != null) return
        _openingMix.value = mix.artistId
        _mixError.value = null
        viewModelScope.launch {
            try {
                val seed = library.track(mix.seedTrackId)
                    ?.toQueueItem()
                val queue = seed?.let { radio.mix(it) }.orEmpty()
                if (queue.isEmpty()) {
                    _mixError.value = UiText.of(R.string.error_mix, mix.artistName)
                } else {
                    player.play(queue, 0, PlaybackSource.mix(mix.artistId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _mixError.value = e.userMessage(UiText.of(R.string.error_mix, mix.artistName))
            } finally {
                _openingMix.value = null
            }
        }
    }
    private val filter = MutableStateFlow(HomeFilter.ALL)

    /** The 8 playlists of the grid at the top: the most played lately, then the latest. */
    val topPlaylists: StateFlow<List<PlaylistSummary>> =
        library.observeMostPlayedPlaylists(count = 8).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val chartCards: StateFlow<List<ChartCard>> = charts.cards
    /** Chart being imported right now, to show a spinner on its card. */
    private val _opening = MutableStateFlow<String?>(null)
    val opening: StateFlow<String?> = _opening.asStateFlow()
    private val _chartError = MutableStateFlow<UiText?>(null)
    val chartError: StateFlow<UiText?> = _chartError.asStateFlow()

    init {
        viewModelScope.launch { charts.refresh() }
    }

    /** Opens the saved copy of a chart, importing it the first time. */
    fun openChart(chart: Chart, onOpened: (Long) -> Unit) {
        if (_opening.value != null) return
        _opening.value = chart.playlistId
        _chartError.value = null
        viewModelScope.launch {
            try {
                onOpened(charts.open(chart))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chartError.value = e.userMessage(UiText.of(R.string.error_chart, chart.title))
            } finally {
                _opening.value = null
            }
        }
    }

    val state: StateFlow<HomeUiState> = combine(
        preferences.preferences.map { it.displayName },
        filter,
        library.observePlaylists(limit = 12),
        library.observeAlbums().map { it.take(12) },
        library.observeRecentTracks(limit = 8),
        library.observeRecentlyPlayed(limit = 12),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HomeUiState(
            loading = false,
            displayName = values[0] as String,
            filter = values[1] as HomeFilter,
            playlists = values[2] as List<PlaylistSummary>,
            albums = values[3] as List<AlbumSummary>,
            recentTracks = values[4] as List<Track>,
            recentlyPlayed = values[5] as List<Track>,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Plays a recently played song; autoplay carries on with songs like it. */
    fun play(track: Track) {
        player.play(listOf(track.toQueueItem()), 0, PlaybackSource.RECENT)
    }

    fun setFilter(value: HomeFilter) {
        filter.value = value
    }
}
