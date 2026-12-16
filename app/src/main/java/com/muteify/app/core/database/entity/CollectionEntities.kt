package com.muteify.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String? = null,
    @ColumnInfo(name = "artwork_uri") val artworkUri: String? = null,
    /** Provider id the playlist was imported from, see MusicProvider. */
    @ColumnInfo(name = "source_provider") val sourceProvider: String,
    @ColumnInfo(name = "source_url") val sourceUrl: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** When the user pinned it to the top of the library; null when not pinned. */
    @ColumnInfo(name = "pinned_at") val pinnedAt: Long? = null,
    /** [PlaylistFolderEntity] it sits in; null at the top level of the library. */
    @ColumnInfo(name = "folder_id") val folderId: Long? = null,
    /** The user's own image, shown in place of [artworkUri], which stays up to date under it. */
    @ColumnInfo(name = "own_cover") val ownCover: String? = null,
)

/** A folder of playlists in the library. Deleting it moves its playlists back to the top level. */
@Entity(tableName = "playlist_folders")
data class PlaylistFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "pinned_at") val pinnedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * Ordered membership. The key is (playlist, position) rather than (playlist, track) so the
 * same track can appear more than once, as imported playlists often do.
 */
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlist_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("track_id")],
)
data class PlaylistTrackEntity(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    val position: Int,
    @ColumnInfo(name = "track_id") val trackId: Long,
    /** Added in Muteify to an imported playlist: a resync keeps it where the user put it. */
    @ColumnInfo(name = "user_added", defaultValue = "0") val userAdded: Boolean = false,
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
    tableName = "playback_history",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("track_id"), Index("played_at")],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "played_at") val playedAt: Long,
    @ColumnInfo(name = "position_ms") val positionMs: Long,
    val completed: Boolean,
    /** Where the queue was started from ([com.muteify.app.core.playback.PlaybackSource]); feeds "most played playlists". */
    val source: String? = null,
)

/**
 * A playable source resolved for a track by a provider (local file, Audius, ...).
 * [playbackUri] may expire ([expiresAt]); the player resolves again when it does.
 */
@Entity(
    tableName = "provider_sources",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["track_id", "provider", "external_id"], unique = true)],
)
data class ProviderSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "track_id") val trackId: Long,
    val provider: String,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "playback_uri") val playbackUri: String?,
    @ColumnInfo(name = "match_score") val matchScore: Float,
    val status: String,
    @ColumnInfo(name = "resolved_at") val resolvedAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long?,
)
