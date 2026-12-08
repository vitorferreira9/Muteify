package com.muteify.app.data.youtube

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fixtures trimmed from real music.youtube.com responses (moods & genres and charts, 2026-12). */
class YtExploreParserTest {

    private fun browse(id: String, pageType: String) =
        """{"browseEndpoint":{"browseId":"$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}"""

    private fun button(title: String, params: String, color: Long? = null) =
        """{"musicNavigationButtonRenderer":{"buttonText":{"runs":[{"text":"$title"}]},
           ${color?.let { """"solid":{"leftStripeColor":$it},""" } ?: ""}
           "clickCommand":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category","params":"$params"}}}}"""

    private fun grid(title: String, vararg buttons: String) =
        """{"gridRenderer":{"header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"$title"}]}}},"items":[${buttons.joinToString(",")}]}}"""

    @Test
    fun `genres skip the moods grid and keep color and params`() {
        val response = Json.parseToJsonElement(
            """{"contents":{"sectionListRenderer":{"contents":[
                 ${grid("Climas e momentos", button("Festa", "m1"), button("Foco", "m2"))},
                 ${grid("Gêneros", button("Forró", "g1", 4278232339), button("Sertanejo", "g2"))}]}}}""",
        )
        val genres = YtExploreParser.genres(response)
        assertEquals(listOf("Forró", "Sertanejo"), genres.map { it.title })
        assertEquals("g1", genres[0].params)
        assertEquals(4278232339L, genres[0].color)
        assertNull(genres[1].color)
    }

    @Test
    fun `a page with a single grid gives that grid`() {
        val response = Json.parseToJsonElement("""{"contents":[${grid("Genres", button("Pop", "p"))}]}""")
        assertEquals(listOf("Pop"), YtExploreParser.genres(response).map { it.title })
    }

    @Test
    fun `charts give the chart playlists and the top artists`() {
        val playlist = """{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Top 100 vídeos de música — México"}]},
            "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://yt3.googleusercontent.com/a=w226-h226"}]}}},
            "navigationEndpoint":${browse("VLPL4fGSI1pDJn5cDciLg1q9tabl7gzBZWOp", "MUSIC_PAGE_TYPE_PLAYLIST")}}}"""
        val artist = """{"musicResponsiveListItemRenderer":{
            "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://yt3.googleusercontent.com/b=w120-h120-p-l90-rj"}]}}},
            "flexColumns":[
              {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Fuerza Regida"}]}}},
              {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"7,34 mi de inscritos"}]}}}],
            "navigationEndpoint":${browse("UC0kxNxFQCK6d2spPz5Sme7Q", "MUSIC_PAGE_TYPE_ARTIST")}}}"""
        val response = Json.parseToJsonElement(
            """{"contents":[
                 {"musicCarouselShelfRenderer":{"contents":[$playlist]}},
                 {"musicCarouselShelfRenderer":{"contents":[$artist]}}]}""",
        )
        val charts = YtExploreParser.charts(response)
        val chart = charts.playlists.single()
        assertEquals("Top 100 vídeos de música — México", chart.title)
        assertEquals("PL4fGSI1pDJn5cDciLg1q9tabl7gzBZWOp", chart.playlistId)
        assertEquals("https://yt3.googleusercontent.com/a=w544-h544", chart.thumbnailUrl)
        val top = charts.artists.single()
        assertEquals("Fuerza Regida", top.name)
        assertEquals("7,34 mi de inscritos", top.subtitle)
        assertEquals("UC0kxNxFQCK6d2spPz5Sme7Q", top.browseId)
    }
}
