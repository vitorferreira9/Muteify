package com.muteify.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistFolderEntity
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
        "SELECT t.*, pt.position, pt.user_added, (f.track_id IS NOT NULL) AS is_favorite FROM playlist_tracks pt " +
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

    @Query("UPDATE playlists SET own_cover = :cover WHERE id = :playlistId")
    suspend fun setOwnCover(playlistId: Long, cover: String?)

    @Query("SELECT own_cover FROM playlists WHERE own_cover IS NOT NULL")
    suspend fun ownCovers(): List<String>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun findById(playlistId: Long): PlaylistEntity?

    @Query("SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId ORDER BY position")
    suspend fun trackIds(playlistId: Long): List<Long>

    @Query("SELECT * FROM playlist_tracks WHERE playlist_id = :playlistId ORDER BY position")
    suspend fun entries(playlistId: Long): List<PlaylistTrackEntity>

    @Query("DELETE FROM playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun clearEntries(playlistId: Long)

    /** Keeps the current cover when the source sends none. The name is left alone: the user may have renamed it. */
    @Query("UPDATE playlists SET updated_at = :now WHERE id = :playlistId")
    suspend fun touch(playlistId: Long, now: Long)

    @Query("UPDATE playlists SET artwork_uri = :artworkUri WHERE id = :playlistId")
    suspend fun setArtwork(playlistId: Long, artworkUri: String)

    @Query("UPDATE playlists SET description = :description, updated_at = :now WHERE id = :playlistId")
    suspend fun setDescription(playlistId: Long, description: String?, now: Long)

    @Query("UPDATE playlists SET name = :name, updated_at = :now WHERE id = :playlistId")
    suspend fun rename(playlistId: Long, name: String, now: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun delete(playlistId: Long)

    /** Playlists whose queues were played most since [since], most played first ("playlist:<id>" sources). */
    @Query(
        "SELECT CAST(substr(source, 10) AS INTEGER) FROM playback_history " +
            "WHERE source LIKE 'playlist:%' AND played_at >= :since " +
            "GROUP BY source ORDER BY COUNT(*) DESC, MAX(played_at) DESC LIMIT :limit",
    )
    fun observeMostPlayedIds(since: Long, limit: Int): Flow<List<Long>>

    @Query("UPDATE playlists SET pinned_at = :pinnedAt WHERE id = :playlistId")
    suspend fun setPinned(playlistId: Long, pinnedAt: Long?)

    @Query("UPDATE playlists SET folder_id = :folderId WHERE id = :playlistId")
    suspend fun moveToFolder(playlistId: Long, folderId: Long?)

    @Insert
    suspend fun insertFolder(folder: PlaylistFolderEntity): Long

    @Query(
        "SELECT f.*, (SELECT COUNT(*) FROM playlists p WHERE p.folder_id = f.id) AS playlist_count " +
            "FROM playlist_folders f ORDER BY f.created_at DESC",
    )
    fun observeFolders(): Flow<List<FolderRow>>

    @Query("UPDATE playlist_folders SET name = :name WHERE id = :folderId")
    suspend fun renameFolder(folderId: Long, name: String)

    @Query("UPDATE playlist_folders SET pinned_at = :pinnedAt WHERE id = :folderId")
    suspend fun setFolderPinned(folderId: Long, pinnedAt: Long?)

    @Query("UPDATE playlists SET folder_id = NULL WHERE folder_id = :folderId")
    suspend fun emptyFolder(folderId: Long)

    @Query("DELETE FROM playlist_folders WHERE id = :folderId")
    suspend fun deleteFolderRow(folderId: Long)

    /** Deletes the folder; its playlists go back to the top level. */
    @Transaction
    suspend fun deleteFolder(folderId: Long) {
        emptyFolder(folderId)
        deleteFolderRow(folderId)
    }
}
