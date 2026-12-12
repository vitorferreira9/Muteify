package com.muteify.app.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistFolderEntity
import com.muteify.app.core.database.entity.TrackEntity

data class PlaylistSummaryRow(
    @Embedded val playlist: PlaylistEntity,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "total_duration_ms") val totalDurationMs: Long?,
)

data class FolderRow(
    @Embedded val folder: PlaylistFolderEntity,
    @ColumnInfo(name = "playlist_count") val playlistCount: Int,
)

data class TrackRow(
    @Embedded val track: TrackEntity,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
)

data class PlaylistTrackRow(
    @Embedded val track: TrackEntity,
    val position: Int,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "user_added") val userAdded: Boolean,
)

data class ArtistSummaryRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "track_count") val trackCount: Int,
)

data class AlbumSummaryRow(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "artist_name") val artistName: String?,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "artwork_uri") val artworkUri: String? = null,
)

/** An artist to make a mix of: plays in the period, songs in the library, the song to start from. */
data class MixSeedRow(
    val id: Long,
    val name: String,
    val plays: Int,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "seed_track_id") val seedTrackId: Long,
    @ColumnInfo(name = "artwork_uri") val artworkUri: String?,
)
