package com.muteify.app.data.youtube

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YtPodcastParserTest {

    private fun browse(id: String, pageType: String) =
        """{"browseEndpoint":{"browseId":"$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}"""

    private val show = "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"

    private fun thumb(url: String) = """{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"$url","width":120,"height":120}]}}}"""

    private fun episode(videoId: String, title: String, duration: String) = """
        {"musicMultiRowListItemRenderer":{
          "onTap":{"watchEndpoint":{"videoId":"$videoId"}},
          "title":{"runs":[{"text":"$title"}]},
          "subtitle":{"runs":[{"text":"95 mil visualizações"},{"text":" • "},{"text":"há 1 h"}]},
          "description":{"runs":[{"text":"Episódio com convidado."}]},
          "playbackProgress":{"musicPlaybackProgressRenderer":{"durationText":{"runs":[{"text":"$duration"}]}}},
          "thumbnail":${thumb("https://i.ytimg.com/$videoId.jpg")}
        }}
    """

    @Test
    fun `search keeps only show rows, with their author`() {
        val response = Json.parseToJsonElement(
            """{"contents":[
              {"musicResponsiveListItemRenderer":{
                "navigationEndpoint":${browse("MPSPPLaE", show)},
                "thumbnail":${thumb("https://i.ytimg.com/podpah.jpg")},
                "flexColumns":[
                  {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"PODPAH PODCAST"}]}}},
                  {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Podcast"},{"text":" • "},{"text":"Podpah"}]}}}
                ]}},
              {"musicResponsiveListItemRenderer":{
                "navigationEndpoint":${browse("UCchannel", "MUSIC_PAGE_TYPE_USER_CHANNEL")},
                "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Podpah"}]}}}]}}
            ]}""",
        )
        val shows = YtPodcastParser.searchShows(response)
        assertEquals(1, shows.size)
        assertEquals("MPSPPLaE", shows[0].browseId)
        assertEquals("PODPAH PODCAST", shows[0].title)
        assertEquals("Podpah", shows[0].author)
        assertEquals("https://i.ytimg.com/podpah.jpg", shows[0].thumbnailUrl)
    }

    @Test
    fun `top shows page gives show cards`() {
        val response = Json.parseToJsonElement(
            """{"items":[
              {"musicTwoRowItemRenderer":{"navigationEndpoint":${browse("MPSPPLWie", show)},
                "title":{"runs":[{"text":"FLOW PODCAST"}]},"subtitle":{"runs":[{"text":"Flow Podcast"}]},
                "thumbnailRenderer":${thumb("https://i.ytimg.com/flow.jpg")}}},
              {"musicTwoRowItemRenderer":{"navigationEndpoint":${browse("VLPLx", "MUSIC_PAGE_TYPE_PLAYLIST")},
                "title":{"runs":[{"text":"Uma playlist"}]}}}
            ]}""",
        )
        val shows = YtPodcastParser.showCards(response)
        assertEquals(listOf("FLOW PODCAST"), shows.map { it.title })
        assertEquals("Flow Podcast", shows[0].author)
    }

    @Test
    fun `show page reads header, description, episodes and continuation`() {
        val response = Json.parseToJsonElement(
            """{"contents":{"header":{"musicResponsiveHeaderRenderer":{
                "title":{"runs":[{"text":"PODPAH PODCAST"}]},
                "straplineTextOne":{"runs":[{"text":"Podpah"}]},
                "thumbnail":${thumb("https://i.ytimg.com/podpah.jpg")},
                "description":{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Igão e Mítico conversam."}]}}}
              }},
              "list":{"contents":[
                ${episode("abc", "JEAN LORD SILVA - Podpah #1117", "2 h 43 min")},
                ${episode("def", "PAULO VIEIRA - Podpah #1116", "58 min")}
              ],"continuations":[{"nextContinuationData":{"continuation":"TOKEN"}}]}
            }}""",
        )
        val page = YtPodcastParser.showPage("MPSPPLaE", response)!!
        assertEquals("PODPAH PODCAST", page.podcast.title)
        assertEquals("Podpah", page.podcast.author)
        assertEquals("Igão e Mítico conversam.", page.description)
        assertEquals(listOf("abc", "def"), page.episodes.map { it.videoId })
        val first = page.episodes[0]
        assertEquals((2 * 3600 + 43 * 60) * 1000L, first.durationMs)
        assertEquals("95 mil visualizações • há 1 h", first.published)
        assertEquals("Episódio com convidado.", first.description)
        assertEquals("TOKEN", page.more)
    }

    @Test
    fun `durations in Portuguese and English`() {
        assertEquals(9_780_000L, YtPodcastParser.parseSpokenDuration("2 h 43 min"))
        assertEquals(9_780_000L, YtPodcastParser.parseSpokenDuration("2 hr 43 min"))
        assertEquals(3_480_000L, YtPodcastParser.parseSpokenDuration("58 min"))
        assertEquals(45_000L, YtPodcastParser.parseSpokenDuration("45 s"))
        assertNull(YtPodcastParser.parseSpokenDuration("ao vivo"))
    }

    @Test
    fun `page without a header is not a show`() {
        assertNull(YtPodcastParser.showPage("MPSPx", Json.parseToJsonElement("""{"contents":{}}""")))
    }
}
