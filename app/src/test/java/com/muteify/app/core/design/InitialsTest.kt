package com.muteify.app.core.design

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun `takes the first letter of the first two words`() {
        assertEquals("TT", initialsOf("Today's Top Hits"))
    }

    @Test
    fun `skips emoji instead of splitting it`() {
        assertEquals("M", initialsOf("MPB 🇧🇷"))
    }

    @Test
    fun `falls back to a note when nothing is a letter`() {
        assertEquals("♪", initialsOf("🔥 🎧"))
    }
}
