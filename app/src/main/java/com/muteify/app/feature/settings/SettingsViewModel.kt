package com.muteify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.data.local.UserPreferences
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.repository.LibraryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: UserPreferencesRepository, library: LibraryRepository) : ViewModel() {
    /** Playlist and favorite counts, for "6 playlists · 12 favorites" on the profile card. */
    val stats: StateFlow<Pair<Int, Int>?> = combine(library.observePlaylists(), library.observeFavorites()) { playlists, favorites ->
        playlists.size to favorites.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setAutoplay(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoplay(enabled) }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoUpdate(enabled) }
    }

    val state: StateFlow<UserPreferences?> =
        preferences.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveName(name: String) {
        viewModelScope.launch { preferences.setDisplayName(name.trim()) }
    }
}
