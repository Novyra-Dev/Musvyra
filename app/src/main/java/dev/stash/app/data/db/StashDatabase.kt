package dev.stash.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ItemEntity::class, ItemFts::class, BoardEntity::class],
    version = 9, exportSchema = true,
)
abstract class StashDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
}

/** v1 -> v2: image items. FTS table is untouched (it only indexes content/note/tags). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN imagePath TEXT")
    }
}

/** v2 -> v3: secret items (encrypted blob + flag). Existing rows are plain. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN secret INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE items ADD COLUMN cipher TEXT")
    }
}

/** v3 -> v4: reminder time per item (nullable, so existing rows are simply "no reminder"). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN remindAt INTEGER")
    }
}

/** v4 -> v5: (historical) chat tables, removed again in v7. Kept so old installs can still upgrade step by step. Column types and constraints match what Room generates. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `llm_chats` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `llm_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `chatId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`chatId`) REFERENCES `llm_chats`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_llm_messages_chatId` ON `llm_messages` (`chatId`)")
    }
}

/** v5 -> v6: pinned items. Existing rows are unpinned. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
    }
}

/** v6 -> v7: the local-AI feature was removed, so its tables are dropped. Item data is untouched. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `llm_messages`")
        db.execSQL("DROP TABLE IF EXISTS `llm_chats`")
    }
}

/** v7 -> v8: trash. Items are moved to the trash first (deletedAt set) and removed for good later. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN deletedAt INTEGER")
    }
}

/** v8 -> v9: index for the main list (archived, deletedAt, createdAt). No data changes. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_visibility` ON `items` (`archived`, `deletedAt`, `createdAt`)")
    }
}
