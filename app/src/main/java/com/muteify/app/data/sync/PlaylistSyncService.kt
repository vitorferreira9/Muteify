package com.muteify.app.data.sync

import android.util.Log
import com.muteify.app.data.importer.ImportException
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.importer.LinkImporter
import com.muteify.app.data.importer.UnsupportedLinkException
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import com.muteify.app.domain.model.MusicProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last resync of a playlist did. */
sealed interface SyncStatus {
    data object Running : SyncStatus
    data object UpToDate : SyncStatus
    data class Updated(val added: Int, val removed: Int) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * Reads a saved playlist from its source again and applies what changed. Opening a
 * playlist syncs it at most once per [AUTO_INTERVAL_MS]; the refresh button always does.
 * Nothing is stored about the sync itself, so the schema stays as it is.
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

    fun observe(playlistId: Long): Flow<SyncStatus?> = statuses.map { it[playlistId] }

    /** Syncs when opening the playlist, unless it was synced a moment ago. */
    fun syncIfStale(playlistId: Long) {
        val last = synchronized(lastRun) { lastRun[playlistId] }
        if (last == null || clock() - last >= AUTO_INTERVAL_MS) sync(playlistId)
    }

    /** Starts a resync; a second call while one runs is ignored. */
    fun sync(playlistId: Long) {
        synchronized(lastRun) {
            if (statuses.value[playlistId] == SyncStatus.Running) return
            lastRun[playlistId] = clock()
            statuses.update { it + (playlistId to SyncStatus.Running) }
        }
        scope.launch {
            val result = try {
                withTimeout(SYNC_TIMEOUT_MS) { run(playlistId) }
            } catch (e: TimeoutCancellationException) {
                SyncStatus.Failed("A fonte demorou demais para responder. Tente de novo.")
            } catch (e: CancellationException) {
                // Never leave the spinner on: a later tap must be able to start a new sync.
                statuses.update { it - playlistId }
                throw e
            } catch (e: ImportException) {
                SyncStatus.Failed(e.message ?: GENERIC_ERROR)
            } catch (e: UnsupportedLinkException) {
                SyncStatus.Failed(e.message ?: GENERIC_ERROR)
            } catch (e: Exception) {
                Log.w(TAG, "Sync of playlist $playlistId failed", e)
                SyncStatus.Failed(GENERIC_ERROR)
            }
            statuses.update { it + (playlistId to result) }
        }
    }

    private suspend fun run(playlistId: Long): SyncStatus {
        // Playlists made in Muteify have no source to read.
        val url = library.playlistSourceUrl(playlistId)?.takeIf { it.isNotBlank() } ?: return SyncStatus.UpToDate
        val remote = importer.import(ImportLinkParser.parse(url), library.sourceIdsWithArtwork(MusicProvider.SPOTIFY))
        // An empty answer is more likely a provider hiccup than a playlist emptied on purpose.
        if (remote.tracks.isEmpty()) return SyncStatus.Failed("A fonte não devolveu nenhuma música; nada foi alterado.")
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
        const val GENERIC_ERROR = "Não foi possível atualizar a playlist agora."
    }
}
