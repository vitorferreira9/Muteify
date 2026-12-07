package com.muteify.app.data.matching

import android.util.Log
import com.muteify.app.core.database.dao.MatchProgressRow
import com.muteify.app.core.database.dao.ProviderSourceDao
import com.muteify.app.core.database.dao.TrackDao
import com.muteify.app.core.database.entity.ProviderSourceEntity
import com.muteify.app.core.database.entity.TrackEntity
import com.muteify.app.data.youtube.YouTubeMusicClient
import com.muteify.app.data.youtube.YouTubeMusicClient.SearchFilter
import com.muteify.app.domain.model.MusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Finds each playlist track on YouTube Music and stores the video id in `provider_sources`.
 * Tracks imported from YouTube already are their own source. Results are cached per
 * track, so a song shared by several playlists is searched once.
 */
class MatchingService(
    private val sources: ProviderSourceDao,
    private val tracks: TrackDao,
    private val youtube: YouTubeMusicClient,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val running = mutableMapOf<Long, Job>()
    private val _active = MutableStateFlow<Set<Long>>(emptySet())
    /** Playlists being matched right now. */
    val active: StateFlow<Set<Long>> = _active.asStateFlow()

    fun observeProgress(playlistId: Long): Flow<MatchProgressRow> = sources.observeProgress(playlistId, PROVIDER)

    /** Ids of tracks searched for and not found. */
    fun observeMissing(playlistId: Long): Flow<Set<Long>> =
        sources.observeStatuses(playlistId, PROVIDER).map { rows ->
            rows.filter { it.status == STATUS_NOT_FOUND }.mapTo(HashSet()) { it.trackId }
        }

    /** Starts matching in the background; a second call for the same playlist is ignored. */
    fun matchPlaylist(playlistId: Long, retryMisses: Boolean = false) {
        synchronized(running) {
            if (running[playlistId]?.isActive == true) return
            _active.update { it + playlistId }
            running[playlistId] = scope.launch {
                try {
                    if (retryMisses) sources.forgetMisses(playlistId, PROVIDER)
                    val tracks = sources.unresolvedTracks(playlistId, PROVIDER)
                    val permits = Semaphore(CONCURRENCY)
                    coroutineScope {
                        tracks.map { track -> async { permits.withPermit { resolve(track) } } }.awaitAll()
                    }
                } finally {
                    _active.update { it - playlistId }
                }
            }
        }
    }

    /**
     * Video to play for a track: the stored match, or a search right now. [exclude] lists
     * videos that refused to play in the embedded player, so the next best one is found.
     */
    suspend fun videoFor(trackId: Long, exclude: Set<String> = emptySet()): String? {
        val cached = sources.find(trackId, PROVIDER)
        if (cached != null && cached.externalId !in exclude) {
            return cached.externalId.takeIf { cached.status == STATUS_MATCHED }
        }
        val track = tracks.findById(trackId) ?: return null
        resolve(track, exclude)
        return sources.find(trackId, PROVIDER)
            ?.takeIf { it.status == STATUS_MATCHED && it.externalId !in exclude }
            ?.externalId
    }

    private suspend fun resolve(track: TrackEntity, exclude: Set<String> = emptySet()) {
        val own = MusicProvider.fromId(track.sourceProvider)
        val ownVideo = track.sourceExternalId?.takeIf {
            (own == MusicProvider.YOUTUBE || own == MusicProvider.YOUTUBE_MUSIC) && it !in exclude
        }
        if (ownVideo != null) {
            save(track.id, ownVideo, 1f)
            return
        }
        val query = MatchQuery(track.title, track.artistName, track.albumTitle, track.durationMs)
        val result = try {
            search(query, exclude)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Network, service or format error: leave unresolved so a later run retries,
            // without cancelling the other tracks of the batch.
            Log.w(TAG, "search failed for '${track.artistName} - ${track.title}'", e)
            return
        }
        Log.d(TAG, "'${track.artistName} - ${track.title}' -> ${result?.item?.let { "${it.videoId} ${it.artists} - ${it.title}" }} (${result?.score})")
        if (result == null) {
            sources.replace(entity(track.id, externalId = "", score = 0f, status = STATUS_NOT_FOUND))
        } else {
            save(track.id, result.item.videoId, result.score)
        }
    }

    /** Official audio first; music videos only when no song is close enough. */
    private suspend fun search(query: MatchQuery, exclude: Set<String>): MatchResult? {
        val text = TrackMatcher.searchQuery(query)
        val songs = youtube.search(text, SearchFilter.SONGS).filter { it.videoId !in exclude }
        TrackMatcher.best(query, songs)?.let { return it }
        val videos = youtube.search(text, SearchFilter.VIDEOS).filter { it.videoId !in exclude }
        return TrackMatcher.best(query, videos)
    }

    private suspend fun save(trackId: Long, videoId: String, score: Float) =
        sources.replace(entity(trackId, videoId, score, STATUS_MATCHED))

    private fun entity(trackId: Long, externalId: String, score: Float, status: String) = ProviderSourceEntity(
        trackId = trackId,
        provider = PROVIDER,
        externalId = externalId,
        playbackUri = if (externalId.isEmpty()) null else "https://music.youtube.com/watch?v=$externalId",
        matchScore = score,
        status = status,
        resolvedAt = clock(),
        expiresAt = null,
    )

    companion object {
        const val PROVIDER = "youtube"
        const val STATUS_MATCHED = "matched"
        const val STATUS_NOT_FOUND = "not_found"
        private const val CONCURRENCY = 4
        private const val TAG = "MuteifyMatch"
    }
}
