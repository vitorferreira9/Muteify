package com.muteify.app.data.share

import com.muteify.app.R
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.playback.VideoResolver
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.repository.LibraryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Turns a playlist of the library into a [PlaylistCode]. An imported playlist the user did
 * not add songs to shares its source, a short code; any other shares the video of each song,
 * found with [videos] (already known for songs that played or were matched).
 */
class PlaylistSharer(
    private val library: LibraryRepository,
    private val videos: VideoResolver,
) {
    /** A code ready to show and copy. */
    data class Shared(
        val name: String,
        val code: String,
        /** Songs the code carries. */
        val songs: Int,
        /** Songs left out: no video found for them. */
        val leftOut: Int,
        /** Songs past [PlaylistCode.MAX_SONGS], not in the code. */
        val cut: Int,
    ) {
        /** Small enough to be read from a QR code on a phone screen. */
        val fitsQr: Boolean get() = code.length <= PlaylistCode.MAX_QR_LENGTH
    }

    /** Throws [UserFacingException] when there is nothing to share. */
    suspend fun share(playlistId: Long): Shared {
        val playlist = library.playlistForSharing(playlistId)
            ?: throw UserFacingException(R.string.share_error)
        playlist.sourceUrl?.let(::importedCode)?.let { code ->
            return Shared(playlist.name, code, songs = playlist.trackIds.size, leftOut = 0, cut = 0)
        }
        val wanted = playlist.trackIds.take(PlaylistCode.MAX_SONGS)
        val ids = videosOf(wanted)
        val found = ids.filterNotNull()
        if (found.isEmpty()) throw UserFacingException(R.string.share_no_songs)
        return Shared(
            name = playlist.name,
            code = PlaylistCode.songs(playlist.name, found),
            songs = found.size,
            leftOut = ids.size - found.size,
            cut = playlist.trackIds.size - wanted.size,
        )
    }

    /** The short code of a Spotify or YouTube playlist; null for anything else. */
    private fun importedCode(sourceUrl: String): String? {
        val link = runCatching { ImportLinkParser.parse(sourceUrl) }.getOrNull() ?: return null
        return when (link) {
            is ImportLink.Spotify -> PlaylistCode.imported(
                when (link.kind) {
                    ImportLink.Spotify.Kind.PLAYLIST -> PlaylistCode.Source.SPOTIFY_PLAYLIST
                    ImportLink.Spotify.Kind.ALBUM -> PlaylistCode.Source.SPOTIFY_ALBUM
                    ImportLink.Spotify.Kind.TRACK -> PlaylistCode.Source.SPOTIFY_TRACK
                },
                link.id,
            )
            is ImportLink.YouTube.Playlist -> PlaylistCode.imported(
                if (link.music) PlaylistCode.Source.YOUTUBE_MUSIC_PLAYLIST else PlaylistCode.Source.YOUTUBE_PLAYLIST,
                link.playlistId,
            )
            is ImportLink.YouTube.Video, is ImportLink.Shared -> null
        }
    }

    private suspend fun videosOf(trackIds: List<Long>): List<String?> = coroutineScope {
        val permits = Semaphore(PARALLEL_LOOKUPS)
        trackIds.map { id ->
            async { permits.withPermit { runCatchingCancellable { videos.videoFor(id) }.getOrNull() } }
        }.awaitAll()
    }

    private companion object {
        const val PARALLEL_LOOKUPS = 4
    }
}
