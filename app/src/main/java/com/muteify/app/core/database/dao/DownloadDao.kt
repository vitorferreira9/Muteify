package com.muteify.app.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.muteify.app.core.database.entity.DownloadEntity
import com.muteify.app.core.database.entity.PlaylistDownloadEntity
import kotlinx.coroutines.flow.Flow

/** A track some kept playlist wants on the device, at the best quality any of them asked for. */
data class WantedDownloadRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val quality: Int,
)

/** A kept playlist and what its downloaded songs take on the device. */
data class KeptPlaylistRow(
    val id: Long,
    val name: String,
    val songs: Int,
    val bytes: Long,
)

@Dao
interface DownloadDao {

    // ---- Kept playlists ----

    @Upsert
    suspend fun keepPlaylist(entity: PlaylistDownloadEntity)

    @Query("DELETE FROM playlist_downloads WHERE playlist_id = :playlistId")
    suspend fun forgetPlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_downloads")
    suspend fun forgetAllPlaylists()

    @Query("SELECT * FROM playlist_downloads WHERE playlist_id = :playlistId")
    fun observeKept(playlistId: Long): Flow<PlaylistDownloadEntity?>

    @Query("SELECT playlist_id FROM playlist_downloads")
    fun observeKeptIds(): Flow<List<Long>>

    @Query(
        "SELECT p.id, p.name, COUNT(d.track_id) AS songs, COALESCE(SUM(d.bytes_done), 0) AS bytes " +
            "FROM playlist_downloads pd JOIN playlists p ON p.id = pd.playlist_id " +
            "LEFT JOIN (SELECT DISTINCT playlist_id, track_id FROM playlist_tracks) pt ON pt.playlist_id = p.id " +
            "LEFT JOIN downloads d ON d.track_id = pt.track_id AND d.state = '${DownloadEntity.STATE_DONE}' " +
            "GROUP BY p.id ORDER BY bytes DESC",
    )
    fun observeKeptPlaylists(): Flow<List<KeptPlaylistRow>>

    @Query(
        "SELECT pt.track_id, MAX(pd.quality) AS quality FROM playlist_tracks pt " +
            "JOIN playlist_downloads pd ON pd.playlist_id = pt.playlist_id GROUP BY pt.track_id",
    )
    fun observeWanted(): Flow<List<WantedDownloadRow>>

    // ---- Track files ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entities: List<DownloadEntity>)

    @Query("SELECT * FROM downloads")
    suspend fun all(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE track_id = :trackId")
    suspend fun find(trackId: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE track_id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId)")
    fun observeForPlaylist(playlistId: Long): Flow<List<DownloadEntity>>

    @Query("SELECT COUNT(DISTINCT track_id) FROM playlist_tracks WHERE playlist_id = :playlistId")
    fun observeTrackCount(playlistId: Long): Flow<Int>

    @Query("SELECT track_id FROM downloads WHERE state = '${DownloadEntity.STATE_DONE}'")
    fun observeDoneIds(): Flow<List<Long>>

    @Query("SELECT COALESCE(SUM(bytes_done), 0) FROM downloads WHERE state = '${DownloadEntity.STATE_DONE}'")
    fun observeBytesUsed(): Flow<Long>

    @Query("SELECT COUNT(*) FROM downloads WHERE state = '${DownloadEntity.STATE_DONE}'")
    fun observeDoneCount(): Flow<Int>

    /** Next song to fetch, oldest first; null when nothing is waiting. */
    @Query("SELECT * FROM downloads WHERE state = '${DownloadEntity.STATE_QUEUED}' ORDER BY created_at, track_id LIMIT 1")
    suspend fun nextQueued(): DownloadEntity?

    @Query("SELECT COUNT(*) FROM downloads WHERE state = '${DownloadEntity.STATE_QUEUED}' OR state = '${DownloadEntity.STATE_DOWNLOADING}'")
    suspend fun pendingCount(): Int

    /** Claims [trackId] for one download job, so parallel jobs never take the same song. */
    @Query(
        "UPDATE downloads SET state = '${DownloadEntity.STATE_DOWNLOADING}' " +
            "WHERE track_id = :trackId AND state = '${DownloadEntity.STATE_QUEUED}'",
    )
    suspend fun claim(trackId: Long): Int

    @Query("UPDATE downloads SET bytes_done = :done, bytes_total = :total WHERE track_id = :trackId")
    suspend fun progress(trackId: Long, done: Long, total: Long)

    @Query(
        "UPDATE downloads SET state = '${DownloadEntity.STATE_DONE}', video_id = :videoId, file_name = :fileName, " +
            "bytes_done = :bytes, bytes_total = :bytes, bitrate_kbps = :bitrateKbps, completed_at = :at WHERE track_id = :trackId",
    )
    suspend fun complete(trackId: Long, videoId: String, fileName: String, bytes: Long, bitrateKbps: Int, at: Long)

    @Query("UPDATE downloads SET state = :state, attempts = attempts + 1 WHERE track_id = :trackId")
    suspend fun fail(trackId: Long, state: String)

    @Query("UPDATE downloads SET quality = :quality WHERE track_id = :trackId AND state != '${DownloadEntity.STATE_DONE}'")
    suspend fun setQuality(trackId: Long, quality: Int)

    /** Songs a stopped job left half done go back to the queue; the partial file is resumed. */
    @Query("UPDATE downloads SET state = '${DownloadEntity.STATE_QUEUED}' WHERE state = '${DownloadEntity.STATE_DOWNLOADING}'")
    suspend fun requeueInterrupted()

    @Query(
        "UPDATE downloads SET state = '${DownloadEntity.STATE_QUEUED}', attempts = 0 WHERE state = '${DownloadEntity.STATE_FAILED}' " +
            "AND track_id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId)",
    )
    suspend fun retryFailed(playlistId: Long)

    @Query("DELETE FROM downloads WHERE track_id IN (:trackIds)")
    suspend fun delete(trackIds: List<Long>)
}
