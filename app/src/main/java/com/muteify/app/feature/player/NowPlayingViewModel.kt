package com.muteify.app.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.lyrics.LyricsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What Now Playing shows besides the player itself: the song's lyrics and the autoplay setting. */
class NowPlayingViewModel(
    private val lyrics: LyricsRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    /** Autoplay on: the queue marks the songs it added. */
    val autoplayOn: StateFlow<Boolean> = preferences.preferences.map { it.autoplay }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Lyrics of [item]: loading, then found or missing. Podcast episodes have none. */
    fun lyricsFor(item: QueueItem): Flow<LyricsUiState> = flow {
        if (item.episode) {
            emit(LyricsUiState.Missing)
            return@flow
        }
        emit(LyricsUiState.Loading)
        val found = lyrics.lyricsFor(item.trackId, item.title, item.artist, item.durationMs)
        emit(found?.let { LyricsUiState.Found(it) } ?: LyricsUiState.Missing)
    }
}
