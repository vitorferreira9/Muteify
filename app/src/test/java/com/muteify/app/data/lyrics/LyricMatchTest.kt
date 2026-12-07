package com.muteify.app.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricMatchTest {
    private val lines = listOf(
        "Tudo o que move é sagrado",
        "E remove as montanhas",
        "Com todo o cuidado, meu amor",
    )

    @Test
    fun leadInIsDropped() {
        assertEquals("tudo o que move e sagrado", lyricSnippet("Aquela que fala: tudo o que move é sagrado"))
        assertEquals("tudo o que move e sagrado", lyricSnippet("música que diz tudo o que move é sagrado"))
    }

    @Test
    fun shortQueriesAreNotLyrics() {
        assertFalse(looksLikeLyrics("Djavan"))
        assertFalse(looksLikeLyrics("aquela que fala amor"))
        assertTrue(looksLikeLyrics("remove as montanhas com cuidado"))
    }

    @Test
    fun findsTheLineIgnoringAccentsAndCase() {
        assertEquals("Tudo o que move é sagrado", findLyric(lines, "TUDO O QUE MOVE E SAGRADO")?.line)
    }

    @Test
    fun spansTwoLinesAndToleratesAWrongWord() {
        val hit = findLyric(lines, "que move é sagrado e remove as montanha")
        assertNotNull(hit)
        assertEquals("Tudo o que move é sagrado / E remove as montanhas", hit!!.line)
    }

    @Test
    fun unrelatedLyricsDoNotMatch() {
        assertNull(findLyric(lines, "garota de ipanema passando no mar"))
    }
}
