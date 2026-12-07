package com.muteify.app.data.youtube

import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/** An artist as search and "fans also like" list it; [browseId] opens their page. */
data class YtArtistRef(val browseId: String, val name: String, val thumbnailUrl: String?, val subtitle: String?)

/** An album, single or EP card of an artist page; [browseId] (MPREb_…) opens it. */
data class YtAlbumRef(val browseId: String, val title: String, val subtitle: String, val thumbnailUrl: String?)

/** A titled row of releases: "Álbuns", "Singles e EPs". */
data class YtAlbumShelf(val title: String, val albums: List<YtAlbumRef>)

data class YtArtistPage(
    val name: String,
    /** Wide banner photo, about 2.4 : 1. */
    val bannerUrl: String?,
    /** "3,88 mi ouvintes mensais". */
    val listeners: String?,
    val topSongs: List<YtMusicItem>,
    /** Playlist (VL…) with the full list of top songs, when YouTube Music offers one. */
    val topSongsBrowseId: String?,
    val shelves: List<YtAlbumShelf>,
    val related: List<YtArtistRef>,
)

data class YtAlbumPage(
    val title: String,
    val artist: String?,
    val artistBrowseId: String?,
    /** "Álbum • 2025". */
    val kind: String?,
    /** "14 músicas • 58 minutos". */
    val meta: String?,
    val thumbnailUrl: String?,
    val tracks: List<YtMusicItem>,
)

/**
 * Reads artist and album pages (`browse` of UC… and MPREb_… ids) and artist search rows.
 * Same caveat as [YtMusicParser]: undocumented, so only the fields shown are read.
 */
object YtArtistParser {

    private const val ARTIST = "MUSIC_PAGE_TYPE_ARTIST"
    private const val ALBUM = "MUSIC_PAGE_TYPE_ALBUM"

    /** Rows of a search filtered to artists. */
    fun searchArtists(response: JsonElement): List<YtArtistRef> =
        response.deepFindAll("musicResponsiveListItemRenderer").mapNotNull { row ->
            val browse = row.path("navigationEndpoint", "browseEndpoint") ?: return@mapNotNull null
            if (pageType(browse) != ARTIST) return@mapNotNull null
            val columns = row.array("flexColumns").map { it.array("musicResponsiveListItemFlexColumnRenderer", "text", "runs") }
            val name = text(columns.firstOrNull().orEmpty()).ifEmpty { return@mapNotNull null }
            // "Artista • 3,88 mi ouvintes mensais": keep what follows the kind.
            val detail = columns.getOrNull(1).orEmpty().mapNotNull { it.string("text")?.trim() }
                .filter { it.isNotEmpty() && it != "•" }.drop(1).joinToString(" • ")
            YtArtistRef(
                browseId = browse.string("browseId") ?: return@mapNotNull null,
                name = name,
                thumbnailUrl = YtMusicParser.bestThumbnail(row.path("thumbnail")),
                subtitle = detail.ifEmpty { null },
            )
        }

    fun artistPage(response: JsonElement): YtArtistPage? {
        val header = response.path("header")?.let { h ->
            h.path("musicImmersiveHeaderRenderer") ?: h.path("musicVisualHeaderRenderer")
        } ?: return null
        val name = text(header.array("title", "runs")).ifEmpty { return null }
        val sections = response.deepFindAll("sectionListRenderer").firstOrNull()?.array("contents").orEmpty()

        val songShelf = sections.firstNotNullOfOrNull { it.path("musicShelfRenderer") }
        val shelves = mutableListOf<YtAlbumShelf>()
        val related = mutableListOf<YtArtistRef>()
        sections.mapNotNull { it.path("musicCarouselShelfRenderer") }.forEach { shelf ->
            val title = text(shelf.array("header", "musicCarouselShelfBasicHeaderRenderer", "title", "runs"))
            val cards = shelf.array("contents").mapNotNull { it.path("musicTwoRowItemRenderer") }
            val albums = cards.mapNotNull(::albumCard)
            val artists = cards.mapNotNull(::artistCard)
            when {
                albums.isNotEmpty() && albums.size == cards.size -> shelves += YtAlbumShelf(title, albums)
                artists.isNotEmpty() && artists.size == cards.size && related.isEmpty() -> related += artists
            }
        }
        return YtArtistPage(
            name = name,
            bannerUrl = banner(header.path("thumbnail")),
            listeners = text(header.array("monthlyListenerCount", "runs")).ifEmpty { null },
            topSongs = songShelf?.let(YtMusicParser::items).orEmpty(),
            topSongsBrowseId = songShelf?.array("title", "runs")?.firstNotNullOfOrNull {
                it.string("navigationEndpoint", "browseEndpoint", "browseId")
            },
            shelves = shelves,
            related = related,
        )
    }

