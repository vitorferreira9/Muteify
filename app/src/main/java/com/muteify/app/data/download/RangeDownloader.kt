package com.muteify.app.data.download

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** The stream URL stopped working (it expired, or YouTube refused it): ask for a new one. */
class StreamUrlExpiredException(code: Int) : IOException("stream answered HTTP $code")

/**
 * Fetches a file in [CHUNK_BYTES] range requests, appending to [target]. YouTube serves its
 * streams fast in pieces but slows down a single long request, and pieces let a stopped
 * download resume where it was: whatever [target] already holds is not fetched again.
 */
class RangeDownloader(private val http: OkHttpClient) {

    /**
     * Downloads [url] into [target], resuming it; [onProgress] gets (bytes done, total) at
     * most every [PROGRESS_EVERY_MS]. Returns the file size. Cancelling the coroutine stops
     * between two reads and leaves the partial file for a later resume.
     */
    suspend fun download(
        url: String,
        target: File,
        knownLength: Long?,
        onProgress: suspend (done: Long, total: Long) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        var total = knownLength ?: -1L
        var lastReport = 0L
        val buffer = ByteArray(BUFFER_BYTES)
        RandomAccessFile(target, "rw").use { out ->
            var done = out.length()
            out.seek(done)
            while (total < 0 || done < total) {
                currentCoroutineContext().ensureActive()
                val end = done + CHUNK_BYTES - 1
                val request = Request.Builder().url(url).header("Range", "bytes=$done-$end").build()
                http.newCall(request).execute().use { response ->
                    when (response.code) {
                        206 -> response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.let { total = it }
                        // Whole file in one answer: start the file over.
                        200 -> {
                            out.setLength(0)
                            out.seek(0)
                            done = 0
                            total = response.body.contentLength()
                        }
                        // Asked past the end: the file is already complete.
                        416 -> if (done > 0) return@withContext done else throw IOException("empty stream")
                        403, 410 -> throw StreamUrlExpiredException(response.code)
                        else -> throw IOException("stream answered HTTP ${response.code}")
                    }
                    val input = response.body.byteStream()
                    var read = 0
                    while (input.read(buffer).also { read = it } >= 0) {
                        currentCoroutineContext().ensureActive()
                        out.write(buffer, 0, read)
                        done += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= PROGRESS_EVERY_MS) {
                            lastReport = now
                            onProgress(done, total.coerceAtLeast(done))
                        }
                    }
                }
                // Without a known size, a short piece is the last one.
                if (total < 0 && (done % CHUNK_BYTES) != 0L) total = done
            }
            onProgress(done, done)
            done
        }
    }

    private companion object {
        const val CHUNK_BYTES = 1L shl 20 // 1 MiB
        const val BUFFER_BYTES = 32 * 1024
        const val PROGRESS_EVERY_MS = 400L
    }
}
