package com.muteify.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.muteify.app.core.database.dao.DownloadDao
import com.muteify.app.core.database.dao.PlaylistDao
import com.muteify.app.core.database.dao.ProviderSourceDao
import com.muteify.app.core.database.dao.TrackDao
import com.muteify.app.core.database.entity.AlbumEntity
import com.muteify.app.core.database.entity.ArtistEntity
import com.muteify.app.core.database.entity.DownloadEntity
import com.muteify.app.core.database.entity.FavoriteEntity
import com.muteify.app.core.database.entity.PlaybackHistoryEntity
import com.muteify.app.core.database.entity.PlaylistDownloadEntity
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistFolderEntity
import com.muteify.app.core.database.entity.PlaylistTrackEntity
import com.muteify.app.core.database.entity.ProviderSourceEntity
import com.muteify.app.core.database.entity.TrackEntity

@Database(
    entities = [
        ArtistEntity::class,
        AlbumEntity::class,
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistFolderEntity::class,
        PlaylistTrackEntity::class,
        FavoriteEntity::class,
        PlaybackHistoryEntity::class,
        ProviderSourceEntity::class,
        PlaylistDownloadEntity::class,
        DownloadEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class MuteifyDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun providerSourceDao(): ProviderSourceDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        fun create(context: Context): MuteifyDatabase =
            Room.databaseBuilder(context, MuteifyDatabase::class.java, "muteify.db")
                // Version 1 was a pre-release build (manual paste import) that never shipped.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}

/** Pinned playlists, playlist folders, and the source of each play. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN pinned_at INTEGER")
        db.execSQL("ALTER TABLE playlists ADD COLUMN folder_id INTEGER")
        db.execSQL("ALTER TABLE playback_history ADD COLUMN source TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS playlist_folders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, pinned_at INTEGER, created_at INTEGER NOT NULL)",
        )
    }
}

/** Offline playlists and the downloaded audio of their songs. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS playlist_downloads (playlist_id INTEGER NOT NULL, quality INTEGER NOT NULL, " +
                "created_at INTEGER NOT NULL, PRIMARY KEY(playlist_id), " +
                "FOREIGN KEY(playlist_id) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS downloads (track_id INTEGER NOT NULL, state TEXT NOT NULL, quality INTEGER NOT NULL, " +
                "video_id TEXT, file_name TEXT, bytes_total INTEGER NOT NULL, bytes_done INTEGER NOT NULL, " +
                "bitrate_kbps INTEGER NOT NULL, attempts INTEGER NOT NULL, created_at INTEGER NOT NULL, completed_at INTEGER, " +
                "PRIMARY KEY(track_id), FOREIGN KEY(track_id) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_downloads_state ON downloads (state)")
    }
}

/** Songs the user adds to an imported playlist, kept in place when it resyncs. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlist_tracks ADD COLUMN user_added INTEGER NOT NULL DEFAULT 0")
    }
}

/** A playlist's cover chosen by the user. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN own_cover TEXT")
    }
}