    fun albumPage(response: JsonElement): YtAlbumPage? {
        val h = response.deepFindAll("musicResponsiveHeaderRenderer").firstOrNull() ?: return null
        val title = text(h.array("title", "runs")).ifEmpty { return null }
        val strapline = h.array("straplineTextOne", "runs")
        val artist = text(strapline).ifEmpty { null }
        val thumbnail = YtMusicParser.bestThumbnail(h.path("thumbnail"))
        val tracks = YtMusicParser.items(response).map { track ->
            // Album rows leave out the cover, and the artist when it is the album's.
            track.copy(
                artists = track.artists.ifEmpty { listOfNotNull(artist) },
                album = track.album ?: title,
                thumbnailUrl = track.thumbnailUrl ?: thumbnail,
            )
        }
        return YtAlbumPage(
            title = title,
            artist = artist,
            artistBrowseId = strapline.firstNotNullOfOrNull { run ->
                run.path("navigationEndpoint", "browseEndpoint")?.takeIf { pageType(it) == ARTIST }?.string("browseId")
            },
            kind = text(h.array("subtitle", "runs")).ifEmpty { null },
            meta = text(h.array("secondSubtitle", "runs")).ifEmpty { null },
            thumbnailUrl = thumbnail,
            tracks = tracks,
        )
    }

    private fun albumCard(card: JsonElement): YtAlbumRef? {
        val browse = card.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != ALBUM) return null
        return YtAlbumRef(
            browseId = browse.string("browseId") ?: return null,
            title = text(card.array("title", "runs")).ifEmpty { return null },
            subtitle = text(card.array("subtitle", "runs")),
            thumbnailUrl = YtMusicParser.bestThumbnail(card.path("thumbnailRenderer")),
        )
    }

    private fun artistCard(card: JsonElement): YtArtistRef? {
        val browse = card.path("navigationEndpoint", "browseEndpoint") ?: return null
        if (pageType(browse) != ARTIST) return null
        return YtArtistRef(
            browseId = browse.string("browseId") ?: return null,
            name = text(card.array("title", "runs")).ifEmpty { return null },
            thumbnailUrl = YtMusicParser.bestThumbnail(card.path("thumbnailRenderer")),
            subtitle = text(card.array("subtitle", "runs")).ifEmpty { null },
        )
    }

    /** The header photo at a size fit for a full-width banner. */
    private fun banner(node: JsonElement?): String? {
        val url = node?.deepFindAll("thumbnails")?.lastOrNull()
            ?.let { (it as? JsonArray)?.lastOrNull() }
            ?.string("url") ?: return null
        return url.replace(Regex("""=w\d+-h\d+"""), "=w1200-h500")
    }

    private fun pageType(browse: JsonElement): String? =
        browse.string("browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType")

    /** Runs joined, with YouTube's non-breaking spaces made plain. */
    private fun text(runs: List<JsonElement>): String =
        runs.joinToString("") { it.string("text").orEmpty() }.replace(' ', ' ').trim()
}
