package com.muteify.app.data.youtube

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fixtures trimmed from real music.youtube.com responses (search and browse, 2026-12). */
class YtArtistParserTest {

    private fun browse(id: String, pageType: String) =
        """{"browseEndpoint":{"browseId":"$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}"""

    private fun thumb(url: String) = """{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"$url"}]}}}"""

    private fun twoRow(title: String, subtitle: String, endpoint: String) =
        """{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"$title"}]},"subtitle":{"runs":[{"text":"$subtitle"}]},
           "thumbnailRenderer":${thumb("https://lh3.googleusercontent.com/x=w226-h226")},"navigationEndpoint":$endpoint}}"""

    private fun carousel(title: String, vararg items: String) =
        """{"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"$title"}]}}},
           "contents":[${items.joinToString(",")}]}}"""

    @Test
    fun `search rows give artist, page id and listeners`() {
        val response = Json.parseToJsonElement(
            """{"contents":[{"musicResponsiveListItemRenderer":{
                 "thumbnail":${thumb("https://lh3.googleusercontent.com/a=w120-h120-p-l90-rj")},
                 "flexColumns":[
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Jorge Vercillo"}]}}},
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artista"},{"text":" • "},{"text":"3,88 mi ouvintes mensais"}]}}}],
                 "navigationEndpoint":${browse("UCfNt4pLMJ0yBnl4Q8tbzOTw", "MUSIC_PAGE_TYPE_ARTIST")}}}]}""",
        )
        val artist = YtArtistParser.searchArtists(response).single()
        assertEquals("UCfNt4pLMJ0yBnl4Q8tbzOTw", artist.browseId)
        assertEquals("Jorge Vercillo", artist.name)
        assertEquals("3,88 mi ouvintes mensais", artist.subtitle)
        assertEquals("https://lh3.googleusercontent.com/a=w544-h544-p-l90-rj", artist.thumbnailUrl)
    }

    @Test
    fun `album search rows give the page id and who made it`() {
        val response = Json.parseToJsonElement(
            """{"contents":[{"musicResponsiveListItemRenderer":{
                 "flexColumns":[
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Luz"}]}}},
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Álbum"},{"text":" • "},{"text":"Djavan"}]}}}],
                 "navigationEndpoint":${browse("MPREb_1", "MUSIC_PAGE_TYPE_ALBUM")}}}]}""",
        )
        val album = YtArtistParser.searchAlbums(response).single()
        assertEquals(listOf("MPREb_1", "Luz", "Álbum • Djavan"), listOf(album.browseId, album.title, album.subtitle))
    }

    @Test
    fun `artist page splits songs, release shelves and similar artists`() {
        val songRow = """{"musicResponsiveListItemRenderer":{
            "flexColumns":[
              {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Final Feliz"}]}}},
              {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Jorge Vercillo","navigationEndpoint":${browse("UC1", "MUSIC_PAGE_TYPE_ARTIST")}}]}}}],
            "playlistItemData":{"videoId":"abc123"}}}"""
        val response = Json.parseToJsonElement(
            """{"header":{"musicImmersiveHeaderRenderer":{
                 "title":{"runs":[{"text":"Jorge Vercillo"}]},
                 "thumbnail":${thumb("https://lh3.googleusercontent.com/b=w540-h225-p-l90-rj")},
                 "monthlyListenerCount":{"runs":[{"text":"3,88 mi ouvintes mensais"}]}}},
               "contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
                 {"musicShelfRenderer":{"title":{"runs":[{"text":"Top músicas","navigationEndpoint":${browse("VLOLAK5", "MUSIC_PAGE_TYPE_PLAYLIST")}}]},"contents":[$songRow]}},
                 ${carousel("Álbuns", twoRow("JV pelos DJs", "2025", browse("MPREb_1", "MUSIC_PAGE_TYPE_ALBUM")))},
                 ${carousel("Vídeos", twoRow("Todo Sempre", "2 mi", """{"watchEndpoint":{"videoId":"v1"}}"""))},
                 ${carousel("Os fãs também podem gostar de...", twoRow("Marisa Monte", "10 mi ouvintes mensais", browse("UC2", "MUSIC_PAGE_TYPE_ARTIST")))}
               ]}}}}]}}}""",
        )
        val page = YtArtistParser.artistPage(response)!!
        assertEquals("Jorge Vercillo", page.name)
        assertEquals("https://lh3.googleusercontent.com/b=w1200-h500-p-l90-rj", page.bannerUrl)
        assertEquals("abc123", page.topSongs.single().videoId)
        assertEquals("VLOLAK5", page.topSongsBrowseId)
        assertEquals(listOf("Álbuns"), page.shelves.map { it.title })
        assertEquals("MPREb_1", page.shelves.single().albums.single().browseId)
        assertEquals("Marisa Monte", page.related.single().name)
    }

    @Test
    fun `album tracks take the album's artist and cover`() {
        val response = Json.parseToJsonElement(
            """{"contents":{"x":[{"musicResponsiveHeaderRenderer":{
                 "title":{"runs":[{"text":"JV pelos DJs"}]},
                 "subtitle":{"runs":[{"text":"Álbum"},{"text":" • "},{"text":"2025"}]},
                 "secondSubtitle":{"runs":[{"text":"14 músicas"},{"text":" • "},{"text":"58 minutos"}]},
                 "straplineTextOne":{"runs":[{"text":"Jorge Vercillo","navigationEndpoint":${browse("UC1", "MUSIC_PAGE_TYPE_ARTIST")}}]},
                 "thumbnail":${thumb("https://lh3.googleusercontent.com/c=w60-h60")}}},
               {"musicResponsiveListItemRenderer":{
                 "flexColumns":[
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Arco-Íris (Remix)"}]}}},
                   {"musicResponsiveListItemFlexColumnRenderer":{"text":{}}}],
                 "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"4:44"}]}}}],
                 "playlistItemData":{"videoId":"VJrykrtm_j8"}}}]}}""",
        )
        val album = YtArtistParser.albumPage(response)!!
        assertEquals("Álbum • 2025", album.kind)
        assertEquals("UC1", album.artistBrowseId)
        val track = album.tracks.single()
        assertEquals(listOf("Jorge Vercillo"), track.artists)
        assertEquals("JV pelos DJs", track.album)
        assertEquals("https://lh3.googleusercontent.com/c=w544-h544", track.thumbnailUrl)
        assertEquals(284_000L, track.durationMs)
    }

    @Test
    fun `page without a header is not an artist`() {
        assertNull(YtArtistParser.artistPage(Json.parseToJsonElement("""{"contents":{}}""")))
    }
}
