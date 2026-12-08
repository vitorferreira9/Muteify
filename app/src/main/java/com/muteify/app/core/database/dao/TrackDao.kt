package com.muteify.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.muteify.app.core.database.entity.AlbumEntity
import com.muteify.app.core.database.entity.ArtistEntity
import com.muteify.app.core.database.entity.FavoriteEntity
import com.muteify.app.core.database.entity.PlaybackHistoryEntity
import com.muteify.app.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

private const val TRACK_WITH_FAVORITE =
    "SELECT t.*, (f.track_id IS NOT NULL) AS is_favorite FROM tracks t " +
        "LEFT JOIN favorites f ON f.track_id = t.id"

@Dao
interface TrackDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Query("SELECT id FROM artists WHERE name_key = :nameKey")
    suspend fun artistIdByKey(nameKey: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("SELECT id FROM albums WHERE title_key = :titleKey AND artist_id IS :artistId")
    suspend fun albumIdByKey(titleKey: String, artistId: Long?): Long?

    @Insert
    suspend fun insertTrack(track: TrackEntity): Long

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun findById(id: Long): TrackEntity?

    @Query("SELECT id FROM tracks WHERE source_provider = :provider AND source_external_id = :externalId LIMIT 1")
    suspend fun trackIdBySource(provider: String, externalId: String): Long?

    /** Gives a cover to a track that had none; an existing cover is kept. */
    /** Source ids of [provider]'s tracks that already have a cover. */
    @Query("SELECT source_external_id FROM tracks WHERE source_provider = :provider AND source_external_id IS NOT NULL AND artwork_uri IS NOT NULL")
    suspend fun sourceIdsWithArtwork(provider: String): List<String>

    @Query("UPDATE tracks SET artwork_uri = :url WHERE id = :id AND artwork_uri IS NULL")
    suspend fun fillArtwork(id: Long, url: String)

    @Query("SELECT id FROM tracks WHERE title_key = :titleKey AND artist_key = :artistKey LIMIT 1")
    suspend fun trackIdByKeys(titleKey: String, artistKey: String): Long?

    @Query("$TRACK_WITH_FAVORITE ORDER BY t.added_at DESC, t.id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TrackRow>>

    @Query("$TRACK_WITH_FAVORITE WHERE f.track_id IS NOT NULL ORDER BY f.added_at DESC")
    fun observeFavorites(): Flow<List<TrackRow>>

    /** Matching tracks the user kept: favorited or in a playlist. */
    @Query(
        "$TRACK_WITH_FAVORITE WHERE (t.title_key LIKE '%' || :key || '%' OR t.artist_key LIKE '%' || :key || '%') " +
            "AND (f.track_id IS NOT NULL OR EXISTS (SELECT 1 FROM playlist_tracks pt WHERE pt.track_id = t.id)) " +
            "ORDER BY t.title COLLATE NOCASE LIMIT :limit",
    )
    fun searchSaved(key: String, limit: Int): Flow<List<TrackRow>>

    /**
     * Matching tracks that were only played (from search, a mix, a chart), not kept; the
     * latest played first.
     */
    @Query(
        "$TRACK_WITH_FAVORITE JOIN (SELECT track_id, MAX(played_at) AS last_played FROM playback_history " +
            "GROUP BY track_id) h ON h.track_id = t.id " +
            "WHERE (t.title_key LIKE '%' || :key || '%' OR t.artist_key LIKE '%' || :key || '%') " +
            "AND f.track_id IS NULL AND NOT EXISTS (SELECT 1 FROM playlist_tracks pt WHERE pt.track_id = t.id) " +
            "ORDER BY h.last_played DESC LIMIT :limit",
    )
    fun searchPlayed(key: String, limit: Int): Flow<List<TrackRow>>

    @Query("$TRACK_WITH_FAVORITE WHERE t.artist_id = :artistId ORDER BY t.title COLLATE NOCASE")
    fun observeByArtist(artistId: Long): Flow<List<TrackRow>>

    @Query("$TRACK_WITH_FAVORITE WHERE t.album_id = :albumId ORDER BY t.id")
    fun observeByAlbum(albumId: Long): Flow<List<TrackRow>>

    @Query(
        "SELECT a.id, a.name, COUNT(t.id) AS track_count FROM artists a " +
            "JOIN tracks t ON t.artist_id = a.id GROUP BY a.id ORDER BY a.name COLLATE NOCASE",
    )
    fun observeArtists(): Flow<List<ArtistSummaryRow>>

    @Query(
        "SELECT al.id, al.title, ar.name AS artist_name, COUNT(t.id) AS track_count, " +
            "MAX(t.artwork_uri) AS artwork_uri FROM albums al " +
            "LEFT JOIN artists ar ON ar.id = al.artist_id JOIN tracks t ON t.album_id = al.id " +
            "GROUP BY al.id ORDER BY al.title COLLATE NOCASE",
    )
    fun observeAlbums(): Flow<List<AlbumSummaryRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE track_id = :trackId")
    suspend fun removeFavorite(trackId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE track_id = :trackId)")
    suspend fun isFavorite(trackId: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE track_id = :trackId)")
    fun observeIsFavorite(trackId: Long): Flow<Boolean>

    @Insert
    suspend fun insertPlay(play: PlaybackHistoryEntity)

    /** Tracks by when they last played, most recent first; each track once. */
    @Query(
        "$TRACK_WITH_FAVORITE JOIN (SELECT track_id, MAX(played_at) AS last_played FROM playback_history " +
            "GROUP BY track_id) h ON h.track_id = t.id ORDER BY h.last_played DESC LIMIT :limit",
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<TrackRow>>

    /**
     * Artists for the Home mixes: most played since [since] first, then those with the most
     * songs in the library. Each comes with its most played song, the mix's seed and cover.
     */
    @Query(
        "SELECT a.id, a.name, " +
            "(SELECT COUNT(*) FROM playback_history h JOIN tracks ht ON ht.id = h.track_id " +
            "WHERE ht.artist_id = a.id AND h.played_at > :since) AS plays, " +
            "COUNT(t.id) AS track_count, " +
            "(SELECT st.id FROM tracks st WHERE st.artist_id = a.id ORDER BY " +
            "(SELECT COUNT(*) FROM playback_history sh WHERE sh.track_id = st.id) DESC, st.id LIMIT 1) AS seed_track_id, " +
            "(SELECT st.artwork_uri FROM tracks st WHERE st.artist_id = a.id AND st.artwork_uri IS NOT NULL ORDER BY " +
            "(SELECT COUNT(*) FROM playback_history sh WHERE sh.track_id = st.id) DESC, st.id LIMIT 1) AS artwork_uri " +
            "FROM artists a JOIN tracks t ON t.artist_id = a.id GROUP BY a.id " +
            "ORDER BY plays DESC, track_count DESC, a.name COLLATE NOCASE LIMIT :limit",
    )
    fun observeMixSeeds(since: Long, limit: Int): Flow<List<MixSeedRow>>
}
