package com.muteify.app.core.playback

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Keeps the queue, the current song and where it was across app restarts, so opening the
 * app picks up exactly where the listener stopped, paused at that second.
 */
class PlaybackStore(context: Context) {
    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    /** The last session, or null when there is none or it cannot be read. */
    fun load(): SavedPlayback? {
        val text = prefs.getString(KEY_QUEUE, null) ?: return null
        return try {
            val saved = json.decodeFromString<SavedQueue>(text)
            if (saved.queue.isEmpty()) return null
            SavedPlayback(
                queue = saved.queue.map { it.toItem() },
                index = saved.index.coerceIn(saved.queue.indices),
                positionMs = prefs.getLong(KEY_POSITION, 0L).coerceAtLeast(0L),
                source = saved.source,
                context = saved.context?.toContext(),
                shuffleMode = saved.shuffleMode?.let { runCatching { ShuffleMode.valueOf(it) }.getOrNull() }
                    ?: if (saved.shuffle) ShuffleMode.ON else ShuffleMode.OFF,
                repeat = runCatching { RepeatMode.valueOf(saved.repeat) }.getOrDefault(RepeatMode.OFF),
            )
        } catch (e: Exception) {
            Log.w(TAG, "could not read the saved queue", e)
            null
        }
    }

    /** The shuffle mode last chosen for each list ([PlaybackSource]), Spotify-style. */
    fun loadShuffleModes(): Map<String, ShuffleMode> {
        val text = prefs.getString(KEY_SHUFFLE_MODES, null) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, String>>(text)
                .mapNotNull { (source, mode) -> runCatching { source to ShuffleMode.valueOf(mode) }.getOrNull() }
                .toMap()
        } catch (e: Exception) {
            Log.w(TAG, "could not read the shuffle modes", e)
            emptyMap()
        }
    }

    /** Writes the shuffle mode of each list as it changes. */
    fun observeShuffleModes(scope: CoroutineScope, modes: StateFlow<Map<String, ShuffleMode>>) {
        scope.launch {
            modes.collect { map ->
                val text = json.encodeToString(map.mapValues { it.value.name })
                prefs.edit { putString(KEY_SHUFFLE_MODES, text) }
            }
        }
    }

    /**
     * Writes [state] as it changes: the queue when it or the current song changes, the
     * position every few seconds and whenever playback pauses. An emptied queue (the app
     * swiped away, the notification closed) is not written: like Spotify, the last song
     * stays to pick up next time.
     */
    fun observe(scope: CoroutineScope, state: StateFlow<PlaybackState>) {
        scope.launch {
            state.map(::SavedQueue).distinctUntilChanged().filter { it.queue.isNotEmpty() }.collect { saved ->
                prefs.edit { putString(KEY_QUEUE, json.encodeToString(SavedQueue.serializer(), saved)) }
            }
        }
        scope.launch {
            state.filter { it.current != null }
                .distinctUntilChangedBy { Triple(it.current?.uid, it.positionMs / POSITION_STEP_MS, it.isPlaying) }
                .collect { prefs.edit { putLong(KEY_POSITION, it.positionMs) } }
        }
    }

    private companion object {
        const val TAG = "PlaybackStore"
        const val KEY_QUEUE = "queue"
        const val KEY_POSITION = "position_ms"
        const val KEY_SHUFFLE_MODES = "shuffle_modes"
        const val POSITION_STEP_MS = 5_000L
    }
}

/** What [PlaybackStore.load] gives back to [PlayerController.restore]. */
data class SavedPlayback(
    val queue: List<QueueItem>,
    val index: Int,
    val positionMs: Long,
    val source: String?,
    val context: PlaybackContext?,
    val shuffleMode: ShuffleMode,
    val repeat: RepeatMode,
)

@Serializable
private data class SavedQueue(
    val queue: List<SavedItem>,
    val index: Int,
    val source: String? = null,
    val context: SavedContext? = null,
    /** Before Smart Shuffle: kept to read sessions saved by older versions. */
    val shuffle: Boolean = false,
    val shuffleMode: String? = null,
    val repeat: String = RepeatMode.OFF.name,
) {
    constructor(state: PlaybackState) : this(
        queue = state.queue.map(::SavedItem),
        index = state.index,
        source = state.source,
        context = state.context?.let { SavedContext(it.kind.name, it.name) },
        shuffle = state.shuffle,
        shuffleMode = state.shuffleMode.name,
        repeat = state.repeat.name,
    )
}

@Serializable
private data class SavedItem(
    val trackId: Long,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    val videoId: String? = null,
    val suggested: Boolean = false,
    val episode: Boolean = false,
    val smart: Boolean = false,
    val exactVersion: Boolean = false,
) {
    constructor(item: QueueItem) : this(
        item.trackId, item.title, item.artist, item.artworkUrl, item.durationMs, item.videoId, item.suggested, item.episode, item.smart,
        item.exactVersion,
    )

    fun toItem() = QueueItem(
        trackId = trackId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        videoId = videoId,
        suggested = suggested,
        episode = episode,
        smart = smart,
        exactVersion = exactVersion,
    )
}

@Serializable
private data class SavedContext(val kind: String, val name: String) {
    fun toContext(): PlaybackContext? =
        runCatching { PlaybackContext(PlaybackContext.Kind.valueOf(kind), name) }.getOrNull()
}
