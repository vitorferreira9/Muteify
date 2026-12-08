package com.muteify.app.data.youtube

import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.network.postJson
import com.muteify.app.data.importer.ImportException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient

/**
 * Reads public YouTube Music data the way music.youtube.com does in a browser, without an
 * API key. This is not a documented API: it can change without notice, and the parser is
 * kept small and tested so a change is quick to follow. Only metadata is read, never audio.
 */
class YouTubeMusicClient(private val http: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun browse(browseId: String): JsonElement = post("browse") { put("browseId", browseId) }

    suspend fun browseContinuation(token: String): JsonElement = post("browse") { put("continuation", token) }

    suspend fun next(videoId: String): JsonElement = post("next") { put("videoId", videoId) }

    /**
     * Songs like [videoId]'s, as YouTube Music's radio ("automix") plays after it. The first
     * entry is the song itself.
     */
    suspend fun radio(videoId: String): List<YtMusicItem> =
        YtMusicParser.panelItems(
            post("next") {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            },
        )

    /** Search limited to songs (official audio) or to videos. */
    suspend fun search(query: String, filter: SearchFilter): List<YtMusicItem> =
        YtMusicParser.items(
            post("search") {
                put("query", query)
                put("params", filter.params)
            },
        )

    /** Artists whose name matches [query], best first. */
    suspend fun searchArtists(query: String): List<YtArtistRef> =
        YtArtistParser.searchArtists(
            post("search") {
                put("query", query)
                put("params", SearchFilter.ARTISTS.params)
            },
        )

    /** An artist's page: top songs, albums, singles and similar artists. */
    suspend fun artist(browseId: String): YtArtistPage =
        YtArtistParser.artistPage(browse(browseId))
            ?: throw ImportException(R.string.error_ytm_unexpected)

    /** An album, single or EP with its tracks. */
    suspend fun album(browseId: String): YtAlbumPage =
        YtArtistParser.albumPage(browse(browseId))
            ?: throw ImportException(R.string.error_ytm_unexpected)

    /** First page of songs of a playlist (VL…), such as an artist's full top songs. */
    suspend fun playlistSongs(browseId: String): List<YtMusicItem> = YtMusicParser.items(browse(browseId))

    /**
     * The genres of "Moods & genres", named in [language] (an ISO code such as "pt"). Which
     * genres come is YouTube's choice, by where the request comes from, not by any country
     * sent with it.
     */
    suspend fun genres(language: String): List<YtGenre> =
        YtExploreParser.genres(post("browse", language) { put("browseId", "FEmusic_moods_and_genres") })

    /** The charts of [country] (ISO code, or [GLOBAL_CHARTS] for the whole world). */
    suspend fun charts(country: String, language: String): YtCharts =
        YtExploreParser.charts(
            post("browse", language) {
                put("browseId", "FEmusic_charts")
                putJsonObject("formData") { putJsonArray("selectedValues") { add(country) } }
            },
        )

    enum class SearchFilter(val params: String) {
        SONGS("EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
        VIDEOS("EgWKAQIQAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
        ARTISTS("EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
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
            400, 404 -> throw ImportException(R.string.error_ytm_not_found)
            429 -> throw ImportException(R.string.error_ytm_rate_limited)
            else -> throw ImportException(R.string.error_ytm_http, response.code)
        }
        return runCatching { json.parseToJsonElement(response.body) }
            .getOrElse { throw ImportException(R.string.error_ytm_unexpected) }
    }

    companion object {
        /** Country code YouTube Music uses for its worldwide charts. */
        const val GLOBAL_CHARTS = "ZZ"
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
