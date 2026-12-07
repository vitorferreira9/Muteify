package com.muteify.app.data.importer.youtube

/**
 * Turns a YouTube video title and channel into artist and song title. YouTube has no
 * artist field, so this follows the conventions most music uploads use.
 */
object YouTubeTitleParser {

    data class Result(val artist: String, val title: String)

    private const val TOPIC_SUFFIX = " - Topic"
    private val separators = listOf(" - ", " – ", " — ")
    private val bracketed = Regex("""\s*[(\[【]([^)\]】]*)[)\]】]""")
    private val noise = Regex(
        """\b(official|oficial|video|vídeo|audio|áudio|lyrics?|letra|visuali[sz]er|clipe|mv|hd|4k|hq)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val vevo = Regex("""\s*VEVO$""")

    fun parse(videoTitle: String, channelTitle: String?): Result {
        val channel = channelTitle?.trim().orEmpty()
        // Auto-generated "Artist - Topic" channels carry clean song titles.
        if (channel.endsWith(TOPIC_SUFFIX)) {
            return Result(channel.removeSuffix(TOPIC_SUFFIX).trim(), clean(videoTitle))
        }
        val title = videoTitle.substringBefore(" | ").trim()
        for (separator in separators) {
            val i = title.indexOf(separator)
            if (i > 0) {
                val artist = title.substring(0, i).trim()
                val song = clean(title.substring(i + separator.length))
                if (artist.isNotEmpty() && song.isNotEmpty()) return Result(artist, song)
            }
        }
        val artist = channel.replace(vevo, "").ifBlank { "Artista desconhecido" }
        return Result(artist, clean(title).ifBlank { videoTitle.trim() })
    }

    /** Drops "(Official Video)", "[Lyrics]" and similar, keeping "(feat. X)" or "(Remix)". */
    internal fun clean(text: String): String =
        text.replace(bracketed) { if (noise.containsMatchIn(it.groupValues[1])) "" else it.value }
            .replace(Regex("\\s+"), " ")
            .trim()
}
