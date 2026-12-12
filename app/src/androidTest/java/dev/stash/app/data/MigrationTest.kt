package dev.stash.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stash.app.data.db.MIGRATION_3_4
import dev.stash.app.data.db.MIGRATION_4_5
import dev.stash.app.data.db.MIGRATION_5_6
import dev.stash.app.data.db.MIGRATION_6_7
import dev.stash.app.data.db.StashDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Needs the exported schemas in app/schemas (Room writes them on the first build). Commit that folder
 * after the first successful CI build, or this test can't find versions 3 and 4.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), StashDatabase::class.java)

    @Test
    fun v3ToV4KeepsRowsAndAddsEmptyReminder() {
        helper.createDatabase(DB, 3).apply {
            execSQL("INSERT INTO items (type, content, note, tags, createdAt, archived, secret) VALUES ('TEXT','hello','','greet',1,0,0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 4, true, MIGRATION_3_4)
        db.query("SELECT content, remindAt FROM items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("hello", c.getString(0))
            assertTrue(c.isNull(1))
        }
        db.close()
    }

    @Test
    fun v4ToV5AddsChatTablesThatV7LaterDrops() {
        helper.createDatabase(DB, 4).close()
        val db = helper.runMigrationsAndValidate(DB, 5, true, MIGRATION_4_5)
        db.execSQL("INSERT INTO llm_chats (title, createdAt) VALUES ('t', 1)")
        db.execSQL("INSERT INTO llm_messages (chatId, role, content, createdAt) VALUES (1, 'user', 'hi', 1)")
        db.close()
    }

    @Test
    fun v5ToV6KeepsItemsUnpinned() {
        helper.createDatabase(DB, 5).apply {
            execSQL("INSERT INTO items (type, content, note, tags, createdAt, archived, secret) VALUES ('TEXT','keep','','',1,0,0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 6, true, MIGRATION_5_6)
        db.query("SELECT pinned FROM items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        db.close()
    }

    @Test
    fun v6ToV7DropsChatTablesAndKeepsItems() {
        helper.createDatabase(DB, 6).apply {
            execSQL("INSERT INTO items (type, content, note, tags, createdAt, archived, secret) VALUES ('TEXT','keep','','',1,0,0)")
            execSQL("INSERT INTO llm_chats (title, createdAt) VALUES ('t', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 7, true, MIGRATION_6_7)
        db.query("SELECT content FROM items").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("keep", c.getString(0))
        }
        db.query("SELECT name FROM sqlite_master WHERE name LIKE 'llm_%'").use { assertEquals(0, it.count) }
        db.close()
    }

    private companion object { const val DB = "migration-test" }
}
