package com.muteify.app.data.importer.shared

import com.muteify.app.R
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.model.MusicProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Reads a playlist shared from another Muteify ([ImportLink.Shared]). The link holds only the
 * name and each song's video id, so each song's title, artist and cover are asked of the
 * [MusicCatalog], a few at a time. The songs keep those videos: no matching is needed to play.
 */
class SharedPlaylistImporter(private val catalog: MusicCatalog) {

    suspend fun import(link: ImportLink.Shared): ImportedPlaylist {
        val songs = lookUp(link.videoIds)
        val found = songs.filterNotNull()
        if (found.isEmpty()) throw UserFacingException(R.string.error_share_link_no_songs)
        return ImportedPlaylist(
            title = link.name,
            owner = null,
            artworkUrl = found.first().thumbnailUrl,
            provider = MusicProvider.YOUTUBE_MUSIC,
            sourceUrl = link.url,
            tracks = found.map { YouTubeImporter.toTrack(it, MusicProvider.YOUTUBE_MUSIC, album = null) },
            skipped = songs.size - found.size,
            shared = true,
        )
    }

    /** Each video's song, in order; null for one that is gone or failed to load. */
    private suspend fun lookUp(videoIds: List<String>): List<RemoteSong?> = coroutineScope {
        val permits = Semaphore(PARALLEL_LOOKUPS)
        videoIds.map { id ->
            async { permits.withPermit { runCatchingCancellable { catalog.song(id) }.getOrNull() } }
        }.awaitAll()
    }

    private companion object {
        const val PARALLEL_LOOKUPS = 6
    }
}
