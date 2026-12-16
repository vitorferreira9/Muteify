package com.muteify.app.data.youtube

import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.LenientJson
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.network.postJson
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteAlbum
import com.muteify.app.domain.catalog.RemoteAlbumPage
import com.muteify.app.domain.catalog.RemoteArtist
import com.muteify.app.domain.catalog.RemoteArtistPage
import com.muteify.app.domain.catalog.RemoteCharts
import com.muteify.app.domain.catalog.RemoteEpisodes
import com.muteify.app.domain.catalog.RemoteGenre
import com.muteify.app.domain.catalog.RemotePlaylist
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.domain.catalog.RemotePodcastPage
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient

/**
 * The [MusicCatalog] behind the app: reads public YouTube Music data the way
 * music.youtube.com does in a browser, without an API key. This is not a documented API: it
 * can change without notice. Everything that knows its requests and responses lives in this
 * folder (this client and the `Yt*Parser` objects, with tests), so a change is fixed here.
 * This client reads metadata only; audio for offline playlists comes from YouTubeAudioStreams.
 */
class YouTubeMusicClient(private val http: OkHttpClient) : MusicCatalog {

    private val json = LenientJson

    private suspend fun browse(browseId: String): JsonElement = post("browse") { put("browseId", browseId) }

    private suspend fun browseContinuation(token: String): JsonElement = post("browse") { put("continuation", token) }

    override suspend fun radio(videoId: String): List<RemoteSong> =
        YtMusicParser.panelItems(
            post("next") {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            },
        )

    override suspend fun search(query: String, kind: SearchKind): List<RemoteSong> =
        YtMusicParser.items(
            post("search") {
                put("query", query)
                put("params", searchParams(kind))
            },
        )

    override suspend fun searchArtists(query: String): List<RemoteArtist> =
        YtArtistParser.searchArtists(
            post("search") {
                put("query", query)
                put("params", searchParams(SearchKind.ARTISTS))
            },
        )

    override suspend fun searchAlbums(query: String): List<RemoteAlbum> =
        YtArtistParser.searchAlbums(
            post("search") {
                put("query", query)
                put("params", ALBUMS_PARAMS)
            },
        )

    override suspend fun artist(browseId: String): RemoteArtistPage =
        YtArtistParser.artistPage(browse(browseId))
            ?: throw UserFacingException(R.string.error_ytm_unexpected)

    override suspend fun album(browseId: String): RemoteAlbumPage =
        YtArtistParser.albumPage(browse(browseId))
            ?: throw UserFacingException(R.string.error_ytm_unexpected)

    override suspend fun playlistSongs(browseId: String): List<RemoteSong> = YtMusicParser.items(browse(browseId))

    override suspend fun playlist(playlistId: String, maxPages: Int): RemotePlaylist {
        val first = browse("VL$playlistId")
        val header = YtMusicParser.header(first)
            ?: throw UserFacingException(R.string.error_youtube_playlist_not_found)
        val songs = mutableListOf<RemoteSong>()
        var rows = 0
        var page = first
        var pages = 1
        while (true) {
            val pageRows = page.deepFindAll("musicResponsiveListItemRenderer")
            rows += pageRows.size
            pageRows.mapNotNullTo(songs) { YtMusicParser.item(it) }
            val token = YtMusicParser.continuation(page)
            if (token == null || pages >= maxPages) {
                return RemotePlaylist(header, songs, skipped = rows - songs.size, truncated = token != null)
            }
            page = browseContinuation(token)
            pages++
        }
    }

    override suspend fun song(videoId: String): RemoteSong? =
        YtMusicParser.panelItems(post("next") { put("videoId", videoId) }).firstOrNull { it.videoId == videoId }

    /**
     * Which genres come is YouTube's choice, by where the request comes from, not by any
     * country sent with it.
     */
    override suspend fun genres(language: String): List<RemoteGenre> =
        YtExploreParser.genres(post("browse", language) { put("browseId", "FEmusic_moods_and_genres") })

    override suspend fun charts(country: String, language: String): RemoteCharts =
        YtExploreParser.charts(
            post("browse", language) {
                put("browseId", "FEmusic_charts")
                putJsonObject("formData") { putJsonArray("selectedValues") { add(country) } }
            },
        )

    override suspend fun searchPodcasts(query: String): List<RemotePodcast> =
        YtPodcastParser.searchShows(
            post("search") {
                put("query", query)
                put("params", searchParams(SearchKind.PODCASTS))
            },
        )

    /** YouTube Music's "Programas famosos" (top shows) page. */
    override suspend fun popularPodcasts(): List<RemotePodcast> =
        YtPodcastParser.showCards(browse("FEmusic_top_non_music_audio_shows"))

    override suspend fun podcast(browseId: String): RemotePodcastPage =
        YtPodcastParser.showPage(browseId, browse(browseId))
            ?: throw UserFacingException(R.string.error_ytm_unexpected)

    override suspend fun moreEpisodes(token: String): RemoteEpisodes =
        YtPodcastParser.moreEpisodes(browseContinuation(token))

    /** The `params` of music.youtube.com's search chips ("Músicas", "Vídeos"…). */
    private fun searchParams(kind: SearchKind): String = when (kind) {
        SearchKind.SONGS -> "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchKind.VIDEOS -> "EgWKAQIQAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchKind.ARTISTS -> "EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchKind.PODCASTS -> "EgWKAQJQAWoQEBEQEBAEEAMQBRAJEAoQFQ%3D%3D"
    }

    private suspend fun post(
        endpoint: String,
        language: String = "pt",
        body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): JsonElement {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", CLIENT_NAME)
                    put("clientVersion", CLIENT_VERSION)
                    put("hl", language)
                    put("gl", "BR")
                }
            }
            body()
        }
        val response = http.postJson("$BASE/$endpoint?prettyPrint=false", payload.toString(), HEADERS)
        when (response.code) {
            200 -> Unit
            400, 404 -> throw UserFacingException(R.string.error_ytm_not_found)
            429 -> throw UserFacingException(R.string.error_ytm_rate_limited)
            else -> throw UserFacingException(R.string.error_ytm_http, response.code)
        }
        return runCatching { json.parseToJsonElement(response.body) }
            .getOrElse { throw UserFacingException(R.string.error_ytm_unexpected) }
    }

    companion object {
        /** The "Albums" search chip; its rows are albums, not songs, so it is no [SearchKind]. */
        private const val ALBUMS_PARAMS = "EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"

        private const val BASE = "https://music.youtube.com/youtubei/v1"
        private const val CLIENT_NAME = "WEB_REMIX"
        private const val CLIENT_VERSION = "1.20251201.01.00"
        private val HEADERS = mapOf(
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/",
            "X-YouTube-Client-Name" to "67",
            "X-YouTube-Client-Version" to CLIENT_VERSION,
            "User-Agent" to AppInfo.DESKTOP_BROWSER_USER_AGENT,
        )
    }
}
