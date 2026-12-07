package com.muteify.app.data.matching

import com.muteify.app.core.common.textKey
import com.muteify.app.data.youtube.YtMusicItem
import kotlin.math.abs

/** What is known about the track to find: usually Spotify metadata. */
data class MatchQuery(val title: String, val artist: String, val album: String?, val durationMs: Long?)

data class MatchResult(val item: YtMusicItem, val score: Float)

/**
 * Scores YouTube Music candidates against a track. Title and artist must agree, the
 * duration must be close when both are known, and versions the source does not mention
 * (live, remix, cover, sped up…) are pushed down so the studio recording wins.
 */
object TrackMatcher {

    const val ACCEPT = 0.72f

    private val bracketed = Regex("""\s*[(\[][^)\]]*[)\]]""")
    private val featTail = Regex("""\s+(feat\.?|ft\.?|featuring|part\.?|com)\s+.*$""", RegexOption.IGNORE_CASE)
    private val dashTail = Regex("""\s+-\s+.*$""")
    private val artistSplit = Regex("""\s*(,|&|\be\b|\band\b|\bx\b|\bfeat\.?|\bft\.?|\bcom\b)\s*""", RegexOption.IGNORE_CASE)
    private val versionWords = listOf(
        "live", "ao vivo", "en vivo", "acoustic", "acustico", "remix", "cover", "karaoke", "instrumental",
        "sped up", "slowed", "nightcore", "8d", "reverb", "lyric", "letra", "edit", "mashup", "medley",
    )

    fun best(query: MatchQuery, candidates: List<YtMusicItem>): MatchResult? =
        candidates.map { MatchResult(it, score(query, it)) }
            .maxByOrNull { it.score }
            ?.takeIf { it.score >= ACCEPT }

    fun score(query: MatchQuery, c: YtMusicItem): Float {
        val title = similarity(coreTitle(query.title), coreTitle(c.title))
        val artist = artistScore(query.artist, c)
        val duration = durationScore(query.durationMs, c.durationMs)
        val sourceText = textKey("${query.title} ${query.album.orEmpty()}")
        val candidateText = textKey(c.title + " " + c.album.orEmpty())
        val unwanted = versionWords.count { w -> containsWord(candidateText, w) && !containsWord(sourceText, w) }
        // Each signal can veto: a perfect title by the wrong artist is a different song.
        if (title < 0.5f || artist < 0.5f || duration == 0f) return 0f
        val score = 0.45f * title + 0.30f * artist + 0.25f * duration -
            0.30f * unwanted + if (c.isSong) 0.05f else 0f
        return score.coerceIn(0f, 1f)
    }

    /** "Song (feat. X) - Remastered 2011" and "Song" share the core "song". */
    internal fun coreTitle(title: String): String =
        textKey(title.replace(bracketed, "").replace(featTail, "").replace(dashTail, "")).ifEmpty { textKey(title) }

    internal fun artistNames(text: String): List<String> =
        text.split(artistSplit).map(::textKey).filter { it.isNotEmpty() }

    private fun artistScore(artist: String, c: YtMusicItem): Float {
        val wanted = artistNames(artist)
        if (wanted.isEmpty()) return 0.5f
        val found = c.artists.flatMap(::artistNames)
        if (found.isEmpty()) {
            // Uploads by fan channels: the artist may only appear in the video title.
            val title = textKey(c.title)
            return if (wanted.any { containsWord(title, it) }) 0.8f else 0f
        }
        val primary = wanted.first()
        val primaryMatch = found.maxOf { similarity(primary, it) }
        val anyMatch = wanted.maxOf { w -> found.maxOf { similarity(w, it) } }
        return maxOf(primaryMatch, anyMatch * 0.85f)
    }

    private fun durationScore(wanted: Long?, found: Long?): Float {
        if (wanted == null || found == null) return 0.6f
        val delta = abs(wanted - found) / 1000
        return when {
            delta <= 3 -> 1f
            delta <= 8 -> 0.8f
            delta <= 20 -> 0.4f
            else -> 0f
        }
    }

    /** Dice coefficient over words; equal strings score 1. */
    internal fun similarity(a: String, b: String): Float {
        if (a == b) return 1f
        val x = a.split(' ').filter { it.isNotEmpty() }.toSet()
        val y = b.split(' ').filter { it.isNotEmpty() }.toSet()
        if (x.isEmpty() || y.isEmpty()) return 0f
        return 2f * x.intersect(y).size / (x.size + y.size)
    }

    private fun containsWord(text: String, word: String) = " $text ".contains(" $word ")

    /** Search text: primary artist plus core title, which finds the studio version first. */
    fun searchQuery(query: MatchQuery): String =
        "${artistNames(query.artist).firstOrNull() ?: query.artist} ${coreTitle(query.title)}".trim()
}
