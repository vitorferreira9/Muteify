package com.muteify.app.data.download

import android.util.Log
import com.muteify.app.core.database.dao.DownloadDao
import com.muteify.app.core.database.entity.DownloadEntity
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.youtube.AudioStreamUrl
import com.muteify.app.data.youtube.YouTubeAudioStreams
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException

/** Songs finished in this run, and how many are still waiting. */
data class DownloadRunProgress(val finished: Int, val remaining: Int)

/**
 * Works through the download queue: for each song, its YouTube Music match (the same one the
 * player uses), the audio stream at the chosen quality, then the file itself. A few songs go
 * at once, which hides the second or two each stream lookup takes.
 */
class DownloadRunner(
    private val dao: DownloadDao,
    private val matching: MatchingService,
    private val streams: YouTubeAudioStreams,
    private val ranges: RangeDownloader,
    private val directory: File,
) {

    suspend fun run(onProgress: suspend (DownloadRunProgress) -> Unit) = coroutineScope {
        // A job stopped mid-song (network lost, app killed) left it marked as downloading.
        dao.requeueInterrupted()
        val finished = AtomicInteger()
        onProgress(DownloadRunProgress(0, dao.pendingCount()))
        repeat(PARALLEL) {
            launch {
                while (true) {
                    val next = dao.nextQueued() ?: break
                    if (dao.claim(next.trackId) == 0) continue // another job took it
                    downloadOne(next)
                    onProgress(DownloadRunProgress(finished.incrementAndGet(), dao.pendingCount()))
                }
            }
        }
    }

    private suspend fun downloadOne(row: DownloadEntity) {
        val trackId = row.trackId
        val quality = AudioQuality.fromOrdinal(row.quality)
        try {
            var videoId = matching.videoFor(trackId)
            if (videoId == null) {
                dao.fail(trackId, DownloadEntity.STATE_FAILED)
                return
            }
            var stream = try {
                streams.find(videoId, quality)
            } catch (e: ContentNotAvailableException) {
                // Blocked or removed video: the next best match may play.
                Log.w(TAG, "video $videoId unavailable, trying another match", e)
                val other = matching.videoFor(trackId, exclude = setOf(videoId))
                if (other == null) {
                    dao.fail(trackId, DownloadEntity.STATE_FAILED)
                    return
                }
                videoId = other
                streams.find(other, quality)
            }
            if (stream == null) {
                dao.fail(trackId, DownloadEntity.STATE_FAILED)
                return
            }
            val part = File(directory, "$trackId.${stream.bitrateKbps}.${stream.extension}${DownloadRepository.PART_SUFFIX}")
            val size = try {
                fetch(trackId, stream, part)
            } catch (e: StreamUrlExpiredException) {
                // Stream URLs last some hours; a resumed download may hold an old one.
                stream = streams.find(videoId, quality) ?: throw e
                fetch(trackId, stream, part)
            }
            val fileName = "$trackId.${stream.extension}"
            val target = File(directory, fileName)
            target.delete()
            check(part.renameTo(target)) { "could not move ${part.name}" }
            dao.complete(trackId, videoId, fileName, size, stream.bitrateKbps, System.currentTimeMillis())
            // Removed from every kept playlist while it downloaded.
            if (dao.find(trackId) == null) target.delete()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "download of track $trackId failed (try ${row.attempts + 1})", e)
            dao.fail(trackId, if (row.attempts + 1 >= MAX_ATTEMPTS) DownloadEntity.STATE_FAILED else DownloadEntity.STATE_QUEUED)
        }
    }

    private suspend fun fetch(trackId: Long, stream: AudioStreamUrl, part: File): Long =
        ranges.download(stream.url, part, stream.contentLength) { done, total -> dao.progress(trackId, done, total) }

    private companion object {
        const val PARALLEL = 3
        const val MAX_ATTEMPTS = 3
        const val TAG = "MuteifyDownloads"
    }
}
