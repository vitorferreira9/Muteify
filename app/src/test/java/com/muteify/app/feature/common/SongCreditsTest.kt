package com.muteify.app.feature.common

import com.muteify.app.domain.catalog.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Test

class SongCreditsTest {

    @Test
    fun artistsAreSplitOneByOne() {
        assertEquals(listOf("Djavan", "Stevie Wonder"), SongCredits("Samurai", "Djavan, Stevie Wonder").artists)
        assertEquals(listOf("Tyler, The Creator", "Kali Uchis"), SongCredits("See You Again", "Tyler, The Creator, Kali Uchis").artists)
        assertEquals(emptyList<String>(), SongCredits("X", "").artists)
    }

    @Test
    fun anUploadIsCreditedToTheArtistInItsTitle() {
        val upload = RemoteSong("v", "Rogério Som - Preciso Desabafar", listOf("Canal"), null, null, null, isSong = false, isUpload = true)
        assertEquals(SongCredits("Preciso Desabafar", "Rogério Som"), upload.credits())
    }
}
