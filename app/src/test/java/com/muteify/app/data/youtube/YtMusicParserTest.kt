package com.muteify.app.data.youtube

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures trimmed from real music.youtube.com responses (browse and search, 2026-12). */
class YtMusicParserTest {

    private fun run(text: String, pageType: String? = null, browseId: String = "X") =
        if (pageType == null) {
            """{"text":"$text"}"""
        } else {
            """{"text":"$text","navigationEndpoint":{"browseEndpoint":{"browseId":"$browseId",
               "browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}}"""
        }

    private fun column(vararg runs: String) =
        """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${runs.joinToString(",")}]}}}"""

    private val playlistRow = """
        {"musicResponsiveListItemRenderer":{
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://i.ytimg.com/vi/fOT0BUpITw8/hqdefault.jpg?a","width":60},
            {"url":"https://i.ytimg.com/vi/fOT0BUpITw8/hqdefault.jpg?b","width":400}]}}},
          "flexColumns":[
            ${column(run("BELLAKEO"))},
            ${column(run("Peso Pluma", "MUSIC_PAGE_TYPE_ARTIST"), run(" e "), run("Anitta", "MUSIC_PAGE_TYPE_ARTIST"))},
            ${column()}],
          "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:55"}]}}}],
          "playlistItemData":{"videoId":"fOT0BUpITw8"},
          "overlay":{"x":{"watchEndpoint":{"videoId":"fOT0BUpITw8","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_OMV"}}}}}
        }}
    """

    private val searchRow = """
        {"musicResponsiveListItemRenderer":{
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://yt3.googleusercontent.com/abc=w60-h60-l90-rj","width":60},
            {"url":"https://yt3.googleusercontent.com/abc=w120-h120-l90-rj","width":120}]}}},
          "flexColumns":[
            ${column("""{"text":"Melhor Lugar","navigationEndpoint":{"watchEndpoint":{"videoId":"uG6Bk1akViM","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}""")},
            ${column(run("Jorge Vercillo", "MUSIC_PAGE_TYPE_ARTIST", "UC1"), run(" • "), run("Signo De Ar", "MUSIC_PAGE_TYPE_ALBUM", "MPREb_1"), run(" • "), run("4:03"))},
            ${column(run("Tocou 5,1 mi vezes"))}]
        }}
    """

    private fun parse(raw: String) = YtMusicParser.items(Json.parseToJsonElement("""{"contents":[$raw]}"""))

    @Test
    fun playlistRow() {
        val item = parse(playlistRow).single()
        assertEquals("fOT0BUpITw8", item.videoId)
        assertEquals("BELLAKEO", item.title)
        assertEquals(listOf("Peso Pluma", "Anitta"), item.artists)
        assertNull(item.album)
        assertEquals(235_000L, item.durationMs)
        assertEquals("https://i.ytimg.com/vi/fOT0BUpITw8/hqdefault.jpg?b", item.thumbnailUrl)
        assertFalse(item.isSong)
    }

    @Test
    fun searchSongRow() {
        val item = parse(searchRow).single()
        assertEquals("uG6Bk1akViM", item.videoId)
        assertEquals(listOf("Jorge Vercillo"), item.artists)
        assertEquals("Signo De Ar", item.album)
        assertEquals("MPREb_1", item.albumId)
        assertEquals(mapOf("Jorge Vercillo" to "UC1"), item.artistIds)
        assertEquals(243_000L, item.durationMs)
        assertEquals("https://yt3.googleusercontent.com/abc=w544-h544-l90-rj", item.thumbnailUrl)
        assertTrue(item.isSong)
    }

    @Test
    fun uploadsAreToldFromOfficialVideos() {
        assertFalse(parse(playlistRow).single().isUpload)
        assertTrue(parse(playlistRow.replace("TYPE_OMV", "TYPE_UGC")).single().isUpload)
    }

    @Test
    fun unlinkedArtistTextIsUsed() {
        val row = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"abcdefghijk"},
            "flexColumns":[${column(run("Song"))},${column(run("Some Channel"), run(" • "), run("1 mi de visualizações"))}]}}"""
        assertEquals(listOf("Some Channel"), parse(row).single().artists)
    }

    @Test
    fun rowsWithoutVideoAreSkipped() {
        val row = """{"musicResponsiveListItemRenderer":{"flexColumns":[${column(run("Vídeo indisponível"))}]}}"""
        assertTrue(parse(row).isEmpty())
    }

    @Test
    fun headerAndContinuation() {
        val page = Json.parseToJsonElement(
            """{"header":{"musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"MPB"}]},
                 "straplineTextOne":{"runs":[{"text":"Vitor"}]},
                 "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://yt3.googleusercontent.com/p=s192"}]}}}}},
               "x":{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"TOKEN"}}}}}""",
        )
        val header = YtMusicParser.header(page)!!
        assertEquals("MPB", header.title)
        assertEquals("Vitor", header.owner)
        assertEquals("https://yt3.googleusercontent.com/p=s544", header.thumbnailUrl)
        assertEquals("TOKEN", YtMusicParser.continuation(page))
    }

    @Test
    fun radioQueue() {
        fun panel(id: String, title: String, byline: String, type: String) = """
            {"playlistPanelVideoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$title"}]},
              "longBylineText":{"runs":[$byline]},"lengthText":{"runs":[{"text":"4:57"}]},
              "thumbnail":{"thumbnails":[{"url":"https://lh3.googleusercontent.com/a=w60-h60"},{"url":"https://lh3.googleusercontent.com/a=w120-h120"}]},
              "navigationEndpoint":{"watchEndpoint":{"videoId":"$id","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$type"}}}}}}
        """
        val linked = listOf(
            run("Djavan", "MUSIC_PAGE_TYPE_ARTIST"), run(" • "), run("Djavan", "MUSIC_PAGE_TYPE_ALBUM"), run(" • "), run("1989"),
        ).joinToString(",")
        val response = Json.parseToJsonElement(
            """{"tabs":[{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{"contents":[
                ${panel("UpvruBhcH38", "Oceano", linked, "MUSIC_VIDEO_TYPE_ATV")},
                ${panel("UpvruBhcH38", "Oceano", linked, "MUSIC_VIDEO_TYPE_ATV")},
                ${panel("abc", "Clipe", run("Canal") + "," + run(" • ") + "," + run("2M visualizações"), "MUSIC_VIDEO_TYPE_OMV")}
            ]}}}}]}""",
        )
        val items = YtMusicParser.panelItems(response)
        assertEquals(2, items.size)
        val song = items.first()
        assertEquals("Oceano", song.title)
        assertEquals(listOf("Djavan"), song.artists)
        assertEquals("Djavan", song.album)
        assertEquals(297_000L, song.durationMs)
        assertEquals("https://lh3.googleusercontent.com/a=w544-h544", song.thumbnailUrl)
        assertTrue(song.isSong)
        val video = items[1]
        assertEquals(listOf("Canal"), video.artists)
        assertNull(video.album)
        assertFalse(video.isSong)
    }

    @Test
    fun clockDurations() {
        assertEquals(213_000L, YtMusicParser.parseClock("3:33"))
        assertEquals(3_723_000L, YtMusicParser.parseClock("1:02:03"))
    }
}
