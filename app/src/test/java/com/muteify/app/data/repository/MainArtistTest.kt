package com.muteify.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class MainArtistTest {
    @Test
    fun firstOfSeveralArtists() {
        assertEquals("BK", mainArtist("BK, FYE, JXNV$, Nansy Silvvz"))
        assertEquals("Ana Carolina", mainArtist("Ana Carolina & Seu Jorge"))
        assertEquals("Djavan", mainArtist("Djavan feat. Stevie Wonder"))
    }

    @Test
    fun singleArtistUnchanged() {
        assertEquals("Djavan", mainArtist("Djavan"))
        assertEquals("Kid Abelha", mainArtist("Kid Abelha"))
    }
}
