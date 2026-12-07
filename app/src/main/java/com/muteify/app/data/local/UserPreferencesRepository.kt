package com.muteify.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.muteify.app.domain.model.PlaybackProvider

private val Context.userPreferences: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

data class UserPreferences(
    val onboardingDone: Boolean,
    val displayName: String,
    val playbackProvider: PlaybackProvider,
)

class UserPreferencesRepository(context: Context) {
    private val store = context.applicationContext.userPreferences

    val preferences: Flow<UserPreferences> = store.data.map { prefs ->
        UserPreferences(
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
            displayName = prefs[DISPLAY_NAME].orEmpty(),
            playbackProvider = PlaybackProvider.fromId(prefs[PLAYBACK_PROVIDER]),
        )
    }

    suspend fun completeOnboarding(displayName: String) {
        store.edit {
            it[DISPLAY_NAME] = displayName.trim()
            it[ONBOARDING_DONE] = true
        }
    }

    suspend fun setDisplayName(displayName: String) {
        store.edit { it[DISPLAY_NAME] = displayName.trim() }
    }

    suspend fun setPlaybackProvider(provider: PlaybackProvider) {
        store.edit { it[PLAYBACK_PROVIDER] = provider.id }
    }

    private companion object {
        val PLAYBACK_PROVIDER = stringPreferencesKey("playback_provider")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
    }
}
