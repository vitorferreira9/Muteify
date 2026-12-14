package com.muteify.app.core.playback

import com.muteify.app.core.common.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Finds the video that plays each queue entry, for [PlayerController]: one retry and a time
 * limit per lookup, a head start on the songs to come, and the videos that refused to play
 * embedded, which are not offered again for the same track.
 */
internal class VideoLookup(
    private val resolver: VideoResolver,
    private val scope: CoroutineScope,
    private val timeoutMs: Long = RESOLVE_TIMEOUT_MS,
    private val retryDelayMs: Long = RESOLVE_RETRY_DELAY_MS,
) {
    /** Videos that refused to play embedded, per track, so another match is tried. */
    private val refused = mutableMapOf<Long, MutableSet<String>>()
    private var prefetchJob: Job? = null

    /**
     * The video for [item], tried once more after a short pause, within [timeoutMs]. Throws
     * when both tries fail or time runs out; null when the track has no video.
     */
    suspend fun resolve(item: QueueItem): String? = try {
        withTimeout(timeoutMs) {
            runCatchingCancellable { videoFor(item.trackId) }
                .getOrElse {
                    delay(retryDelayMs)
                    videoFor(item.trackId)
                }
        }
    } catch (e: TimeoutCancellationException) {
        // Not a cancellation of the caller: report it as the failure it is.
        throw IllegalStateException("resolving ${item.title} timed out", e)
    }

    /**
     * Marks [videoId] as refused for [trackId]; returns how many videos that track has
     * refused so far, so the caller can give up after a few.
     */
    fun refuse(trackId: Long, videoId: String): Int {
        val tried = refused.getOrPut(trackId) { mutableSetOf() }
        tried += videoId
        return tried.size
    }

    /**
     * Looks up the videos of [upcoming] while the current song plays, so skipping or reaching
     * the end starts the next song without waiting for a search. Replaces any earlier
     * prefetch; only saved tracks are looked up.
     */
    fun prefetch(upcoming: List<QueueItem>) {
        val tracks = upcoming.filter { it.isSaved }.distinctBy { it.trackId }
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            tracks.forEach {
                try {
                    videoFor(it.trackId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Only a head start; the track is looked up again when its turn comes.
                    return@launch
                }
            }
        }
    }

    fun cancel() {
        prefetchJob?.cancel()
    }

    private suspend fun videoFor(trackId: Long): String? =
        resolver.videoFor(trackId, refused[trackId].orEmpty())

    companion object {
        /** Longest wait for a song's video, both tries included. */
        const val RESOLVE_TIMEOUT_MS = 45_000L
        const val RESOLVE_RETRY_DELAY_MS = 1_500L
    }
}
