package com.muteify.app.data.lyrics

/** One timed line of synced lyrics. */
data class LyricLine(val timeMs: Long, val text: String)

/** Lyrics for a song: timed lines when available, otherwise plain text. */
sealed interface Lyrics {
    data class Synced(val lines: List<LyricLine>) : Lyrics {
        /** Index of the line being sung at [positionMs], or -1 before the first one. */
        fun lineAt(positionMs: Long): Int {
            var low = 0
            var high = lines.lastIndex
            var found = -1
            while (low <= high) {
                val mid = (low + high) / 2
                if (lines[mid].timeMs <= positionMs) {
                    found = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return found
        }
    }

    data class Plain(val text: String) : Lyrics

    data object Instrumental : Lyrics
}

private val Timestamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

/**
 * Parses LRC text. A line may carry several timestamps (a repeated chorus); metadata tags
 * such as `[ar:...]` are skipped. Lines come back sorted by time.
 */
fun parseLrc(lrc: String): List<LyricLine> =
    lrc.lineSequence()
        .flatMap { raw ->
            val stamps = Timestamp.findAll(raw).toList()
            if (stamps.isEmpty() || stamps.first().range.first != 0) return@flatMap emptySequence()
            val text = raw.substring(stamps.last().range.last + 1).trim()
            stamps.asSequence().map { match ->
                val (min, sec, frac) = match.destructured
                val fracMs = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                LyricLine(min.toLong() * 60_000 + sec.toLong() * 1000 + fracMs, text)
            }
        }
        .sortedBy { it.timeMs }
        .toList()
