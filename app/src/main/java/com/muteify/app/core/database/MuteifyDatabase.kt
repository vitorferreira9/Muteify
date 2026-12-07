package com.muteify.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.muteify.app.core.database.dao.PlaylistDao
import com.muteify.app.core.database.dao.ProviderSourceDao
import com.muteify.app.core.database.dao.TrackDao
import com.muteify.app.core.database.entity.AlbumEntity
import com.muteify.app.core.database.entity.ArtistEntity
import com.muteify.app.core.database.entity.FavoriteEntity
import com.muteify.app.core.database.entity.PlaybackHistoryEntity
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
    ],
    version = 3,
    exportSchema = true,
)
abstract class MuteifyDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun providerSourceDao(): ProviderSourceDao

    companion object {
        fun create(context: Context): MuteifyDatabase =
            Room.databaseBuilder(context, MuteifyDatabase::class.java, "muteify.db")
                // Version 1 was a pre-release build (manual paste import) that never shipped.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
                .addMigrations(MIGRATION_2_3)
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
