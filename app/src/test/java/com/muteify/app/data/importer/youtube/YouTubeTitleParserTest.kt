package com.muteify.app.data.importer.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeTitleParserTest {

    private fun parse(title: String, channel: String?) = YouTubeTitleParser.parse(title, channel)

    @Test
    fun topicChannelGivesArtist() {
        assertEquals(YouTubeTitleParser.Result("Daft Punk", "One More Time"), parse("One More Time", "Daft Punk - Topic"))
    }

    @Test
    fun splitsArtistDashTitleAndDropsNoise() {
        assertEquals(
            YouTubeTitleParser.Result("Adele", "Hello"),
            parse("Adele - Hello (Official Music Video)", "AdeleVEVO"),
        )
        assertEquals(
            YouTubeTitleParser.Result("Anitta", "Envolver"),
            parse("Anitta – Envolver [Clipe Oficial] | Ao Vivo", "Anitta"),
        )
    }

    @Test
    fun keepsFeaturingAndRemix() {
        assertEquals("Song (feat. B) (Remix)", parse("A - Song (feat. B) (Remix) [Lyrics]", "x").title)
    }

    @Test
    fun withoutSeparatorUsesChannelWithoutVevo() {
        assertEquals(YouTubeTitleParser.Result("Adele", "Hello"), parse("Hello (Official Video)", "AdeleVEVO"))
        assertEquals("Artista desconhecido", parse("Hello", null).artist)
    }
}
