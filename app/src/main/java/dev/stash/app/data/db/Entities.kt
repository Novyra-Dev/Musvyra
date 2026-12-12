package dev.stash.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/** A saved item. [tags] is a space-separated list so FTS can index it directly. */
@Entity(
    tableName = "items",
    indices = [
        Index("createdAt"), Index("type"), Index("boardId"),
        Index(value = ["archived", "deletedAt", "createdAt"], name = "index_items_visibility"),
    ],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val content: String,
    val note: String = "",
    val tags: String = "",
    val language: String? = null,
    /** File name inside the app-private images dir (IMAGE items only). [content] then holds the OCR text. */
    val imagePath: String? = null,
    val boardId: Long? = null,
    val archived: Boolean = false,
    /** Secret items keep [content]/[note] empty and tags = "secret"; the real text lives encrypted in [cipher]. */
    val secret: Boolean = false,
    val cipher: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** When to remind the user (epoch ms), or null. Alarms live in AlarmManager; this is the source of truth. */
    val remindAt: Long? = null,
    /** Pinned items stay at the top of the Home list. Column default matches the v5 -> v6 migration. */
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    /** When the item was moved to the trash (epoch ms), or null if it is not in the trash. */
    val deletedAt: Long? = null,
)

/** FTS4 shadow table kept in sync with [ItemEntity] by Room-generated triggers. */
@Fts4(contentEntity = ItemEntity::class)
@Entity(tableName = "items_fts")
data class ItemFts(val content: String, val note: String, val tags: String)

@Entity(tableName = "boards")
data class BoardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)
