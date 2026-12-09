package com.muteify.app.data.youtube

import com.muteify.app.core.AppInfo
import com.muteify.app.data.download.AudioQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

/** A YouTube audio-only stream, ready to be fetched with HTTP range requests. */
data class AudioStreamUrl(
    val url: String,
    /** Container, as the file extension it is saved with: "webm" (Opus) or "m4a" (AAC). */
    val extension: String,
    val bitrateKbps: Int,
    /** Size in bytes when YouTube reports it, else null. */
    val contentLength: Long?,
)

/**
 * Finds the audio stream of a YouTube video for downloading, with NewPipeExtractor, which
 * keeps up with how YouTube signs its stream URLs. Lives here with the rest of the YouTube
 * code: when YouTube changes, this folder (and the library's version) is what gets updated.
 *
 * The URLs expire after some hours, so they are asked for right before a download starts.
 */
class YouTubeAudioStreams(private val http: OkHttpClient) {

    private val initLock = Mutex()
    @Volatile private var initialized = false

    suspend fun find(videoId: String, quality: AudioQuality): AudioStreamUrl? = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        pick(info.audioStreams, quality)
    }

    private suspend fun ensureInitialized() {
        if (initialized) return
        initLock.withLock {
            if (initialized) return
            NewPipe.init(OkHttpDownloader(http), Localization("pt", "BR"), ContentCountry("BR"))
            initialized = true
        }
    }

    companion object {
        /**
         * The stream closest to [quality]'s bitrate among the plainly downloadable ones (not
         * DASH or HLS), in the video's original language. Opus is preferred: at the same size
         * it sounds better than AAC, and ExoPlayer plays it on every Android version.
         */
        internal fun pick(streams: List<AudioStream>, quality: AudioQuality): AudioStreamUrl? {
            val usable = streams.filter {
                it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl &&
                    (it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL) &&
                    it.format in SUPPORTED
            }
            val opus = usable.filter { it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.WEBMA }
            val pool = opus.ifEmpty { usable }
            val best = pool.minByOrNull { kotlin.math.abs(it.kbps() - quality.targetKbps) } ?: return null
            return AudioStreamUrl(
                url = best.content,
                extension = best.format?.suffix ?: "webm",
                bitrateKbps = best.kbps(),
                contentLength = best.itagItem?.contentLength?.takeIf { it > 0 },
            )
        }

        private val SUPPORTED = setOf(MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA, MediaFormat.M4A)

        private fun AudioStream.kbps(): Int =
            (averageBitrate.takeIf { it > 0 } ?: bitrate.takeIf { it > 0 }?.div(1000) ?: 128)
    }
}

/** NewPipeExtractor's HTTP calls, on the app's shared OkHttp client. */
private class OkHttpDownloader(private val http: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", AppInfo.DESKTOP_BROWSER_USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        http.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("rate limited", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString(),
            )
        }
    }
}
