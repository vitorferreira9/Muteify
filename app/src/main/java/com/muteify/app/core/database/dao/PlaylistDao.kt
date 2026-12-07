package com.muteify.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistTrackEntity
import kotlinx.coroutines.flow.Flow

private const val PLAYLIST_SUMMARY =
    "SELECT p.*, COUNT(pt.track_id) AS track_count, SUM(t.duration_ms) AS total_duration_ms " +
        "FROM playlists p LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id " +
        "LEFT JOIN tracks t ON t.id = pt.track_id"

@Dao
interface PlaylistDao {

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert
    suspend fun insertEntries(entries: List<PlaylistTrackEntity>)

    @Query("$PLAYLIST_SUMMARY GROUP BY p.id ORDER BY p.updated_at DESC LIMIT :limit")
    fun observeSummaries(limit: Int = Int.MAX_VALUE): Flow<List<PlaylistSummaryRow>>

    @Query("$PLAYLIST_SUMMARY WHERE p.id = :playlistId GROUP BY p.id")
    fun observeSummary(playlistId: Long): Flow<PlaylistSummaryRow?>

    @Query("$PLAYLIST_SUMMARY WHERE p.name LIKE '%' || :query || '%' GROUP BY p.id ORDER BY p.name COLLATE NOCASE")
    fun search(query: String): Flow<List<PlaylistSummaryRow>>

    @Query(
        "SELECT t.*, pt.position, (f.track_id IS NOT NULL) AS is_favorite FROM playlist_tracks pt " +
            "JOIN tracks t ON t.id = pt.track_id LEFT JOIN favorites f ON f.track_id = t.id " +
            "WHERE pt.playlist_id = :playlistId ORDER BY pt.position",
    )
    fun observeTracks(playlistId: Long): Flow<List<PlaylistTrackRow>>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Query("SELECT id FROM playlists WHERE source_url = :url LIMIT 1")
    suspend fun idBySourceUrl(url: String): Long?

    /** Distinct covers of the playlist's tracks, in playlist order. */
    @Query(
        "SELECT t.artwork_uri FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id " +
            "WHERE pt.playlist_id = :playlistId AND t.artwork_uri IS NOT NULL " +
            "GROUP BY t.artwork_uri ORDER BY MIN(pt.position) LIMIT :limit",
    )
    suspend fun trackCovers(playlistId: Long, limit: Int): List<String>

    @Query("UPDATE playlists SET artwork_uri = :artworkUri WHERE id = :playlistId")
    suspend fun replaceArtwork(playlistId: Long, artworkUri: String?)

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun findById(playlistId: Long): PlaylistEntity?

    @Query("SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId ORDER BY position")
    suspend fun trackIds(playlistId: Long): List<Long>

    @Query("DELETE FROM playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun clearEntries(playlistId: Long)

    /** Keeps the current cover when the source sends none. The name is left alone: the user may have renamed it. */
    @Query("UPDATE playlists SET updated_at = :now WHERE id = :playlistId")
    suspend fun touch(playlistId: Long, now: Long)

    @Query("UPDATE playlists SET artwork_uri = :artworkUri WHERE id = :playlistId")
    suspend fun setArtwork(playlistId: Long, artworkUri: String)

    @Query("UPDATE playlists SET name = :name, updated_at = :now WHERE id = :playlistId")
    suspend fun rename(playlistId: Long, name: String, now: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun delete(playlistId: Long)
}
