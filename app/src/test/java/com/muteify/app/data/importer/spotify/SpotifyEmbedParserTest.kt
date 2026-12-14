package com.muteify.app.data.importer.spotify

import com.muteify.app.core.common.UserFacingException
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Fixtures follow the structure observed on open.spotify.com/embed pages. */
class SpotifyEmbedParserTest {

    private val playlistEntity = """
        {"type":"playlist","name":"Today's Top Hits","subtitle":"Spotify",
         "coverArt":{"sources":[{"url":"https://img/small","maxHeight":60},{"url":"https://img/large","maxHeight":640}]},
         "trackList":[
           {"uri":"spotify:track:111","title":"Song A","subtitle":"Artist A, Artist B","duration":201000,"isPlayable":true},
           {"uri":"spotify:track:222","title":"Song B","subtitle":"Artist C","duration":0,"isPlayable":false},
           {"uri":"spotify:track:333","subtitle":"No title"}
         ]}
    """.trimIndent()

    private fun nextData(entity: String) =
        """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":$entity}}}}}</script></html>"""

    @Test
    fun readsPlaylistFromNextData() {
        val result = SpotifyEmbedParser.parse(nextData(playlistEntity))
        assertEquals("Today's Top Hits", result.name)
        assertEquals("https://img/large", result.imageUrl)
        assertEquals(listOf("Song A", "Song B"), result.tracks.map { it.title })
        assertEquals("Artist A, Artist B", result.tracks[0].artist)
        assertEquals(201_000L, result.tracks[0].durationMs)
        assertNull(result.tracks[1].durationMs)
        assertEquals("111", result.tracks[0].externalId)
        assertNull(result.tracks[0].album)
        assertNull(result.tracks[0].artworkUrl)
        assertEquals(1, result.skipped)
    }

    @Test
    fun albumSetsAlbumOnTracksAndUsesVisualIdentity() {
        val album = """
            {"type":"album","name":"Discovery","subtitle":"Daft Punk",
             "visualIdentity":{"image":[{"url":"https://img/a300","maxHeight":300},{"url":"https://img/a640","maxHeight":640}]},
             "trackList":[{"uri":"spotify:track:9","title":"One More Time","subtitle":"Daft Punk","duration":320000}]}
        """.trimIndent()
        val result = SpotifyEmbedParser.parse(nextData(album))
        assertEquals("Discovery", result.tracks.single().album)
        assertEquals("https://img/a640", result.imageUrl)
        assertEquals("https://img/a640", result.tracks.single().artworkUrl)
    }

    @Test
    fun singleTrackUsesArtistsArray() {
        val track = """{"type":"track","name":"Hello","uri":"spotify:track:7","duration":295000,"artists":[{"name":"Adele"}]}"""
        val result = SpotifyEmbedParser.parse(nextData(track))
        assertEquals("Adele", result.tracks.single().artist)
        assertEquals("Hello", result.tracks.single().title)
    }

    @Test
    fun readsLegacyBase64Resource() {
        val encoded = Base64.getEncoder().encodeToString(playlistEntity.toByteArray())
        val result = SpotifyEmbedParser.parse("""<script id="resource" type="application/json">$encoded</script>""")
        assertEquals(2, result.tracks.size)
    }

    @Test
    fun unknownPageFailsWithMessage() {
        assertThrows(UserFacingException::class.java) { SpotifyEmbedParser.parse("<html>nothing</html>") }
    }
}
