package com.muteify.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverTest {

    @Test
    fun fourDistinctCoversMakeAMosaicInOrder() {
        val cover = playlistCoverFrom(listOf("a", "b", "a", "c", "d", "e"))
        assertEquals(listOf("a", "b", "c", "d"), mosaicUrls(cover))
    }

    @Test
    fun fewerThanFourUseTheFirstCover() {
        assertEquals("a", playlistCoverFrom(listOf("a", "b", "a")))
        assertNull(mosaicUrls("a"))
    }

    @Test
    fun noCoversGiveNone() {
        assertNull(playlistCoverFrom(emptyList()))
        assertNull(mosaicUrls(null))
    }
}
