package com.muteify.app.data.lyrics

import android.util.Log
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.textKey
import com.muteify.app.core.network.getText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.File
import kotlin.math.abs

/**
 * Lyrics from LRCLIB (lrclib.net): free, open and keyless, with synced (LRC) lyrics for most
 * popular songs. The chosen result is cached per track on disk, misses for a day, so a
 * song's lyrics are fetched once.
 */
class LyricsRepository(
    private val http: OkHttpClient,
    private val cacheDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = object : LinkedHashMap<Long, Lyrics?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Lyrics?>?) = size > MEMORY_ENTRIES
    }

    /** Lyrics for a track, or null when LRCLIB has none (or cannot be reached). */
    suspend fun lyricsFor(trackId: Long, title: String, artist: String, durationMs: Long?): Lyrics? {
        synchronized(memory) { if (memory.containsKey(trackId)) return memory[trackId] }
        val record = readCache(trackId) ?: fetch(title, artist, durationMs)?.also { writeCache(trackId, it) }
        val lyrics = record?.toLyrics()
        synchronized(memory) { memory[trackId] = lyrics }
        return lyrics
    }

    private val linesMemory = object : LinkedHashMap<String, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > LINES_ENTRIES
    }

    /**
     * Text lines of a song's lyrics, for matching a snippet the user typed; empty when there
     * are none. Kept in memory per title and artist, so a refined search asks LRCLIB once.
     */
    suspend fun linesFor(title: String, artist: String, durationMs: Long?): List<String> {
        val key = textKey("$artist|$title")
        synchronized(linesMemory) { linesMemory[key]?.let { return it } }
        val lines = when (val lyrics = fetch(title, artist, durationMs)?.toLyrics()) {
            is Lyrics.Synced -> lyrics.lines.map { it.text }
            is Lyrics.Plain -> lyrics.text.lines()
            else -> emptyList()
        }.filter { it.isNotBlank() }
        synchronized(linesMemory) { linesMemory[key] = lines }
        return lines
    }

    private suspend fun fetch(title: String, artist: String, durationMs: Long?): LrcRecord? {
        val name = cleanTitle(title)
        val mainArtist = firstArtist(artist)
        return try {
            search(track = name, artist = mainArtist).bestFor(durationMs)
                ?: search(query = "$mainArtist $name").bestFor(durationMs)
                ?: LrcRecord.MISS
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline or LRCLIB down: try again next time, nothing cached.
            Log.w(TAG, "lyrics lookup failed for '$artist - $title'", e)
            null
        }
    }

    private suspend fun search(track: String? = null, artist: String? = null, query: String? = null): List<LrcRecord> {
        val url = BASE_URL.toHttpUrl().newBuilder().addPathSegments("api/search").apply {
            track?.let { addQueryParameter("track_name", it) }
            artist?.let { addQueryParameter("artist_name", it) }
            query?.let { addQueryParameter("q", it) }
        }.build()
        val result = http.getText(url.toString(), mapOf("User-Agent" to AppInfo.USER_AGENT))
        if (result.code != 200) return emptyList()
        return json.decodeFromString<List<LrcRecord>>(result.body)
    }

    private fun readCache(trackId: Long): LrcRecord? {
        val file = cacheFile(trackId)
        if (!file.isFile) return null
        val record = runCatching { json.decodeFromString<LrcRecord>(file.readText()) }.getOrNull() ?: return null
        val expired = record == LrcRecord.MISS && clock() - file.lastModified() > MISS_TTL_MS
        return record.takeUnless { expired }
    }

    private suspend fun writeCache(trackId: Long, record: LrcRecord) = withContext(Dispatchers.IO) {
        runCatching {
            cacheFile(trackId).apply { parentFile?.mkdirs() }.writeText(json.encodeToString(LrcRecord.serializer(), record))
        }
    }

    private fun cacheFile(trackId: Long) = File(cacheDir, "lyrics/$trackId.json")

    companion object {
        private const val TAG = "MuteifyLyrics"
        private const val BASE_URL = "https://lrclib.net/"
        private const val MEMORY_ENTRIES = 32
        private const val LINES_ENTRIES = 64
        private const val MISS_TTL_MS = 24 * 60 * 60 * 1000L
    }
}

/** One LRCLIB result, also the cached form; [MISS] marks a song without lyrics. */
@Serializable
internal data class LrcRecord(
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
) {
    fun toLyrics(): Lyrics? = when {
        this == MISS -> null
        instrumental -> Lyrics.Instrumental
        !syncedLyrics.isNullOrBlank() -> parseLrc(syncedLyrics).takeIf { it.isNotEmpty() }?.let { Lyrics.Synced(it) }
            ?: plainLyrics?.let { Lyrics.Plain(it) }
        !plainLyrics.isNullOrBlank() -> Lyrics.Plain(plainLyrics.trim())
        else -> null
    }

    companion object {
        val MISS = LrcRecord(duration = -1.0)
    }
}

/** Versions further apart than this are probably another recording. */
private const val MAX_DURATION_GAP_S = 8.0

/**
 * Picks the result closest in length to the song, preferring synced lyrics; without a
 * known length, the first result with lyrics.
 */
internal fun List<LrcRecord>.bestFor(durationMs: Long?): LrcRecord? {
    val usable = filter { it.instrumental || !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
    val seconds = durationMs?.takeIf { it > 0 }?.div(1000.0)
    val near = if (seconds == null) usable else usable.filter { r -> r.duration?.let { abs(it - seconds) <= MAX_DURATION_GAP_S } ?: false }
    return near.minWithOrNull(
        compareBy<LrcRecord> { it.syncedLyrics.isNullOrBlank() }
            .thenBy { r -> if (seconds == null) 0.0 else abs((r.duration ?: 0.0) - seconds) },
    )
}

/** "Samurai (part. Stevie Wonder)" and "Um Amor Puro - Ao Vivo" become the plain song name. */
internal fun cleanTitle(title: String): String =
    title
        .replace(Regex("""\s*[(\[](?:part\.|feat\.?|ft\.?|with|com|ao vivo|live|remaster)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+-\s+(?:ao vivo|live|remaster).*$""", RegexOption.IGNORE_CASE), "")
        .trim()
        .ifEmpty { title }

/** First name of "A, B & C" or "A feat. B"; duos such as "Jorge e Mateus" stay whole. */
internal fun firstArtist(artist: String): String =
    artist.split(Regex(""",|&| feat\.? | ft\.? """, RegexOption.IGNORE_CASE)).first().trim().ifEmpty { artist }
