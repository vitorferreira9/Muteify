package com.muteify.app.core.playback

import android.os.SystemClock
import com.muteify.app.core.common.UiText
import java.util.concurrent.atomic.AtomicLong

/**
 * A track waiting to play; the YouTube video is looked up only when its turn comes. [uid]
 * tells apart two entries of the same track, so the queue can be reordered and edited.
 *
 * A [suggested] song was added by autoplay: it joins the library only when it plays, so
 * until then [trackId] is 0 and [videoId] says what to play.
 *
 * A podcast [episode] never joins the library: [videoId] is what plays, there is no radio
 * after it and no lyrics.
 */
data class QueueItem(
    val trackId: Long,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long?,
    val uid: Long = nextUid.incrementAndGet(),
    val videoId: String? = null,
    val suggested: Boolean = false,
    val episode: Boolean = false,
    /** Added by Smart Shuffle between the list's songs; leaves the queue when it is turned off. */
    val smart: Boolean = false,
    /**
     * A version the user picked (a live take, a clip): saved as its own track, never merged
     * into a library song with the same title and artist.
     */
    val exactVersion: Boolean = false,
) {
    /** Saved in the library; a suggestion is not until its turn comes. */
    val isSaved: Boolean get() = trackId > 0

    private companion object {
        val nextUid = AtomicLong()
    }
}

/** The album, playlist or artist a queue was started from, named at the top of Now Playing. */
data class PlaybackContext(val kind: Kind, val name: String) {
    enum class Kind { ALBUM, PLAYLIST, ARTIST, PODCAST }
}

enum class PlayerStatus { IDLE, RESOLVING, BUFFERING, PLAYING, PAUSED }

enum class RepeatMode { OFF, ALL, ONE }

/**
 * Shuffle, as Spotify cycles it: off, shuffled, then Smart Shuffle, which also mixes songs
 * like the list's into it (marked [QueueItem.smart]).
 */
enum class ShuffleMode {
    OFF, ON, SMART;

    fun next(): ShuffleMode = when (this) {
        OFF -> ON
        ON -> SMART
        SMART -> OFF
    }
}

data class PlaybackState(
    val queue: List<QueueItem> = emptyList(),
    val index: Int = -1,
    val status: PlayerStatus = PlayerStatus.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val message: UiText? = null,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeat: RepeatMode = RepeatMode.OFF,
    /** Where the queue came from ([PlaybackSource]), so only that list marks what plays. */
    val source: String? = null,
    /** What to name as the queue's origin; null for a search, a mix or a single song. */
    val context: PlaybackContext? = null,
    /** Increases with every new queue; the UI opens Now Playing when it changes. */
    val session: Int = 0,
    /** Increases when Now Playing should open without a new queue (see [PlayerController.play]). */
    val expandRequest: Int = 0,
    /** Sleep timer: when to pause, in [SystemClock.elapsedRealtime] milliseconds. */
    val sleepAt: Long? = null,
    /** Sleep timer set to pause when the current song ends. */
    val sleepAtEndOfTrack: Boolean = false,
) {
    val shuffle: Boolean get() = shuffleMode != ShuffleMode.OFF

    val sleepTimerOn: Boolean get() = sleepAt != null || sleepAtEndOfTrack

    val current: QueueItem? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index < queue.lastIndex || (repeat == RepeatMode.ALL && queue.isNotEmpty())
    val isPlaying: Boolean get() = status == PlayerStatus.PLAYING || status == PlayerStatus.BUFFERING

    /** Whether the queue came from [source] (paused counts too). */
    fun isFrom(source: String): Boolean = this.source == source && current != null

    /** Whether library track [trackId] is the current song of a queue from [source]. */
    fun isCurrent(source: String, trackId: Long): Boolean = isFrom(source) && current?.trackId == trackId
}
