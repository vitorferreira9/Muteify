package com.muteify.app.data.download

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.muteify.app.core.database.dao.DownloadDao
import com.muteify.app.core.database.dao.KeptPlaylistRow
import com.muteify.app.core.database.dao.WantedDownloadRow
import com.muteify.app.core.database.entity.DownloadEntity
import com.muteify.app.core.database.entity.PlaylistDownloadEntity
import com.muteify.app.core.playback.OfflineAudio
import com.muteify.app.core.playback.OfflineTrack
import com.muteify.app.data.local.UserPreferencesRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How far a kept playlist is from being fully on the device. */
data class PlaylistDownloadStatus(
    /** The user asked to keep this playlist offline. */
    val kept: Boolean,
    val quality: AudioQuality?,
    val total: Int,
    val done: Int,
    /** Songs with no match on YouTube Music, or that failed every try. */
    val failed: Int,
    /** Bytes of this playlist's songs on the device. */
    val bytes: Long,
    /** 0..1, counting the part already fetched of the songs downloading now. */
    val progress: Float,
) {
    val downloading: Boolean get() = kept && done + failed < total
    val complete: Boolean get() = kept && total > 0 && done + failed >= total

    companion object {
        val NONE = PlaylistDownloadStatus(false, null, 0, 0, 0, 0, 0f)
    }
}

/**
 * What downloads take: [bytes] for [songs] songs, [freeBytes] left on the device, and each
 * kept playlist's share (a song in two playlists counts in both).
 */
data class DownloadStorage(
    val songs: Int,
    val bytes: Long,
    val freeBytes: Long = 0,
    val playlists: List<KeptPlaylistRow> = emptyList(),
)

/**
 * Offline playlists. Marking a playlist ([keep]) is all the UI does: every song of every
 * kept playlist gets a [DownloadEntity], a [DownloadWorker] fetches the queued ones, and
 * songs no kept playlist holds any more are deleted, files included. Songs added to a kept
 * playlist later download by themselves.
 *
 * Files live in the app's private storage ([directory]): no permission needed, and they go
 * away with the app.
 */
class DownloadRepository(
    context: Context,
    private val dao: DownloadDao,
    private val preferences: UserPreferencesRepository,
    private val scope: CoroutineScope,
) : OfflineAudio {

    private val appContext = context.applicationContext
    val directory: File = File(appContext.filesDir, "downloads").apply { mkdirs() }
    private val reconcileLock = Mutex()

    /** Starts following kept playlists; call once, at app start. */
    fun start() {
        scope.launch {
            dao.observeWanted().distinctUntilChanged().collect {
                reconcile(it)
                schedule()
            }
        }
    }

    suspend fun keep(playlistId: Long, quality: AudioQuality) {
        dao.keepPlaylist(PlaylistDownloadEntity(playlistId, quality.ordinal, System.currentTimeMillis()))
        // Asking again is how songs that failed get another chance.
        dao.retryFailed(playlistId)
        schedule()
    }

    /** Stops keeping [playlistId]; its songs' files go unless another kept playlist has them. */
    suspend fun forget(playlistId: Long) = dao.forgetPlaylist(playlistId)

    suspend fun forgetAll() = dao.forgetAllPlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistDownloadStatus> = combine(
        dao.observeKept(playlistId),
        dao.observeForPlaylist(playlistId),
        dao.observeTrackCount(playlistId),
    ) { kept, rows, trackCount ->
        if (kept == null) return@combine PlaylistDownloadStatus.NONE
        val total = maxOf(trackCount, rows.size)
        val done = rows.count { it.state == DownloadEntity.STATE_DONE }
        val failed = rows.count { it.state == DownloadEntity.STATE_FAILED }
        val partial = rows.filter { it.state == DownloadEntity.STATE_DOWNLOADING && it.bytesTotal > 0 }
            .sumOf { it.bytesDone.toDouble() / it.bytesTotal }
        PlaylistDownloadStatus(
            kept = true,
            quality = AudioQuality.fromOrdinal(kept.quality),
            total = total,
            done = done,
            failed = failed,
            bytes = rows.filter { it.state == DownloadEntity.STATE_DONE }.sumOf { it.bytesDone },
            progress = if (total == 0) 0f else ((done + failed + partial) / total).toFloat().coerceIn(0f, 1f),
        )
    }

    /** Library tracks whose audio is on the device. */
    fun observeDownloaded(): Flow<Set<Long>> = dao.observeDoneIds().map { it.toSet() }

    fun observeStorage(): Flow<DownloadStorage> =
        combine(dao.observeDoneCount(), dao.observeBytesUsed(), dao.observeKeptPlaylists()) { songs, bytes, playlists ->
            DownloadStorage(songs, bytes, withContext(Dispatchers.IO) { directory.usableSpace }, playlists)
        }

    override suspend fun find(trackId: Long): OfflineTrack? {
        val row = dao.find(trackId)?.takeIf { it.state == DownloadEntity.STATE_DONE } ?: return null
        val file = File(directory, row.fileName ?: return null)
        return withContext(Dispatchers.IO) { file.takeIf { it.isFile && it.length() > 0 } }
            ?.let { OfflineTrack(it, row.videoId) }
    }

    /** Runs the queue in the background, on Wi-Fi only if the user asked so. */
    suspend fun schedule(replace: Boolean = false) {
        if (dao.pendingCount() == 0 && !replace) return
        val wifiOnly = preferences.preferences.first().downloadWifiOnly
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            DownloadWorker.WORK_NAME,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    /** Brings the [DownloadEntity] rows (and files) in line with what kept playlists hold. */
    private suspend fun reconcile(wanted: List<WantedDownloadRow>) = reconcileLock.withLock {
        val wantedQuality = wanted.associate { it.trackId to it.quality }
        val existing = dao.all()
        val known = existing.mapTo(HashSet()) { it.trackId }
        val now = System.currentTimeMillis()
        val added = wanted.filter { it.trackId !in known }.mapIndexed { i, row ->
            DownloadEntity(trackId = row.trackId, state = DownloadEntity.STATE_QUEUED, quality = row.quality, createdAt = now + i)
        }
        if (added.isNotEmpty()) dao.insert(added)
        existing.forEach { row ->
            val quality = wantedQuality[row.trackId]
            if (quality != null && quality != row.quality && row.state != DownloadEntity.STATE_DONE) {
                dao.setQuality(row.trackId, quality)
            }
        }
        val unwanted = existing.filter { it.trackId !in wantedQuality }
        if (unwanted.isNotEmpty()) dao.delete(unwanted.map { it.trackId })
        deleteStrayFiles()
    }

    /** Files no row points at: removed songs, and partial files of songs no longer wanted. */
    private suspend fun deleteStrayFiles() = withContext(Dispatchers.IO) {
        val rows = dao.all()
        val finished = rows.mapNotNullTo(HashSet()) { it.fileName }
        val pending = rows.filter { it.state != DownloadEntity.STATE_DONE }.mapTo(HashSet()) { it.trackId.toString() }
        directory.listFiles()?.forEach { file ->
            val keep = file.name in finished ||
                (file.name.endsWith(PART_SUFFIX) && file.name.substringBefore('.') in pending)
            if (!keep && !file.delete()) Log.w(TAG, "could not delete ${file.name}")
        }
    }

    companion object {
        const val PART_SUFFIX = ".part"
        private const val TAG = "MuteifyDownloads"
    }
}
