package dev.stash.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.stash.app.data.db.ItemDao
import dev.stash.app.data.db.MIGRATION_1_2
import dev.stash.app.data.db.MIGRATION_2_3
import dev.stash.app.data.db.MIGRATION_3_4
import dev.stash.app.data.db.MIGRATION_4_5
import dev.stash.app.data.db.MIGRATION_5_6
import dev.stash.app.data.db.MIGRATION_6_7
import dev.stash.app.data.db.MIGRATION_7_8
import dev.stash.app.data.db.MIGRATION_8_9
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.stash.app.data.db.StashDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun db(@ApplicationContext c: Context): StashDatabase =
        Room.databaseBuilder(c, StashDatabase::class.java, "stash.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .addCallback(object : RoomDatabase.Callback() {
                // Zero out deleted/overwritten content so converted secrets leave no plaintext behind.
                override fun onOpen(db: SupportSQLiteDatabase) { db.query("PRAGMA secure_delete = ON").close() }
            })
            .build()

    @Provides fun dao(db: StashDatabase): ItemDao = db.itemDao()
}
