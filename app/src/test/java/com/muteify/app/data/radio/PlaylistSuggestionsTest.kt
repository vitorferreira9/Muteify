package com.muteify.app.data.radio

import com.muteify.app.core.common.songKey
import com.muteify.app.domain.catalog.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSuggestionsTest {
    private fun song(id: String, title: String, artist: String) =
        RemoteSong(id, title, listOf(artist), album = null, durationMs = null, thumbnailUrl = null, isSong = true)

    @Test
    fun takesFromEachRadioInTurn() {
        val a = listOf(song("a1", "A1", "X"), song("a2", "A2", "X"))
        val b = listOf(song("b1", "B1", "Y"), song("b2", "B2", "Y"), song("b3", "B3", "Y"))
        val mixed = PlaylistSuggestions.interleave(listOf(a, b), emptySet())
        assertEquals(listOf("a1", "b1", "a2", "b2", "b3"), mixed.map { it.videoId })
    }

    @Test
    fun leavesOutSongsOfThePlaylistAndRepeats() {
        val inPlaylist = songKey("Halo", "Beyoncé")
        val a = listOf(song("v1", "Halo (Ao Vivo)", "Beyonce"), song("v2", "Single Ladies", "Beyoncé"))
        val b = listOf(song("v3", "Single Ladies", "Beyoncé, Someone"), song("v4", "Irreplaceable", "Beyoncé"))
        val mixed = PlaylistSuggestions.interleave(listOf(a, b), setOf(inPlaylist))
        // The live "Halo" is the playlist's song; the second "Single Ladies" is a repeat.
        assertEquals(listOf("v3", "v4"), mixed.map { it.videoId })
    }
}
