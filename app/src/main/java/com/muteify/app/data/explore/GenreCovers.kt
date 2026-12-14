package com.muteify.app.data.explore

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.SearchKind
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Cover art for the genre tiles of Explore: the cover of the top YouTube Music song for the
 * genre's query. Kept for a week on disk, so the grid shows its covers at once and only a
 * few searches run per week; the images themselves are in the image loader's disk cache.
 */
class GenreCovers(
    context: Context,
    private val catalog: MusicCatalog,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences("genre_covers", Context.MODE_PRIVATE)
    private val memory = ConcurrentHashMap<String, String>()
    /** A grid opens a dozen tiles at once; a few searches at a time is enough. */
    private val searches = Semaphore(3)

    /** The saved cover, even if old; null when none was found yet. */
    fun cached(query: String): String? = memory[query] ?: prefs.getString(urlKey(query), null)?.also { memory[query] = it }

    /** The cover, searched again when the saved one is older than a week. Null on failure. */
    suspend fun cover(query: String): String? {
        val saved = cached(query)
        if (saved != null && clock() - prefs.getLong(timeKey(query), 0) < TTL_MS) return saved
        return searches.withPermit {
            runCatchingCancellable {
                catalog.search(query, SearchKind.SONGS).firstNotNullOfOrNull { it.thumbnailUrl }
            }.onSuccess { url ->
                if (url != null) {
                    memory[query] = url
                    prefs.edit { putString(urlKey(query), url).putLong(timeKey(query), clock()) }
                }
            }.onFailure {
                Log.w(TAG, "cover for $query failed", it)
            }.getOrNull() ?: saved
        }
    }

    private fun urlKey(query: String) = "url:$query"
    private fun timeKey(query: String) = "at:$query"

    private companion object {
        const val TAG = "MuteifyGenreCovers"
        val TTL_MS = 7.days.inWholeMilliseconds
    }
}
