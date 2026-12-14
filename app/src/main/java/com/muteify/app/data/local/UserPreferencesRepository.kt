package com.muteify.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.muteify.app.domain.model.PlaybackProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPreferences: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences",
    // The Explore country used to live in SharedPreferences ("explore"); moved here once.
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "explore", setOf("country"))) },
)

data class UserPreferences(
    val onboardingDone: Boolean,
    val displayName: String,
    val playbackProvider: PlaybackProvider,
    /** Download new versions from GitHub and install them when the app is idle. */
    val autoUpdate: Boolean,
    /** When the queue ends, keep playing songs like the last one. */
    val autoplay: Boolean,
    /** Download offline playlists only on Wi-Fi (unmetered networks), not on mobile data. */
    val downloadWifiOnly: Boolean,
)

class UserPreferencesRepository(context: Context) {
    private val store = context.applicationContext.userPreferences

    val preferences: Flow<UserPreferences> = store.data.map { prefs ->
        UserPreferences(
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
            displayName = prefs[DISPLAY_NAME].orEmpty(),
            playbackProvider = PlaybackProvider.fromId(prefs[PLAYBACK_PROVIDER]),
            autoUpdate = prefs[AUTO_UPDATE] ?: true,
            autoplay = prefs[AUTOPLAY] ?: true,
            downloadWifiOnly = prefs[DOWNLOAD_WIFI_ONLY] ?: false,
        )
    }

    /** Searches that led to a song, latest first. */
    val recentSearches: Flow<List<String>> = store.data.map { it.recentSearches() }

    /** Puts [query] first in the recent searches, once, keeping [MAX_RECENT_SEARCHES]. */
    suspend fun addRecentSearch(query: String) {
        val q = query.trim().takeIf { it.isNotEmpty() } ?: return
        store.edit { prefs ->
            val others = prefs.recentSearches().filterNot { it.equals(q, ignoreCase = true) }
            prefs[RECENT_SEARCHES] = (listOf(q) + others).take(MAX_RECENT_SEARCHES).joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        store.edit { prefs ->
            prefs[RECENT_SEARCHES] = prefs.recentSearches().filterNot { it == query }.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        store.edit { it.remove(RECENT_SEARCHES) }
    }

    /** Stored one per line. */
    private fun Preferences.recentSearches(): List<String> =
        this[RECENT_SEARCHES].orEmpty().split('\n').filter { it.isNotBlank() }

    /** The country whose charts Explore shows, as chosen; null until the user picks one. */
    val exploreCountry: Flow<String?> = store.data.map { it[EXPLORE_COUNTRY] }

    suspend fun setExploreCountry(country: String) {
        store.edit { it[EXPLORE_COUNTRY] = country }
    }

    /** When the app last asked GitHub for a new version, in epoch milliseconds. */
    val lastUpdateCheck: Flow<Long> = store.data.map { it[LAST_UPDATE_CHECK] ?: 0L }

    suspend fun setAutoUpdate(enabled: Boolean) {
        store.edit { it[AUTO_UPDATE] = enabled }
    }

    suspend fun setAutoplay(enabled: Boolean) {
        store.edit { it[AUTOPLAY] = enabled }
    }

    suspend fun setDownloadWifiOnly(enabled: Boolean) {
        store.edit { it[DOWNLOAD_WIFI_ONLY] = enabled }
    }

    suspend fun setLastUpdateCheck(epochMs: Long) {
        store.edit { it[LAST_UPDATE_CHECK] = epochMs }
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

    private companion object {
        val PLAYBACK_PROVIDER = stringPreferencesKey("playback_provider")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        /** Named as in the SharedPreferences it was migrated from. */
        val EXPLORE_COUNTRY = stringPreferencesKey("country")
        const val MAX_RECENT_SEARCHES = 8
    }
}
