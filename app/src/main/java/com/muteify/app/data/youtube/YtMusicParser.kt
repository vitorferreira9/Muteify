package com.muteify.app.data.youtube

import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.deepString
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import kotlinx.serialization.json.JsonElement

/** One song or video as YouTube Music lists it in playlists and search results. */
data class YtMusicItem(
    val videoId: String,
    val title: String,
    val artists: List<String>,
    val album: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
    /** Official audio track ("Art Track"), the cleanest source for a song. */
    val isSong: Boolean,
) {
    /** "Artist A, Artist B". */
    val artistLine: String get() = artists.joinToString(", ")
}

/** Header of a playlist or album page. */
data class YtMusicPlaylistHeader(val title: String, val owner: String?, val thumbnailUrl: String?)

/**
 * Reads `musicResponsiveListItemRenderer` rows. Columns are positional text runs; links
 * carry a page type (artist, album), which says what each run is.
 */
object YtMusicParser {

    private val durationText = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private val separators = setOf("•", "&", ",", "e", "and", "y", "x")

    fun items(response: JsonElement): List<YtMusicItem> =
        response.deepFindAll("musicResponsiveListItemRenderer").mapNotNull(::item)

    fun item(row: JsonElement): YtMusicItem? {
        val columns = row.array("flexColumns").map { it.array("musicResponsiveListItemFlexColumnRenderer", "text", "runs") }
        val title = columns.firstOrNull()?.joinToString("") { it.string("text").orEmpty() }?.trim()
        if (title.isNullOrEmpty()) return null
        val videoId = row.string("playlistItemData", "videoId")
            ?: columns.first().firstNotNullOfOrNull { it.string("navigationEndpoint", "watchEndpoint", "videoId") }
            ?: row.path("overlay")?.deepString("videoId")
            ?: return null

        val runs = columns.drop(1).flatten()
        val artists = runs.filter { pageType(it) in ARTIST_PAGES }.mapNotNull { it.string("text") }
        val album = runs.firstOrNull { pageType(it) == "MUSIC_PAGE_TYPE_ALBUM" }?.string("text")
        val fixed = row.array("fixedColumns")
            .flatMap { it.array("musicResponsiveListItemFixedColumnRenderer", "text", "runs") }
        val duration = (fixed + runs).mapNotNull { it.string("text")?.trim() }.firstOrNull { durationText.matches(it) }

        return YtMusicItem(
            videoId = videoId,
            title = title,
            artists = artists.ifEmpty { unlinkedArtists(columns.getOrNull(1).orEmpty()) },
            album = album,
            durationMs = duration?.let(::parseClock),
            thumbnailUrl = bestThumbnail(row.path("thumbnail")),
            isSong = row.deepString("musicVideoType") == "MUSIC_VIDEO_TYPE_ATV",
        )
    }

    /** Songs of a watch queue (`next`): the radio after a song, or the one song of a video link. */
    fun panelItems(response: JsonElement): List<YtMusicItem> =
        response.deepFindAll("playlistPanelVideoRenderer").mapNotNull(::panelItem).distinctBy { it.videoId }

    /** One `playlistPanelVideoRenderer`; the byline reads "Artist • Album • Year". */
    fun panelItem(node: JsonElement): YtMusicItem? {
        val videoId = node.string("videoId") ?: return null
        val title = node.array("title", "runs").joinToString("") { it.string("text").orEmpty() }.trim()
        if (title.isEmpty()) return null
        val byline = node.array("longBylineText", "runs")
        val artists = byline.filter { pageType(it) in ARTIST_PAGES }.mapNotNull { it.string("text") }
            .ifEmpty { unlinkedArtists(byline) }
        return YtMusicItem(
            videoId = videoId,
            title = title,
            artists = artists,
            album = byline.firstOrNull { pageType(it) == "MUSIC_PAGE_TYPE_ALBUM" }?.string("text"),
            durationMs = node.array("lengthText", "runs").firstOrNull()?.string("text")?.trim()
                ?.takeIf { durationText.matches(it) }?.let(::parseClock),
            thumbnailUrl = bestThumbnail(node.path("thumbnail")),
            isSong = node.path("navigationEndpoint")?.deepString("musicVideoType") == "MUSIC_VIDEO_TYPE_ATV",
        )
    }

    fun header(response: JsonElement): YtMusicPlaylistHeader? {
        val h = response.deepFindAll("musicResponsiveHeaderRenderer").firstOrNull()
            ?: response.deepFindAll("musicDetailHeaderRenderer").firstOrNull()
            ?: return null
        val title = h.array("title", "runs").joinToString("") { it.string("text").orEmpty() }.trim()
        val owner = h.array("straplineTextOne", "runs").joinToString("") { it.string("text").orEmpty() }.trim()
        return YtMusicPlaylistHeader(
            title = title.ifEmpty { return null },
            owner = owner.ifEmpty { null },
            thumbnailUrl = bestThumbnail(h.path("thumbnail")),
        )
    }

    /** Token for the next page of a playlist, if there is one. */
    fun continuation(response: JsonElement): String? =
        response.deepFindAll("continuationCommand").firstNotNullOfOrNull { it.string("token") }
            ?: response.deepFindAll("nextContinuationData").firstNotNullOfOrNull { it.string("continuation") }

    /** Largest thumbnail, asking Google's image server for a 544 px square when it can resize. */
    fun bestThumbnail(node: JsonElement?): String? {
        val url = node?.deepFindAll("thumbnails")?.lastOrNull()
            ?.let { (it as? kotlinx.serialization.json.JsonArray)?.lastOrNull() }
            ?.string("url") ?: return null
        return url.replace(Regex("""=w\d+-h\d+"""), "=w544-h544").replace(Regex("""=s\d+$"""), "=s544")
    }

    internal fun parseClock(text: String): Long =
        text.split(':').fold(0L) { acc, part -> acc * 60 + part.toLong() } * 1000

    private fun pageType(run: JsonElement): String? =
        run.string("navigationEndpoint", "browseEndpoint", "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType")

    /** Artist text without links, e.g. "Vários artistas • 2024": the part before the first bullet. */
    private fun unlinkedArtists(runs: List<JsonElement>): List<String> =
        runs.mapNotNull { it.string("text")?.trim() }
            .takeWhile { it != "•" }
            .filter { it.isNotEmpty() && it.lowercase() !in separators && !durationText.matches(it) }

    private val ARTIST_PAGES = setOf("MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL")
}
