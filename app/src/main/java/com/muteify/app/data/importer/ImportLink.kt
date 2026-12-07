package com.muteify.app.data.importer

import java.net.URI

/** A link the importer understands, reduced to the provider and the ids it needs. */
sealed interface ImportLink {
    val url: String

    data class Spotify(val kind: Kind, val id: String, override val url: String) : ImportLink {
        enum class Kind(val path: String) { PLAYLIST("playlist"), ALBUM("album"), TRACK("track") }
    }

    /** YouTube or YouTube Music. [playlistId] wins over [videoId] when a link has both. */
    data class YouTube(
        val playlistId: String?,
        val videoId: String?,
        val music: Boolean,
        override val url: String,
    ) : ImportLink
}

/** Why a link was refused, in words for the user. */
class UnsupportedLinkException(message: String) : Exception(message)

object ImportLinkParser {

    private val spotifyId = Regex("^[A-Za-z0-9]{22}$")
    private val youtubeVideoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val youtubeListId = Regex("^[A-Za-z0-9_-]{10,64}$")

    /** Parses pasted text (URL or spotify: URI). Throws [UnsupportedLinkException]. */
    fun parse(input: String): ImportLink {
        val text = input.trim()
        if (text.startsWith("spotify:")) return parseSpotifyUri(text)
        val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull()
            ?: throw UnsupportedLinkException("Link inválido.")
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")
            ?: throw UnsupportedLinkException("Link inválido.")
        return when (host) {
            "open.spotify.com", "play.spotify.com" -> parseSpotifyPath(uri.path.orEmpty(), text)
            "spotify.link" -> throw UnsupportedLinkException(
                "Links curtos spotify.link não são aceitos. No Spotify use Compartilhar > Copiar link da playlist.",
            )
            "youtube.com", "music.youtube.com", "youtu.be" -> parseYouTube(uri, host, text)
            else -> throw UnsupportedLinkException("Por enquanto o Muteify importa do Spotify, YouTube e YouTube Music.")
        }
    }

    private fun parseSpotifyUri(text: String): ImportLink {
        val parts = text.split(':')
        if (parts.size != 3) throw UnsupportedLinkException("URI do Spotify inválida.")
        return spotify(parts[1], parts[2], text)
    }

    private fun parseSpotifyPath(path: String, original: String): ImportLink {
        // Paths look like /playlist/{id}, /intl-pt/album/{id} or /embed/track/{id}.
        val segments = path.split('/').filter { it.isNotEmpty() && !it.startsWith("intl-") && it != "embed" }
        if (segments.size < 2) throw UnsupportedLinkException("Use o link de uma playlist, álbum ou música do Spotify.")
        return spotify(segments[0], segments[1], original)
    }

    private fun spotify(type: String, id: String, original: String): ImportLink {
        val kind = ImportLink.Spotify.Kind.entries.firstOrNull { it.path == type }
            ?: throw UnsupportedLinkException("Só playlists, álbuns e músicas do Spotify podem ser importados.")
        if (!spotifyId.matches(id)) throw UnsupportedLinkException("Id do Spotify inválido.")
        return ImportLink.Spotify(kind, id, original)
    }

    private fun parseYouTube(uri: URI, host: String, original: String): ImportLink {
        val query = queryParams(uri.rawQuery)
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val music = host == "music.youtube.com"

        var listId = query["list"]
        var videoId = query["v"]
        when {
            host == "youtu.be" -> videoId = segments.firstOrNull()
            segments.firstOrNull() in setOf("shorts", "live", "embed") -> videoId = segments.getOrNull(1)
            segments.firstOrNull() == "browse" -> {
                // YouTube Music playlists also appear as /browse/VL{playlistId}.
                val browseId = segments.getOrNull(1).orEmpty()
                if (!browseId.startsWith("VL")) {
                    throw UnsupportedLinkException("Abra o álbum ou playlist no YouTube Music e copie o link da playlist.")
                }
                listId = browseId.removePrefix("VL")
            }
        }
        listId = listId?.takeIf { youtubeListId.matches(it) }
        videoId = videoId?.takeIf { youtubeVideoId.matches(it) }
        if (listId == null && videoId == null) {
            throw UnsupportedLinkException("Use o link de uma playlist ou vídeo do YouTube.")
        }
        if (listId != null && (listId.startsWith("RD") || listId == "LL" || listId == "WL")) {
            if (videoId == null) {
                throw UnsupportedLinkException("Mixes automáticos e listas pessoais (Curtidas, Assistir mais tarde) não são públicos.")
            }
            listId = null
        }
        return ImportLink.YouTube(listId, videoId, music, original)
    }

    private fun queryParams(raw: String?): Map<String, String> =
        raw.orEmpty().split('&').mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i <= 0) null else pair.substring(0, i) to java.net.URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }.toMap()
}
