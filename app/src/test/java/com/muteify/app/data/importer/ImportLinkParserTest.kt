package com.muteify.app.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportLinkParserTest {

    private fun spotify(input: String) = ImportLinkParser.parse(input) as ImportLink.Spotify
    private fun youtube(input: String) = ImportLinkParser.parse(input) as ImportLink.YouTube

    @Test
    fun spotifyPlaylistWithTrackingQuery() {
        val link = spotify("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        assertEquals(ImportLink.Spotify.Kind.PLAYLIST, link.kind)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", link.id)
    }

    @Test
    fun spotifyLocalizedAndEmbedPaths() {
        assertEquals(ImportLink.Spotify.Kind.ALBUM, spotify("https://open.spotify.com/intl-pt/album/4m2880jivSbbyEGAKfITCa").kind)
        assertEquals(ImportLink.Spotify.Kind.TRACK, spotify("open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC").kind)
    }

    @Test
    fun spotifyUri() {
        val link = spotify("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", link.id)
    }

    @Test
    fun spotifyRejectsArtistsShortLinksAndBadIds() {
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("https://open.spotify.com/artist/0TnOYISbd1XYRBk9myaseg") }
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("https://spotify.link/abc") }
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("https://open.spotify.com/playlist/short") }
    }

    @Test
    fun youtubePlaylist() {
        val link = youtube("https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI")
        assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", link.playlistId)
        assertFalse(link.music)
    }

    @Test
    fun youtubeMusicPlaylistAndBrowse() {
        val link = youtube("https://music.youtube.com/playlist?list=OLAK5uy_kXnSYNYhG3P8fXQZZ3qSRp7aKq6hNFz8U")
        assertTrue(link.music)
        assertEquals("OLAK5uy_kXnSYNYhG3P8fXQZZ3qSRp7aKq6hNFz8U", link.playlistId)
        assertEquals("PLabcdefghij", youtube("https://music.youtube.com/browse/VLPLabcdefghij").playlistId)
    }

    @Test
    fun youtubeVideoForms() {
        assertEquals("dQw4w9WgXcQ", youtube("https://youtu.be/dQw4w9WgXcQ?t=10").videoId)
        assertEquals("dQw4w9WgXcQ", youtube("https://m.youtube.com/watch?v=dQw4w9WgXcQ").videoId)
        assertEquals("dQw4w9WgXcQ", youtube("https://www.youtube.com/shorts/dQw4w9WgXcQ").videoId)
    }

    @Test
    fun youtubeMixFallsBackToVideoOrIsRejected() {
        val link = youtube("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ")
        assertNull(link.playlistId)
        assertEquals("dQw4w9WgXcQ", link.videoId)
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("https://www.youtube.com/playlist?list=LL") }
    }

    @Test
    fun otherHostsAreRejected() {
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("https://www.deezer.com/playlist/123") }
        assertThrows(UnsupportedLinkException::class.java) { ImportLinkParser.parse("not a link") }
    }
}
