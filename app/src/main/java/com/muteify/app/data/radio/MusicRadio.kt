package com.muteify.app.data.radio

import com.muteify.app.core.playback.AutoplaySource
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first

/**
 * Songs from the online catalog beyond the library: autoplay (the radio after the current
 * song), the Home mixes and an artist's popular songs. They stay out of the library (and
 * out of Recent, Artists and Albums) until they actually play.
 */
class MusicRadio(
    private val client: MusicCatalog,
    private val library: LibraryRepository,
    private val preferences: UserPreferencesRepository,
    private val matching: MatchingService,
) : AutoplaySource {

    /** Full details of the suggestions handed out, by video id, for saving them later. */
    private val pending = ConcurrentHashMap<String, ImportedTrack>()

    override suspend fun isEnabled(): Boolean = preferences.preferences.first().autoplay

    override suspend fun related(seedVideoId: String): List<QueueItem> =
        client.radio(seedVideoId).map { toQueueItem(it, suggested = true) }

    /**
     * A mix: [seed] (a library song) and then its YouTube Music radio. Empty when the seed
     * has no video on YouTube Music.
     */
    suspend fun mix(seed: QueueItem): List<QueueItem> {
        val videoId = matching.videoFor(seed.trackId) ?: return emptyList()
        val rest = client.radio(videoId).filter { it.videoId != videoId }.map { toQueueItem(it, suggested = false) }
        return listOf(seed) + rest
    }

    /** [artist]'s most popular songs on YouTube Music, as its search lists them. */
    suspend fun popular(artist: String, limit: Int = 10): List<QueueItem> {
        val key = artist.lowercase()
        return client.search(artist, SearchKind.SONGS)
            .filter { item -> item.artists.any { it.lowercase().contains(key) || key.contains(it.lowercase()) } }
            .distinctBy { it.title.lowercase() }
            .take(limit)
            .map { toQueueItem(it, suggested = false) }
    }

    /** YouTube Music songs (an artist's or album's) as a queue; each joins the library when it plays. */
    fun queueItems(items: List<RemoteSong>, exactVersion: Boolean = false): List<QueueItem> =
        items.map { toQueueItem(it, suggested = false, exactVersion = exactVersion) }

    /** [queueItems] for a single song. */
    fun queueItem(item: RemoteSong, exactVersion: Boolean = false): QueueItem =
        toQueueItem(item, suggested = false, exactVersion = exactVersion)

    /** A song not yet in the library: saved by [trackIdFor] when its turn comes. */
    private fun toQueueItem(item: RemoteSong, suggested: Boolean, exactVersion: Boolean = false): QueueItem {
        val track = YouTubeImporter.toTrack(item, MusicProvider.YOUTUBE_MUSIC, album = item.album)
        pending[item.videoId] = track
        return QueueItem(
            trackId = 0,
            title = track.title,
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            videoId = item.videoId,
            suggested = suggested,
            exactVersion = exactVersion,
        )
    }

    override suspend fun trackIdFor(item: QueueItem): Long {
        val videoId = requireNotNull(item.videoId) { "suggestion without a video" }
        val track = pending.remove(videoId) ?: ImportedTrack(
            title = item.title,
            artist = item.artist,
            album = null,
            durationMs = item.durationMs,
            provider = MusicProvider.YOUTUBE_MUSIC.id,
            externalId = videoId,
            artworkUrl = item.artworkUrl,
        )
        return library.trackIdFor(track, exact = item.exactVersion)
    }
}
