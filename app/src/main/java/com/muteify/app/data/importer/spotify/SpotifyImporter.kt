package com.muteify.app.data.importer.spotify

import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.LenientJson
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.network.getText
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.data.importer.string
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/**
 * Imports public Spotify playlists, albums and tracks without login, from the embed page.
 * The embed lists at most [EMBED_LIMIT] tracks; for bigger playlists the public page's
 * `music:song_count` tells how many exist, so the user is warned the import is partial.
 */
class SpotifyImporter(private val http: OkHttpClient) {

    /** [knownCovers]: track ids whose cover the library has already, not fetched again. */
    suspend fun import(link: ImportLink.Spotify, knownCovers: Set<String> = emptySet()): ImportedPlaylist {
        val embedUrl = "https://open.spotify.com/embed/${link.kind.path}/${link.id}"
        val response = http.getText(embedUrl, BROWSER_HEADERS)
        when (response.code) {
            200 -> Unit
            404 -> throw UserFacingException(R.string.error_spotify_not_found)
            429 -> throw UserFacingException(R.string.error_spotify_rate_limited)
            else -> throw UserFacingException(R.string.error_spotify_http, response.code)
        }
        val entity = SpotifyEmbedParser.parse(response.body)
        if (entity.tracks.isEmpty()) {
            throw UserFacingException(R.string.error_no_public_tracks_link)
        }
        val atCap = link.kind == ImportLink.Spotify.Kind.PLAYLIST && entity.tracks.size >= EMBED_LIMIT
        val total = if (atCap) publicSongCount(link.id) else null
        val canonicalUrl = "https://open.spotify.com/${link.kind.path}/${link.id}"
        return ImportedPlaylist(
            title = entity.name,
            owner = entity.subtitle,
            artworkUrl = entity.imageUrl,
            provider = MusicProvider.SPOTIFY,
            sourceUrl = canonicalUrl,
            tracks = withCovers(entity.tracks, knownCovers),
            skipped = entity.skipped,
            // At the cap with an unknown total the list may still be complete; say "possibly".
            truncated = atCap && (total == null || total > entity.tracks.size),
            totalAvailable = total,
        )
    }

    /** Name and cover of a playlist, from one embed request (no track covers). */
    suspend fun preview(playlistId: String): Pair<String, String?> {
        val response = http.getText("https://open.spotify.com/embed/playlist/$playlistId", BROWSER_HEADERS)
        if (response.code != 200) throw UserFacingException(R.string.error_spotify_http, response.code)
        val entity = SpotifyEmbedParser.parse(response.body)
        return entity.name to entity.imageUrl
    }

    /**
     * Playlist embeds list tracks without covers. Spotify's public oEmbed endpoint returns
     * each track's album cover; failures leave the generated cover in place.
     */
    private suspend fun withCovers(tracks: List<ImportedTrack>, known: Set<String>): List<ImportedTrack> = coroutineScope {
        val permits = Semaphore(COVER_CONCURRENCY)
        val covers = tracks.map { it.externalId }.distinct().filterNotNull().filter { id ->
            id !in known && tracks.any { it.externalId == id && it.artworkUrl == null }
        }.map { id ->
            async { id to permits.withPermit { trackCover(id) } }
        }.awaitAll().toMap()
        tracks.map { t -> if (t.artworkUrl == null) t.copy(artworkUrl = covers[t.externalId]) else t }
    }

    private suspend fun trackCover(trackId: String): String? {
        val url = "https://open.spotify.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", "https://open.spotify.com/track/$trackId")
            .build().toString()
        return try {
            val response = http.getText(url, BROWSER_HEADERS)
            if (response.code != 200) null else json.parseToJsonElement(response.body).string("thumbnail_url")
        } catch (e: UserFacingException) {
            null
        } catch (e: SerializationException) {
            null
        }
    }

    /** Reads `<meta name="music:song_count">` from the public page; null if unavailable. */
    private suspend fun publicSongCount(playlistId: String): Int? = runCatchingCancellable {
        val page = http.getText("https://open.spotify.com/playlist/$playlistId", BROWSER_HEADERS)
        SONG_COUNT.find(page.body)?.groupValues?.get(1)?.toInt()
    }.getOrNull()

    private val json = LenientJson

    companion object {
        const val EMBED_LIMIT = 100
        private const val COVER_CONCURRENCY = 8
        private val SONG_COUNT = Regex("<meta name=\"music:song_count\" content=\"(\\d+)\"")
        private val BROWSER_HEADERS = mapOf(
            "User-Agent" to AppInfo.MOBILE_BROWSER_USER_AGENT,
            "Accept-Language" to "pt-BR,pt;q=0.9,en;q=0.8",
        )
    }
}
