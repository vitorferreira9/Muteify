package com.muteify.app.data.lyrics

import com.muteify.app.core.common.cleanTitle
import com.muteify.app.core.common.firstArtist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {

    @Test
    fun parsesTimestampsSortsAndSkipsTags() {
        val lines = parseLrc(
            """
            [ar:Djavan]
            [00:20.28] Lá no mar alto da paixão
            [00:16.12]Assim que o dia amanheceu
            [01:02.5][02:10.123] Refrão
            sem tempo
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                LyricLine(16_120, "Assim que o dia amanheceu"),
                LyricLine(20_280, "Lá no mar alto da paixão"),
                LyricLine(62_500, "Refrão"),
                LyricLine(130_123, "Refrão"),
            ),
            lines,
        )
    }

    @Test
    fun findsTheLineBeingSung() {
        val lyrics = Lyrics.Synced(listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c")))
        assertEquals(-1, lyrics.lineAt(500))
        assertEquals(0, lyrics.lineAt(1_000))
        assertEquals(1, lyrics.lineAt(8_999))
        assertEquals(2, lyrics.lineAt(60_000))
    }

    @Test
    fun picksSyncedLyricsClosestInLength() {
        val far = LrcRecord(duration = 200.0, syncedLyrics = "[00:01.00]x")
        val plain = LrcRecord(duration = 296.0, plainLyrics = "x")
        val close = LrcRecord(duration = 294.0, syncedLyrics = "[00:01.00]x")
        val closer = LrcRecord(duration = 296.0, syncedLyrics = "[00:01.00]y")
        assertEquals(closer, listOf(far, plain, close, closer).bestFor(296_000))
        assertEquals(plain, listOf(far, plain).bestFor(296_000))
        assertNull(listOf(far).bestFor(296_000))
    }

    @Test
    fun cleansTitlesAndArtists() {
        assertEquals("Samurai", cleanTitle("Samurai (part. Stevie Wonder)"))
        assertEquals("Um Amor Puro", cleanTitle("Um Amor Puro - Ao Vivo"))
        assertEquals("Oceano", cleanTitle("Oceano"))
        assertEquals("DG e Batidão Stronda", firstArtist("DG e Batidão Stronda, Mc Livinho, MC Jvila"))
        assertEquals("Djavan", firstArtist("Djavan feat. Stevie Wonder"))
    }
}
