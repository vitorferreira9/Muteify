package com.muteify.app.data.lyrics

import com.muteify.app.core.common.textKey

/** Where a lyric snippet was found: the line(s) to show and how much of the snippet they hold. */
data class LyricHit(val line: String, val coverage: Float)

/** Words people put before a half-remembered line: "aquela que fala", "música que diz"... */
private val LeadIn = Regex(
    // "que" is required, so a line that starts with "tem" or "diz" is left alone.
    """^(?:(?:aquela|aquela musica|a musica|musica|uma|essa|esse)\s+)?que\s+(?:fala|diz|canta)\s+(?:assim\s+|que\s+)?""",
)

/** The snippet itself, without a lead-in such as "aquela que fala". Normalized ([textKey]). */
fun lyricSnippet(query: String): String {
    val key = textKey(query)
    return key.replaceFirst(LeadIn, "").trim().ifEmpty { key }
}

private fun snippetWords(query: String): List<String> = lyricSnippet(query).split(' ').filter { it.isNotEmpty() }

/** Four words or more read as a line of a song rather than a title or a name. */
fun looksLikeLyrics(query: String): Boolean = snippetWords(query).size >= MIN_WORDS

/**
 * Finds [snippet] in [lines]: the window of one or two consecutive lines that holds most of
 * its words, in any order (people misremember a word or two). Null under [MIN_COVERAGE].
 */
fun findLyric(lines: List<String>, snippet: String): LyricHit? {
    val words = snippetWords(snippet)
    if (words.isEmpty()) return null
    val keyed = lines.filter { it.isNotBlank() }.map { it to textKey(it).split(' ').toSet() }
    var best: LyricHit? = null
    for (i in keyed.indices) {
        for (span in 1..2) {
            if (i + span > keyed.size) break
            val window = keyed.subList(i, i + span)
            val vocabulary = window.flatMapTo(HashSet()) { it.second }
            val coverage = words.count { it in vocabulary }.toFloat() / words.size
            // A shorter window wins a tie: it points at the line itself.
            if (best == null || coverage > best.coverage) {
                best = LyricHit(window.joinToString(" / ") { it.first.trim() }, coverage)
            }
        }
    }
    return best?.takeIf { it.coverage >= MIN_COVERAGE }
}

private const val MIN_WORDS = 4
private const val MIN_COVERAGE = 0.75f
