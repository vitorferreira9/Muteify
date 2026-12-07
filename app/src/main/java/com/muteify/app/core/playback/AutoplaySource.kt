package com.muteify.app.core.playback

/**
 * Songs to keep playing when the queue ends, as Spotify's autoplay does. The player asks
 * for more near the end of the queue, seeded with the video playing now.
 */
interface AutoplaySource {
    /** The "Autoplay" setting. */
    suspend fun isEnabled(): Boolean

    /** Songs like [seedVideoId]'s, as [QueueItem.suggested] items not yet in the library. */
    suspend fun related(seedVideoId: String): List<QueueItem>

    /** Saves a suggested song in the library when its turn comes; returns its track id. */
    suspend fun trackIdFor(item: QueueItem): Long
}
