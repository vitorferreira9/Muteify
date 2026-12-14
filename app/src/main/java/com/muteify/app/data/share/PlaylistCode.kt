package com.muteify.app.data.share

import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * A playlist written as a code another Muteify reads, with no server: everything it needs is
 * in the code. It is shown as a QR code (`muteify://p/<code>`, which opens the app) and as
 * text to copy and paste in Import.
 *
 * ```
 * MTFSP37i9dQZF1DXcBWIGoYBM5M      an imported playlist: its source (about 27 characters)
 * MTF1TWluaGEgbGlzdGEAdQ8…         the songs themselves (about 11 characters a song)
 * ```
 *
 * `MTF1` holds the name and, for each song, its YouTube video id packed in 8 bytes, in
 * base64url. `MTFS` holds the source of an imported playlist the user did not change; the
 * other phone imports from it, so the playlist keeps syncing there too.
 */
object PlaylistCode {
    /** Most songs a code carries; a longer playlist shares its first ones. */
    const val MAX_SONGS = 500

    /** Longest code a QR code holds and can still be read off a phone screen (~135 songs). */
    const val MAX_QR_LENGTH = 1_500

    private const val PREFIX = "MTF"
    private const val SONGS = '1'
    private const val SOURCE = 'S'
    private const val APP_LINK = "muteify://p/"
    private const val ID_BYTES = 8
    private const val NAME_END = 0.toByte()
    private const val MAX_NAME_BYTES = 120

    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val videoId = Regex("^[A-Za-z0-9_-]{11}$")

    /** A code inside any text: pasted alone, inside a message, or as the QR code's app link. */
    private val code = Regex("""(?<![A-Za-z0-9_-])MTF(1[A-Za-z0-9_-]{12,}|S[A-Z][A-Za-z0-9_-]{8,64})(?![A-Za-z0-9_-])""")

    /** Where a [Content.Source] came from; the letter is written in the code. */
    enum class Source(val letter: Char) {
        SPOTIFY_PLAYLIST('P'), SPOTIFY_ALBUM('A'), SPOTIFY_TRACK('T'), YOUTUBE_PLAYLIST('Y'), YOUTUBE_MUSIC_PLAYLIST('M');

        /** The link the importer reads. */
        fun url(id: String): String = when (this) {
            SPOTIFY_PLAYLIST -> "https://open.spotify.com/playlist/$id"
            SPOTIFY_ALBUM -> "https://open.spotify.com/album/$id"
            SPOTIFY_TRACK -> "https://open.spotify.com/track/$id"
            YOUTUBE_PLAYLIST -> "https://www.youtube.com/playlist?list=$id"
            YOUTUBE_MUSIC_PLAYLIST -> "https://music.youtube.com/playlist?list=$id"
        }
    }

    /** What a code holds. */
    sealed interface Content {
        data class Songs(val name: String, val videoIds: List<String>) : Content

        data class Imported(val source: Source, val id: String) : Content {
            val url: String get() = source.url(id)
        }
    }

    /** A code with [name] and [videoIds] (the first [MAX_SONGS]; ids that are not YouTube's are left out). */
    fun songs(name: String, videoIds: List<String>): String {
        val out = ByteArrayOutputStream()
        out.write(name.replace("\u0000", "").trim().toByteArray(Charsets.UTF_8).take(MAX_NAME_BYTES).toByteArray().validUtf8())
        out.write(NAME_END.toInt())
        videoIds.asSequence().mapNotNull(::pack).take(MAX_SONGS).forEach(out::write)
        return "$PREFIX$SONGS${encoder.encodeToString(out.toByteArray())}"
    }

    /** A code that imports [id] from [source]. */
    fun imported(source: Source, id: String): String = "$PREFIX$SOURCE${source.letter}$id"

    /** The QR code's content: opens Muteify on the playlist when the camera app follows links. */
    fun appLink(code: String): String = APP_LINK + code

    /** The code inside [text], or null. */
    fun find(text: String): String? = code.find(text)?.value

    /** Reads the code inside [text]; null when there is none or it is damaged. */
    fun parse(text: String): Content? {
        val found = find(text) ?: return null
        return runCatching {
            when (found[PREFIX.length]) {
                SONGS -> songsOf(decoder.decode(found.substring(PREFIX.length + 1)))
                SOURCE -> {
                    val source = Source.entries.first { it.letter == found[PREFIX.length + 1] }
                    Content.Imported(source, found.substring(PREFIX.length + 2))
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun songsOf(bytes: ByteArray): Content.Songs? {
        val end = bytes.indexOf(NAME_END).takeIf { it >= 0 } ?: return null
        val ids = bytes.copyOfRange(end + 1, bytes.size)
        if (ids.isEmpty() || ids.size % ID_BYTES != 0) return null
        val name = String(bytes, 0, end, Charsets.UTF_8)
        val videoIds = ids.toList().chunked(ID_BYTES) { encoder.encodeToString(it.toByteArray()) }
        return Content.Songs(name, videoIds)
    }

    /**
     * A video id is 11 base64url characters: 64 bits and two spare ones, always zero. It packs
     * into 8 bytes, and back. An id that does not survive the trip is not YouTube's.
     */
    private fun pack(id: String): ByteArray? {
        if (!videoId.matches(id)) return null
        val bytes = runCatching { decoder.decode(id) }.getOrNull()?.takeIf { it.size == ID_BYTES } ?: return null
        return bytes.takeIf { encoder.encodeToString(it) == id }
    }

    /** Cuts a name shortened mid-character back to whole characters. */
    private fun ByteArray.validUtf8(): ByteArray {
        var end = size
        while (end > 0 && (this[end - 1].toInt() and 0xC0) == 0x80) end--
        if (end > 0 && (this[end - 1].toInt() and 0x80) != 0) {
            val lead = this[end - 1].toInt() and 0xFF
            val length = when {
                lead >= 0xF0 -> 4
                lead >= 0xE0 -> 3
                else -> 2
            }
            if (size - (end - 1) < length) return copyOf(end - 1)
        }
        return this
    }
}
