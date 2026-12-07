package dev.novyra.music.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [TrackEntity::class], version = 2, exportSchema = true)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
}
