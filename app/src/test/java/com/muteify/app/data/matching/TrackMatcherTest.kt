package com.muteify.app.data.matching

import com.muteify.app.domain.catalog.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatcherTest {

    private fun item(
        id: String,
        title: String,
        artists: List<String>,
        durationSec: Long?,
        song: Boolean = true,
        album: String? = null,
    ) = RemoteSong(id, title, artists, album, durationSec?.times(1000), null, song)

    private val melhorLugar = MatchQuery("Melhor Lugar", "Jorge Vercillo", null, 242_000)

    @Test
    fun studioVersionBeatsLive() {
        val candidates = listOf(
            item("live", "Melhor Lugar (Ao Vivo No Rio De Janeiro / 2006)", listOf("Jorge Vercillo"), 263),
            item("studio", "Melhor Lugar", listOf("Jorge Vercillo"), 243),
        )
        val best = TrackMatcher.best(melhorLugar, candidates)!!
        assertEquals("studio", best.item.videoId)
        assertTrue(best.score > 0.95f)
    }

    @Test
    fun liveSourceKeepsLiveVersion() {
        val query = MatchQuery("Melhor Lugar - Ao Vivo", "Jorge Vercillo", null, 263_000)
        val candidates = listOf(
            item("studio", "Melhor Lugar", listOf("Jorge Vercillo"), 243),
            item("live", "Melhor Lugar (Ao Vivo)", listOf("Jorge Vercillo"), 263),
        )
        assertEquals("live", TrackMatcher.best(query, candidates)!!.item.videoId)
    }

    @Test
    fun wrongArtistIsRejected() {
        val candidates = listOf(item("other", "Melhor Lugar", listOf("Outro Artista"), 242))
        assertNull(TrackMatcher.best(melhorLugar, candidates))
    }

    @Test
    fun farDurationIsRejectedForSameNameDifferentSong() {
        val candidates = listOf(item("long", "Monalisa", listOf("Jorge Vercillo"), 600, song = false))
        assertNull(TrackMatcher.best(MatchQuery("Monalisa", "Jorge Vercillo", null, 224_000), candidates))
    }

    @Test
    fun featuringAndRemasterAreIgnoredInTitle() {
        val query = MatchQuery("Instant Crush (feat. Julian Casablancas)", "Daft Punk, Julian Casablancas", "Random Access Memories", 337_000)
        val candidates = listOf(item("ok", "Instant Crush", listOf("Daft Punk", "Julian Casablancas"), 338))
        assertEquals("ok", TrackMatcher.best(query, candidates)!!.item.videoId)
    }

    @Test
    fun accentsAndCaseDoNotMatter() {
        val query = MatchQuery("Sinais de fogo", "Preta Gil", null, 216_000)
        val candidates = listOf(item("ok", "Sinais De Fogo", listOf("Preta Gil"), 216))
        assertEquals("ok", TrackMatcher.best(query, candidates)!!.item.videoId)
    }

    @Test
    fun searchQueryUsesPrimaryArtistAndCoreTitle() {
        val query = MatchQuery("Lose Yourself to Dance (feat. Pharrell Williams)", "Daft Punk, Pharrell Williams", null, null)
        assertEquals("daft punk lose yourself to dance", TrackMatcher.searchQuery(query))
    }
}
