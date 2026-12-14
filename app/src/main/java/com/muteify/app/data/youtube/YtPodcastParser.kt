package com.muteify.app.data.youtube

import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import com.muteify.app.domain.catalog.RemoteEpisode
import com.muteify.app.domain.catalog.RemoteEpisodes
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.domain.catalog.RemotePodcastPage
import kotlinx.serialization.json.JsonElement

/**
 * Reads YouTube Music's podcasts: show rows of a podcast search, show cards of the "top
 * shows" page (`FEmusic_top_non_music_audio_shows`) and a show's page (`MPSP…`) with its
 * episodes (`musicMultiRowListItemRenderer`). Same caveat as [YtMusicParser]: undocumented,
 * so only the fields shown are read and anything unexpected is skipped.
 */
object YtPodcastParser {

    private const val SHOW = "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
    private val hours = Regex("""(\d+)\s*h(?:rs?|ours?|oras?)?\b""")
    private val minutes = Regex("""(\d+)\s*min""")
    private val seconds = Regex("""(\d+)\s*s\b""")

    /** Shows of a search limited to podcasts; episodes and channels are left out. */
    fun searchShows(response: JsonElement): List<RemotePodcast> =
        response.deepFindAll("musicResponsiveListItemRenderer").mapNotNull { row ->
            val browseId = showId(row.path("navigationEndpoint")) ?: return@mapNotNull null
            val columns = row.array("flexColumns").map { it.array("musicResponsiveListItemFlexColumnRenderer", "text", "runs") }
            val title = text(columns.firstOrNull().orEmpty()).ifEmpty { return@mapNotNull null }
            val author = columns.getOrNull(1).orEmpty()
                .mapNotNull { it.string("text")?.trim() }
                .filter { it.isNotEmpty() && it != "•" && !it.equals("Podcast", ignoreCase = true) }
                .lastOrNull()
            RemotePodcast(browseId, title, author, YtMusicParser.bestThumbnail(row.path("thumbnail")))
        }.distinctBy { it.browseId }

    /** Show cards of a page such as the top shows; anything that is not a show is skipped. */
    fun showCards(response: JsonElement): List<RemotePodcast> =
        response.deepFindAll("musicTwoRowItemRenderer").mapNotNull { card ->
            val browseId = showId(card.path("navigationEndpoint")) ?: return@mapNotNull null
            val title = text(card.array("title", "runs")).ifEmpty { return@mapNotNull null }
            val author = text(card.array("subtitle", "runs")).ifEmpty { null }
            RemotePodcast(browseId, title, author, YtMusicParser.bestThumbnail(card.path("thumbnailRenderer")))
        }.distinctBy { it.browseId }

    /** A show's page: header, description and its first episodes. */
    fun showPage(browseId: String, response: JsonElement): RemotePodcastPage? {
        val header = response.deepFindAll("musicResponsiveHeaderRenderer").firstOrNull() ?: return null
        val title = text(header.array("title", "runs")).ifEmpty { return null }
        val author = text(header.array("straplineTextOne", "runs")).ifEmpty { null }
        val description = header.path("description")?.deepFindAll("description")
            ?.firstNotNullOfOrNull { node -> text(node.array("runs")).ifEmpty { null } }
        return RemotePodcastPage(
            podcast = RemotePodcast(browseId, title, author, YtMusicParser.bestThumbnail(header.path("thumbnail"))),
            description = description,
            episodes = episodes(response),
            more = YtMusicParser.continuation(response),
        )
    }

    /** The next batch of episodes, from a `browse` continuation. */
    fun moreEpisodes(response: JsonElement): RemoteEpisodes =
        RemoteEpisodes(episodes(response), YtMusicParser.continuation(response))

    fun episodes(response: JsonElement): List<RemoteEpisode> =
        response.deepFindAll("musicMultiRowListItemRenderer").mapNotNull(::episode).distinctBy { it.videoId }

    fun episode(node: JsonElement): RemoteEpisode? {
        val videoId = node.string("onTap", "watchEndpoint", "videoId") ?: return null
        val title = text(node.array("title", "runs")).ifEmpty { return null }
        val duration = node.path("playbackProgress", "musicPlaybackProgressRenderer", "durationText")
            ?.array("runs")?.mapNotNull { it.string("text") }?.joinToString(" ")
        return RemoteEpisode(
            videoId = videoId,
            title = title,
            description = text(node.array("description", "runs")).ifEmpty { null },
            published = text(node.array("subtitle", "runs")).ifEmpty { null },
            durationMs = duration?.let(::parseSpokenDuration),
            thumbnailUrl = YtMusicParser.bestThumbnail(node.path("thumbnail")),
        )
    }

    /** "2 h 43 min", "2 hr 43 min", "58 min", "45 s" (as YouTube Music writes them in Portuguese and English). */
    internal fun parseSpokenDuration(text: String): Long? {
        val h = hours.find(text)?.groupValues?.get(1)?.toLong() ?: 0
        val m = minutes.find(text)?.groupValues?.get(1)?.toLong() ?: 0
        val s = seconds.find(text)?.groupValues?.get(1)?.toLong() ?: 0
        val total = (h * 3600 + m * 60 + s) * 1000
        return total.takeIf { it > 0 }
    }

    private fun showId(endpoint: JsonElement?): String? {
        val browse = endpoint?.path("browseEndpoint") ?: return null
        val type = browse.string("browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType")
        return browse.string("browseId")?.takeIf { type == SHOW }
    }

    private fun text(runs: List<JsonElement>): String = runs.joinToString("") { it.string("text").orEmpty() }.trim()
}
