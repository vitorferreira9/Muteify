package com.muteify.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextTest {

    @Test
    fun `text key removes accents case and punctuation`() {
        assertEquals("beyonce halo", textKey("Beyoncé - Halo!"))
        assertEquals("sao paulo", textKey("  SÃO   Paulo "))
    }

    @Test
    fun `formats durations`() {
        assertEquals("3:05", formatDuration(185_000))
        assertEquals("1:02:09", formatDuration(3_729_000))
    }

    @Test
    fun `parses durations and rejects invalid ones`() {
        assertEquals(225_000L, parseDuration("3:45"))
        assertEquals(3_729_000L, parseDuration("1:02:09"))
        assertNull(parseDuration("3:75"))
        assertNull(parseDuration("abc"))
        assertNull(parseDuration("345"))
    }
}
