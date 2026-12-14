package com.muteify.app.data.sync

import android.util.Log
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.data.importer.LinkImporter
import com.muteify.app.data.importer.UnsupportedLinkException
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.MusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** What the last resync of a playlist did. */
sealed interface SyncStatus {
    data object Running : SyncStatus
    data object UpToDate : SyncStatus
    data class Updated(val added: Int, val removed: Int) : SyncStatus
    /** The source changed; nothing is applied until the user asks ([PlaylistSyncService.apply]). */
    data class Pending(val added: Int, val removed: Int) : SyncStatus
    data class Failed(val message: UiText) : SyncStatus
}

/**
 * Reads a saved playlist from its source again. Opening a playlist checks it at most once
 * per [AUTO_INTERVAL_MS] and, when the source changed, only reports it ([SyncStatus.Pending])
 * until the user taps Update; the refresh button checks and applies at once. Applying keeps
 * the songs the user added where they are (see [LibraryRepository.resyncPlaylist]).
 * Nothing is stored about the sync itself.
 */
class PlaylistSyncService(
    private val library: LibraryRepository,
    private val importer: LinkImporter,
    private val matching: MatchingService,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val statuses = MutableStateFlow<Map<Long, SyncStatus>>(emptyMap())
    private val lastRun = mutableMapOf<Long, Long>()
    /** What the source listed at the last check that found changes, kept for [apply]. */
    private val fetched = mutableMapOf<Long, ImportedPlaylist>()

    fun observe(playlistId: Long): Flow<SyncStatus?> = statuses.map { it[playlistId] }

    /** Checks the source when opening the playlist, unless it was checked a moment ago. */
    fun syncIfStale(playlistId: Long) {
        val last = synchronized(lastRun) { lastRun[playlistId] }
        if (last == null || clock() - last >= AUTO_INTERVAL_MS) sync(playlistId, applyChanges = false)
    }

    /** Applies the changes a check found, without reading the source again. */
    fun apply(playlistId: Long) {
        val remote = synchronized(lastRun) { fetched[playlistId] } ?: return sync(playlistId)
        launchSync(playlistId) { applyRemote(playlistId, remote) }
    }

    /** Starts a resync; with [applyChanges] off it only reports them. A second call while one runs is ignored. */
    fun sync(playlistId: Long, applyChanges: Boolean = true) = launchSync(playlistId) { run(playlistId, applyChanges) }

    private fun launchSync(playlistId: Long, block: suspend () -> SyncStatus) {
        synchronized(lastRun) {
            if (statuses.value[playlistId] == SyncStatus.Running) return
            lastRun[playlistId] = clock()
            statuses.update { it + (playlistId to SyncStatus.Running) }
        }
        scope.launch {
            val result = try {
                withTimeout(SYNC_TIMEOUT_MS) { block() }
            } catch (e: TimeoutCancellationException) {
                SyncStatus.Failed(UiText.of(R.string.sync_error_timeout))
            } catch (e: CancellationException) {
                // Never leave the spinner on: a later tap must be able to start a new sync.
                statuses.update { it - playlistId }
                throw e
            } catch (e: UserFacingException) {
                SyncStatus.Failed(e.text)
            } catch (e: UnsupportedLinkException) {
                SyncStatus.Failed(e.text)
            } catch (e: Exception) {
                Log.w(TAG, "Sync of playlist $playlistId failed", e)
                SyncStatus.Failed(GENERIC_ERROR)
            }
            statuses.update { it + (playlistId to result) }
        }
    }

    private suspend fun run(playlistId: Long, applyChanges: Boolean): SyncStatus {
        // Playlists made in Muteify have no source to read.
        val url = library.playlistSourceUrl(playlistId)?.takeIf { it.isNotBlank() } ?: return SyncStatus.UpToDate
        val remote = importer.import(ImportLinkParser.parse(url), library.sourceIdsWithArtwork(MusicProvider.SPOTIFY))
        // An empty answer is more likely a provider hiccup than a playlist emptied on purpose.
        if (remote.tracks.isEmpty()) return SyncStatus.Failed(UiText.of(R.string.sync_error_empty))
        if (applyChanges) return applyRemote(playlistId, remote)
        val preview = library.previewResync(playlistId, remote.tracks)
        synchronized(lastRun) { if (preview == null) fetched.remove(playlistId) else fetched[playlistId] = remote }
        return if (preview == null) SyncStatus.UpToDate else SyncStatus.Pending(preview.added, preview.removed)
    }

    private suspend fun applyRemote(playlistId: Long, remote: ImportedPlaylist): SyncStatus {
        synchronized(lastRun) { fetched.remove(playlistId) }
        val change = library.resyncPlaylist(playlistId, remote.tracks, remote.artworkUrl)
            ?: return SyncStatus.UpToDate
        // A matching run already going would not see the new tracks; start another after it.
        scope.launch {
            matching.active.first { playlistId !in it }
            matching.matchPlaylist(playlistId)
        }
        return SyncStatus.Updated(change.added, change.removed)
    }

    private companion object {
        const val TAG = "PlaylistSync"
        const val AUTO_INTERVAL_MS = 15 * 60 * 1000L
        /** Longest a resync may run before it is given up and reported as failed. */
        const val SYNC_TIMEOUT_MS = 90_000L
        val GENERIC_ERROR = UiText.of(R.string.sync_error_generic)
    }
}
