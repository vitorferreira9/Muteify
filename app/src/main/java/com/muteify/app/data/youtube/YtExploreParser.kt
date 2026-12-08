package com.muteify.app.data.youtube

import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import com.muteify.app.domain.catalog.RemoteArtist
import com.muteify.app.domain.catalog.RemoteChartPlaylist
import com.muteify.app.domain.catalog.RemoteCharts
import com.muteify.app.domain.catalog.RemoteGenre
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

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
    fun genres(response: JsonElement): List<RemoteGenre> {
        val grids = response.deepFindAll("gridRenderer").map { grid ->
            grid.array("items").mapNotNull { it.path("musicNavigationButtonRenderer")?.let(::genre) }
        }.filter { it.isNotEmpty() }
        return grids.getOrNull(1) ?: grids.firstOrNull().orEmpty()
    }

    fun charts(response: JsonElement): RemoteCharts {
        val shelves = response.deepFindAll("musicCarouselShelfRenderer")
        val playlists = shelves.flatMap { shelf ->
            shelf.array("contents").mapNotNull { it.path("musicTwoRowItemRenderer")?.let(::chartPlaylist) }
        }.distinctBy { it.browseId }
        val artists = shelves.flatMap { shelf ->
            shelf.array("contents").mapNotNull { it.path("musicResponsiveListItemRenderer")?.let(::chartArtist) }
        }.distinctBy { it.browseId }
        return RemoteCharts(playlists, artists)
    }

    private fun genre(button: JsonElement): RemoteGenre? {
        val title = button.array("buttonText", "runs").firstOrNull()?.string("text")?.trim().orEmpty()
        val params = button.string("clickCommand", "browseEndpoint", "params") ?: return null
        if (title.isEmpty()) return null
        val color = (button.path("solid", "leftStripeColor") as? JsonPrimitive)?.longOrNull
        return RemoteGenre(title, params, color)
    }

    private fun chartPlaylist(card: JsonElement): RemoteChartPlaylist? {
        val browse = card.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != PLAYLIST) return null
        val browseId = browse.string("browseId")?.takeIf { it.startsWith("VL") } ?: return null
        val title = card.array("title", "runs").joinToString("") { it.string("text").orEmpty() }.trim()
        if (title.isEmpty()) return null
        return RemoteChartPlaylist(browseId, title, YtMusicParser.bestThumbnail(card.path("thumbnailRenderer")))
    }

    private fun chartArtist(row: JsonElement): RemoteArtist? {
        val browse = row.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != ARTIST) return null
        val columns = row.array("flexColumns").map { it.array("musicResponsiveListItemFlexColumnRenderer", "text", "runs") }
        val name = columns.firstOrNull().orEmpty().joinToString("") { it.string("text").orEmpty() }.trim()
        if (name.isEmpty()) return null
        // "7,34 mi de inscritos".
        val detail = columns.getOrNull(1).orEmpty().joinToString("") { it.string("text").orEmpty() }.trim()
        return RemoteArtist(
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
