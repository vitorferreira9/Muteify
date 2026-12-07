package com.muteify.app.data.importer.spotify

import com.muteify.app.data.importer.ImportException
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64

/** What the public embed page exposes about a playlist, album or track. */
data class SpotifyEntity(
    val type: String,
    val name: String,
    val subtitle: String?,
    val imageUrl: String?,
    val tracks: List<ImportedTrack>,
    /** Entries the embed lists without a title or artist, so they cannot be imported. */
    val skipped: Int,
)

/**
 * Reads the JSON embedded in https://open.spotify.com/embed/{type}/{id}, the approach of the
 * spotify-url-info library. Spotify has changed the container three times, so all known
 * ones are tried: `__NEXT_DATA__` (current), `initial-state` and `resource` (base64).
 */
object SpotifyEmbedParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val scriptPattern =
        Regex("<script[^>]*\\bid=\"(__NEXT_DATA__|initial-state|resource)\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)

    fun parse(html: String): SpotifyEntity {
        val scripts = scriptPattern.findAll(html).associate { it.groupValues[1] to it.groupValues[2].trim() }
        val entity = scripts["__NEXT_DATA__"]?.let { raw ->
            json.parseToJsonElement(raw).path("props", "pageProps", "state", "data", "entity")
        } ?: scripts["initial-state"]?.let { raw ->
            json.parseToJsonElement(decodeBase64(raw)).path("data", "entity")
        } ?: scripts["resource"]?.let { raw -> json.parseToJsonElement(decodeBase64(raw)) }

        val obj = entity as? JsonObject
            ?: throw ImportException("O Spotify mudou o formato da página pública e o Muteify ainda não sabe lê-lo.")
        return toEntity(obj)
    }

    private fun toEntity(e: JsonObject): SpotifyEntity {
        val type = e.string("type") ?: "playlist"
        val name = e.string("name") ?: e.string("title") ?: "Sem título"
        val album = if (type == "album") name else null
        val rawTracks = (e["trackList"] as? JsonArray)?.map { it.jsonObject } ?: listOf(e)
        val image = largestImage(e)
        // Album and single-track embeds share one cover; playlist tracks carry none.
        val trackArt = if (type == "playlist") null else image
        val tracks = rawTracks.mapNotNull { toTrack(it, album)?.copy(artworkUrl = trackArt) }
        return SpotifyEntity(type, name, e.string("subtitle"), image, tracks, rawTracks.size - tracks.size)
    }

    private fun toTrack(t: JsonObject, album: String?): ImportedTrack? {
        val title = t.string("title") ?: t.string("name") ?: return null
        val artists = (t["artists"] as? JsonArray)
            ?.mapNotNull { it.jsonObject.string("name") }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
        val artist = artists ?: t.string("subtitle") ?: return null
        val uri = t.string("uri")
        return ImportedTrack(
            title = title,
            artist = artist,
            album = album,
            durationMs = t["duration"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 },
            provider = MusicProvider.SPOTIFY.id,
            externalId = uri?.substringAfterLast(':'),
        )
    }

    /** Playlists carry `coverArt.sources`; albums and tracks `visualIdentity.image`. */
    private fun largestImage(e: JsonObject): String? {
        val candidates = (e.path("coverArt", "sources") as? JsonArray)
            ?: (e.path("visualIdentity", "image") as? JsonArray)
            ?: (e["images"] as? JsonArray)
            ?: return null
        return candidates.map { it.jsonObject }
            .maxByOrNull { img ->
                img["maxHeight"]?.jsonPrimitive?.intOrNull ?: img["width"]?.jsonPrimitive?.intOrNull ?: 0
            }
            ?.string("url")
    }

    private fun decodeBase64(raw: String): String = Base64.decode(raw).decodeToString()
}
