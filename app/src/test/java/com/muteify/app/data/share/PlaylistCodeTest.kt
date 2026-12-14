package com.muteify.app.data.share

import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCodeTest {
    private val ids = listOf("dQw4w9WgXcQ", "kJQP7kiw5Fk", "9bZkp7q19f0")

    @Test
    fun songsRoundTrip() {
        val code = PlaylistCode.songs("Músicas do João", ids)
        assertTrue(code.startsWith("MTF1"))
        assertEquals(PlaylistCode.Content.Songs("Músicas do João", ids), PlaylistCode.parse(code))
    }

    @Test
    fun aboutElevenCharactersASong() {
        val many = List(100) { ids[it % ids.size] }
        val code = PlaylistCode.songs("Mix", many)
        assertTrue("code was ${code.length} characters", code.length < 100 * 11 + 20)
    }

    @Test
    fun foundInsideMessagesAndTheQrLink() {
        val code = PlaylistCode.songs("Mix", ids)
        assertEquals(code, PlaylistCode.find("Ouça Mix no Muteify: $code !"))
        assertEquals(code, PlaylistCode.find(PlaylistCode.appLink(code)))
    }

    @Test
    fun importedPlaylistsAreShort() {
        val code = PlaylistCode.imported(PlaylistCode.Source.SPOTIFY_PLAYLIST, "37i9dQZF1DXcBWIGoYBM5M")
        assertEquals("MTFSP37i9dQZF1DXcBWIGoYBM5M", code)
        val link = ImportLinkParser.parse(code)
        assertTrue(link is ImportLink.Spotify && link.id == "37i9dQZF1DXcBWIGoYBM5M")
    }

    @Test
    fun youTubeMusicSourceKeepsItsSite() {
        val code = PlaylistCode.imported(PlaylistCode.Source.YOUTUBE_MUSIC_PLAYLIST, "PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG")
        val link = ImportLinkParser.parse(code)
        assertTrue(link is ImportLink.YouTube.Playlist && link.music)
    }

    @Test
    fun sharedCodeBecomesASharedLink() {
        val link = ImportLinkParser.parse(PlaylistCode.songs("Mix", ids))
        assertEquals(ids, (link as ImportLink.Shared).videoIds)
    }

    @Test
    fun invalidIdsAreLeftOutAndDamagedCodesRefused() {
        val code = PlaylistCode.songs("Mix", listOf("dQw4w9WgXcQ", "not an id", "dQw4w9WgXcR"))
        assertEquals(listOf("dQw4w9WgXcQ"), (PlaylistCode.parse(code) as PlaylistCode.Content.Songs).videoIds)
        assertNull(PlaylistCode.parse("MTF1AAAAAAAAAAAAAAAAAAAAA"))
        assertNull(PlaylistCode.parse("hello"))
        assertNull(PlaylistCode.parse("MTFSZabcdefghij"))
    }
}
