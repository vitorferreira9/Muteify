package com.muteify.app.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.TrackEntity

data class PlaylistSummaryRow(
    @Embedded val playlist: PlaylistEntity,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "total_duration_ms") val totalDurationMs: Long?,
)

data class TrackRow(
    @Embedded val track: TrackEntity,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
)

data class PlaylistTrackRow(
    @Embedded val track: TrackEntity,
    val position: Int,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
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
