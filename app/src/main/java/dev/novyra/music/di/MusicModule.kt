package dev.novyra.music.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.novyra.music.data.MusicDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MusicModule {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN dateAddedSeconds INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Provides fun trackDao(database: MusicDatabase) = database.trackDao()
    @Provides @Singleton fun database(@ApplicationContext context: Context): MusicDatabase =
        Room.databaseBuilder(context, MusicDatabase::class.java, "novyra_music.db")
            .addMigrations(MIGRATION_1_2)
            .build()
}
