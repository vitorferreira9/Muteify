package com.muteify.app.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.muteify.app.core.database.entity.ProviderSourceEntity
import com.muteify.app.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

data class MatchProgressRow(
    val total: Int,
    val resolved: Int,
    val matched: Int,
)

data class TrackSourceRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val status: String,
)

@Dao
interface ProviderSourceDao {

    @Insert
    suspend fun insert(source: ProviderSourceEntity)

    @Query("DELETE FROM provider_sources WHERE track_id = :trackId AND provider = :provider")
    suspend fun clear(trackId: Long, provider: String)

    /** One result per track and provider: a new match replaces the old one. */
    @Transaction
    suspend fun replace(source: ProviderSourceEntity) {
        clear(source.trackId, source.provider)
        insert(source)
    }

    @Query("SELECT * FROM provider_sources WHERE track_id = :trackId AND provider = :provider LIMIT 1")
    suspend fun find(trackId: Long, provider: String): ProviderSourceEntity?

    /** Distinct tracks of a playlist that have no result yet for [provider]. */
    @Query(
        "SELECT t.* FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id " +
            "WHERE pt.playlist_id = :playlistId AND NOT EXISTS (SELECT 1 FROM provider_sources ps " +
            "WHERE ps.track_id = t.id AND ps.provider = :provider) GROUP BY t.id ORDER BY MIN(pt.position)",
    )
    suspend fun unresolvedTracks(playlistId: Long, provider: String): List<TrackEntity>

    @Query(
        "SELECT COUNT(DISTINCT pt.track_id) AS total, COUNT(DISTINCT ps.track_id) AS resolved, " +
            "COUNT(DISTINCT CASE WHEN ps.status = 'matched' THEN ps.track_id END) AS matched " +
            "FROM playlist_tracks pt LEFT JOIN provider_sources ps " +
            "ON ps.track_id = pt.track_id AND ps.provider = :provider WHERE pt.playlist_id = :playlistId",
    )
    fun observeProgress(playlistId: Long, provider: String): Flow<MatchProgressRow>

    @Query(
        "SELECT ps.track_id, ps.status FROM provider_sources ps JOIN playlist_tracks pt ON pt.track_id = ps.track_id " +
            "WHERE pt.playlist_id = :playlistId AND ps.provider = :provider",
    )
    fun observeStatuses(playlistId: Long, provider: String): Flow<List<TrackSourceRow>>

    /** The playlist's tracks found missing since [since]. */
    @Query(
        "SELECT t.* FROM provider_sources ps JOIN tracks t ON t.id = ps.track_id WHERE ps.provider = :provider " +
            "AND ps.status = 'not_found' AND ps.resolved_at >= :since " +
            "AND ps.track_id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId)",
    )
    suspend fun recentMisses(playlistId: Long, provider: String, since: Long): List<TrackEntity>

    /** Forgets the playlist's misses found before [before], so they are searched again. */
    @Query(
        "DELETE FROM provider_sources WHERE provider = :provider AND status = 'not_found' AND resolved_at < :before " +
            "AND track_id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId)",
    )
    suspend fun forgetMisses(playlistId: Long, provider: String, before: Long = Long.MAX_VALUE)
}
