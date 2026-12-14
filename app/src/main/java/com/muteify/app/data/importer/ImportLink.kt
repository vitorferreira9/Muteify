package com.muteify.app.data.importer

import androidx.annotation.StringRes
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.data.share.PlaylistCode
import java.net.URI

/** A link the importer understands, reduced to the provider and the ids it needs. */
sealed interface ImportLink {
    val url: String

    data class Spotify(val kind: Kind, val id: String, override val url: String) : ImportLink {
        enum class Kind(val path: String) { PLAYLIST("playlist"), ALBUM("album"), TRACK("track") }
    }

    /** YouTube or YouTube Music ([music]): a playlist, or a single video. */
    sealed interface YouTube : ImportLink {
        val music: Boolean

        /** A playlist; it wins over the video when a link has both. */
        data class Playlist(val playlistId: String, override val music: Boolean, override val url: String) : YouTube

        data class Video(val videoId: String, override val music: Boolean, override val url: String) : YouTube
    }

    /** A playlist shared from another Muteify: its name and songs travel in its code ([url]). */
    data class Shared(val name: String, val videoIds: List<String>, override val url: String) : ImportLink
}

/** Why a link was refused, in words for the user. */
class UnsupportedLinkException(@StringRes val messageRes: Int) : Exception() {
    val text: UiText get() = UiText.of(messageRes)
}

object ImportLinkParser {

    private val spotifyId = Regex("^[A-Za-z0-9]{22}$")
    private val youtubeVideoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val youtubeListId = Regex("^[A-Za-z0-9_-]{10,64}$")

    /** Parses pasted text (URL or spotify: URI). Throws [UnsupportedLinkException]. */
    fun parse(input: String): ImportLink {
        val text = input.trim()
        if (text.startsWith("spotify:")) return parseSpotifyUri(text)
        PlaylistCode.find(text)?.let { return parseShared(it) }
        val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull()
            ?: throw UnsupportedLinkException(R.string.error_link_invalid)
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")
            ?: throw UnsupportedLinkException(R.string.error_link_invalid)
        return when (host) {
            "open.spotify.com", "play.spotify.com" -> parseSpotifyPath(uri.path.orEmpty(), text)
            "spotify.link" -> throw UnsupportedLinkException(
                R.string.error_spotify_short_link,
            )
            "youtube.com", "music.youtube.com", "youtu.be" -> parseYouTube(uri, host, text)
            else -> throw UnsupportedLinkException(R.string.error_link_unsupported)
        }
    }

    /** A code from Muteify's Share: its songs, or the playlist it was imported from. */
    private fun parseShared(code: String): ImportLink =
        when (val content = PlaylistCode.parse(code)) {
            is PlaylistCode.Content.Songs -> ImportLink.Shared(content.name, content.videoIds, code)
            is PlaylistCode.Content.Imported -> parse(content.url)
            null -> throw UnsupportedLinkException(R.string.error_share_link_invalid)
        }

    private fun parseSpotifyUri(text: String): ImportLink {
        val parts = text.split(':')
        if (parts.size != 3) throw UnsupportedLinkException(R.string.error_spotify_uri_invalid)
        return spotify(parts[1], parts[2], text)
    }

    private fun parseSpotifyPath(path: String, original: String): ImportLink {
        // Paths look like /playlist/{id}, /intl-pt/album/{id} or /embed/track/{id}.
        val segments = path.split('/').filter { it.isNotEmpty() && !it.startsWith("intl-") && it != "embed" }
        if (segments.size < 2) throw UnsupportedLinkException(R.string.error_spotify_use_link)
        return spotify(segments[0], segments[1], original)
    }

    private fun spotify(type: String, id: String, original: String): ImportLink {
        val kind = ImportLink.Spotify.Kind.entries.firstOrNull { it.path == type }
            ?: throw UnsupportedLinkException(R.string.error_spotify_kind)
        if (!spotifyId.matches(id)) throw UnsupportedLinkException(R.string.error_spotify_id_invalid)
        return ImportLink.Spotify(kind, id, original)
    }

    private fun parseYouTube(uri: URI, host: String, original: String): ImportLink {
        val query = queryParams(uri.rawQuery)
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val music = host == "music.youtube.com"

        var listId = query["list"]
        var videoId: String? = query["v"]
        when {
            host == "youtu.be" -> videoId = segments.firstOrNull()
            segments.firstOrNull() in setOf("shorts", "live", "embed") -> videoId = segments.getOrNull(1)
            segments.firstOrNull() == "browse" -> {
                // YouTube Music playlists also appear as /browse/VL{playlistId}.
                val browseId = segments.getOrNull(1).orEmpty()
                if (!browseId.startsWith("VL")) {
                    throw UnsupportedLinkException(R.string.error_ytm_copy_playlist_link)
                }
                listId = browseId.removePrefix("VL")
            }
        }
        listId = listId?.takeIf { youtubeListId.matches(it) }
        videoId = videoId?.takeIf { youtubeVideoId.matches(it) }
        val personal = listId != null && (listId.startsWith("RD") || listId == "LL" || listId == "WL")
        return when {
            listId != null && !personal -> ImportLink.YouTube.Playlist(listId, music, original)
            videoId != null -> ImportLink.YouTube.Video(videoId, music, original)
            personal -> throw UnsupportedLinkException(R.string.error_youtube_private_lists)
            else -> throw UnsupportedLinkException(R.string.error_youtube_use_link)
        }
    }

    private fun queryParams(raw: String?): Map<String, String> =
        raw.orEmpty().split('&').mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i <= 0) null else pair.substring(0, i) to java.net.URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }.toMap()
}
