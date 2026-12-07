package com.muteify.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.muteify.app.core.database.dao.PlaylistDao
import com.muteify.app.core.database.dao.ProviderSourceDao
import com.muteify.app.core.database.dao.TrackDao
import com.muteify.app.core.database.entity.AlbumEntity
import com.muteify.app.core.database.entity.ArtistEntity
import com.muteify.app.core.database.entity.FavoriteEntity
import com.muteify.app.core.database.entity.PlaybackHistoryEntity
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistTrackEntity
import com.muteify.app.core.database.entity.ProviderSourceEntity
import com.muteify.app.core.database.entity.TrackEntity

@Database(
    entities = [
        ArtistEntity::class,
        AlbumEntity::class,
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        FavoriteEntity::class,
        PlaybackHistoryEntity::class,
        ProviderSourceEntity::class,
    ],
    version = 2,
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
                .build()
    }
}
