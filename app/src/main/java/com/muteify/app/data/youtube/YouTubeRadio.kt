package com.muteify.app.data.youtube

import com.muteify.app.core.playback.AutoplaySource
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first

/**
 * Autoplay from YouTube Music's radio: the songs it would play after the current one.
 * Suggestions stay out of the library (and out of Recent, Artists and Albums) until they
 * actually play.
 */
class YouTubeRadio(
    private val client: YouTubeMusicClient,
    private val library: LibraryRepository,
    private val preferences: UserPreferencesRepository,
) : AutoplaySource {

    /** Full details of the suggestions handed out, by video id, for saving them later. */
    private val pending = ConcurrentHashMap<String, ImportedTrack>()

    override suspend fun isEnabled(): Boolean = preferences.preferences.first().autoplay

    override suspend fun related(seedVideoId: String): List<QueueItem> =
        client.radio(seedVideoId).map { item ->
            val track = YouTubeImporter.toTrack(item, MusicProvider.YOUTUBE_MUSIC, album = null)
            pending[item.videoId] = track
            QueueItem(
                trackId = 0,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                durationMs = track.durationMs,
                videoId = item.videoId,
                suggested = true,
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
        return library.trackIdFor(track)
    }
}
