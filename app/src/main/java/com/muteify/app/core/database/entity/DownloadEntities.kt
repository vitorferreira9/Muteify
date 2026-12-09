package com.muteify.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A playlist the user keeps offline. Its songs are downloaded, songs added later are too,
 * and removing the mark deletes the files no other kept playlist needs.
 */
@Entity(
    tableName = "playlist_downloads",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaylistDownloadEntity(
    @PrimaryKey @ColumnInfo(name = "playlist_id") val playlistId: Long,
    /** [com.muteify.app.data.download.AudioQuality] ordinal. */
    val quality: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * The audio file of one library track, kept on the device. [fileName] is relative to the
 * downloads folder; it is set once the download is [DownloadEntity.STATE_DONE].
 */
@Entity(
    tableName = "downloads",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("state")],
)
data class DownloadEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    val state: String,
    val quality: Int,
    @ColumnInfo(name = "video_id") val videoId: String? = null,
    @ColumnInfo(name = "file_name") val fileName: String? = null,
    @ColumnInfo(name = "bytes_total") val bytesTotal: Long = 0,
    @ColumnInfo(name = "bytes_done") val bytesDone: Long = 0,
    @ColumnInfo(name = "bitrate_kbps") val bitrateKbps: Int = 0,
    /** Failed tries; a song is given up on after a few. */
    val attempts: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
) {
    companion object {
        const val STATE_QUEUED = "queued"
        const val STATE_DOWNLOADING = "downloading"
        const val STATE_DONE = "done"
        /** YouTube Music has no match, or every try failed; retried when asked again. */
        const val STATE_FAILED = "failed"
    }
}
