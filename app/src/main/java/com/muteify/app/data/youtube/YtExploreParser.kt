package com.muteify.app.data.youtube

import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A genre of YouTube Music's "Moods & genres" page; [color] is its ARGB accent. */
data class YtGenre(val title: String, val params: String, val color: Long?)

/** A chart playlist (VL…) such as "Top 100 music videos — Mexico". */
data class YtChartPlaylist(val browseId: String, val title: String, val thumbnailUrl: String?) {
    /** The playlist id without the VL prefix, as share links carry it. */
    val playlistId: String get() = browseId.removePrefix("VL")
}

/** A country's charts: its chart playlists and its most played artists. */
data class YtCharts(val playlists: List<YtChartPlaylist>, val artists: List<YtArtistRef>)

/**
 * Reads the Explore pages of YouTube Music: "Moods & genres" (`FEmusic_moods_and_genres`) and
 * the charts (`FEmusic_charts`). Same caveat as [YtMusicParser]: undocumented, so only the
 * fields shown are read and anything unexpected is skipped.
 */
object YtExploreParser {

    /**
     * The genres, without the moods ("Party", "Focus") that come first. The genres are the
     * grid whose buttons open a category page; when the page has a single grid, it is used.
     */
    fun genres(response: JsonElement): List<YtGenre> {
        val grids = response.deepFindAll("gridRenderer").map { grid ->
            grid.array("items").mapNotNull { it.path("musicNavigationButtonRenderer")?.let(::genre) }
        }.filter { it.isNotEmpty() }
        return grids.getOrNull(1) ?: grids.firstOrNull().orEmpty()
    }

    fun charts(response: JsonElement): YtCharts {
        val shelves = response.deepFindAll("musicCarouselShelfRenderer")
        val playlists = shelves.flatMap { shelf ->
            shelf.array("contents").mapNotNull { it.path("musicTwoRowItemRenderer")?.let(::chartPlaylist) }
        }.distinctBy { it.browseId }
        val artists = shelves.flatMap { shelf ->
            shelf.array("contents").mapNotNull { it.path("musicResponsiveListItemRenderer")?.let(::chartArtist) }
        }.distinctBy { it.browseId }
        return YtCharts(playlists, artists)
    }

    private fun genre(button: JsonElement): YtGenre? {
        val title = button.array("buttonText", "runs").firstOrNull()?.string("text")?.trim().orEmpty()
        val params = button.string("clickCommand", "browseEndpoint", "params") ?: return null
        if (title.isEmpty()) return null
        val color = (button.path("solid", "leftStripeColor") as? JsonPrimitive)?.longOrNull
        return YtGenre(title, params, color)
    }

    private fun chartPlaylist(card: JsonElement): YtChartPlaylist? {
        val browse = card.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != PLAYLIST) return null
        val browseId = browse.string("browseId")?.takeIf { it.startsWith("VL") } ?: return null
        val title = card.array("title", "runs").joinToString("") { it.string("text").orEmpty() }.trim()
        if (title.isEmpty()) return null
        return YtChartPlaylist(browseId, title, YtMusicParser.bestThumbnail(card.path("thumbnailRenderer")))
    }

    private fun chartArtist(row: JsonElement): YtArtistRef? {
        val browse = row.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != ARTIST) return null
        val columns = row.array("flexColumns").map { it.array("musicResponsiveListItemFlexColumnRenderer", "text", "runs") }
        val name = columns.firstOrNull().orEmpty().joinToString("") { it.string("text").orEmpty() }.trim()
        if (name.isEmpty()) return null
        // "7,34 mi de inscritos".
        val detail = columns.getOrNull(1).orEmpty().joinToString("") { it.string("text").orEmpty() }.trim()
        return YtArtistRef(
            browseId = browse.string("browseId") ?: return null,
            name = name,
            thumbnailUrl = YtMusicParser.bestThumbnail(row.path("thumbnail")),
            subtitle = detail.ifEmpty { null },
        )
    }

    private fun pageType(browse: JsonElement): String? =
        browse.string("browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType")

    private const val ARTIST = "MUSIC_PAGE_TYPE_ARTIST"
    private const val PLAYLIST = "MUSIC_PAGE_TYPE_PLAYLIST"
}
