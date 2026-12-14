package com.muteify.app.feature.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.versions.SongVersion
import com.muteify.app.data.versions.SongVersions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface VersionsState {
    data object Loading : VersionsState
    data class Loaded(val versions: List<SongVersion>) : VersionsState
    data class Failed(val message: UiText) : VersionsState
}

/** Other versions of one song ([title] by [artist]) on YouTube Music, for [VersionsSheet]. */
class VersionsViewModel(
    versions: SongVersions,
    private val radio: MusicRadio,
    private val player: PlayerController,
    title: String,
    artist: String,
) : ViewModel() {
    private val _state = MutableStateFlow<VersionsState>(VersionsState.Loading)
    val state: StateFlow<VersionsState> = _state.asStateFlow()

    val playback: StateFlow<PlaybackState> = player.state

    init {
        viewModelScope.launch {
            _state.value = runCatchingCancellable { versions.find(title, artist) }.fold(
                onSuccess = { VersionsState.Loaded(it) },
                onFailure = { VersionsState.Failed(it.userMessage(UiText.of(R.string.error_search))) },
            )
        }
    }

    /** That exact version, not the song's usual match. */
    fun queueItem(version: SongVersion): QueueItem = radio.queueItem(version.song, exactVersion = true)

    fun play(version: SongVersion) = player.play(listOf(queueItem(version)), 0, PlaybackSource.SEARCH)
}
