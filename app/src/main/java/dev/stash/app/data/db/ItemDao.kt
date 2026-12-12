package dev.stash.app.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Insert suspend fun insert(item: ItemEntity): Long
    @Update suspend fun update(item: ItemEntity)

    @Query("UPDATE items SET note = :note WHERE id = :id") suspend fun setNote(id: Long, note: String)
    @Query("UPDATE items SET archived = :archived WHERE id = :id") suspend fun setArchived(id: Long, archived: Boolean)
    @Query("UPDATE items SET boardId = :boardId WHERE id = :id") suspend fun setBoard(id: Long, boardId: Long?)
    @Query("UPDATE items SET content = :content, tags = :tags WHERE id = :id")
    suspend fun setOcr(id: Long, content: String, tags: String)
    @Query("SELECT * FROM items WHERE id = :id") suspend fun get(id: Long): ItemEntity?
    @Query("SELECT * FROM items WHERE id = :id") fun observe(id: Long): Flow<ItemEntity?>
    @Query("UPDATE items SET tags = :tags WHERE id = :id AND secret = 0") suspend fun setTags(id: Long, tags: String)
    @Query("UPDATE items SET cipher = :cipher WHERE id = :id") suspend fun setCipher(id: Long, cipher: String)

    /** Targeted update (not a whole-row write) so concurrent note/board edits are not lost. */
    @Query(
        """UPDATE items SET type = :type, content = :content, note = :note, tags = :tags,
           language = :language, secret = :secret, cipher = :cipher WHERE id = :id"""
    )
    suspend fun setSecretState(
        id: Long, type: String, content: String, note: String, tags: String,
        language: String?, secret: Boolean, cipher: String?,
    )

    @Query("SELECT imagePath FROM items WHERE imagePath IS NOT NULL") suspend fun imageNames(): List<String>
    @Query("DELETE FROM items WHERE id = :id") suspend fun deleteById(id: Long)

    // ---- trash ----
    @Query("UPDATE items SET deletedAt = :at WHERE id = :id") suspend fun setDeletedAt(id: Long, at: Long?)
    @Query("SELECT * FROM items WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC") fun trashed(): Flow<List<ItemEntity>>
    @Query("DELETE FROM items WHERE deletedAt IS NOT NULL") suspend fun deleteAllTrashed()
    @Query("DELETE FROM items WHERE deletedAt IS NOT NULL AND deletedAt < :before") suspend fun deleteTrashedBefore(before: Long)

    @Query("SELECT * FROM items WHERE archived = 1 AND deletedAt IS NULL ORDER BY createdAt DESC")
    fun archived(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE archived = 0 AND deletedAt IS NULL ORDER BY createdAt DESC LIMIT 100")
    fun recent(): Flow<List<ItemEntity>>

    /** Browse without a text query, using the same filters as [search]. */
    @Query(
        """SELECT * FROM items WHERE archived = 0 AND deletedAt IS NULL
           AND (:type IS NULL OR type = :type)
           AND (:boardId IS NULL OR boardId = :boardId)
           AND createdAt >= :since
           ORDER BY pinned DESC, CASE WHEN :sort = 1 THEN createdAt END ASC,
                    CASE WHEN :sort = 2 THEN LOWER(content) END ASC, createdAt DESC
           LIMIT :limit"""
    )
    fun filtered(type: String?, boardId: Long?, since: Long, limit: Int, sort: Int): Flow<List<ItemEntity>>

    /** [match] must be a sanitized FTS expression (see ItemRepository.toFtsQuery). */
    @Query(
        """SELECT items.* FROM items
           JOIN items_fts ON items.id = items_fts.rowid
           WHERE items_fts MATCH :match AND items.archived = 0 AND items.deletedAt IS NULL
             AND (:type IS NULL OR items.type = :type)
             AND (:boardId IS NULL OR items.boardId = :boardId)
             AND items.createdAt >= :since
           ORDER BY items.pinned DESC, CASE WHEN :sort = 1 THEN items.createdAt END ASC,
                    CASE WHEN :sort = 2 THEN LOWER(items.content) END ASC, items.createdAt DESC
           LIMIT :limit"""
    )
    fun search(match: String, type: String?, boardId: Long?, since: Long, limit: Int, sort: Int): Flow<List<ItemEntity>>

    @Query("UPDATE items SET pinned = :pinned WHERE id = :id") suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("SELECT * FROM items WHERE boardId = :boardId AND archived = 0 AND deletedAt IS NULL ORDER BY createdAt")
    suspend fun itemsInBoard(boardId: Long): List<ItemEntity>

    // Whole-library reads and wipes, used by backup export and "replace" import.
    // Items in the trash are not part of a backup.
    @Query("SELECT * FROM items WHERE deletedAt IS NULL ORDER BY id") suspend fun allItems(): List<ItemEntity>
    @Query("SELECT * FROM boards ORDER BY id") suspend fun allBoards(): List<BoardEntity>
    @Query("DELETE FROM items") suspend fun deleteAllItems()
    @Query("DELETE FROM boards") suspend fun deleteAllBoards()

    @Query("UPDATE items SET remindAt = :at WHERE id = :id") suspend fun setRemindAt(id: Long, at: Long?)
    @Query("SELECT * FROM items WHERE remindAt IS NOT NULL AND deletedAt IS NULL") suspend fun withReminders(): List<ItemEntity>

    @Insert suspend fun insertBoard(board: BoardEntity): Long
    @Query("SELECT * FROM boards ORDER BY name COLLATE NOCASE") fun boards(): Flow<List<BoardEntity>>
    @Query("SELECT * FROM boards WHERE id = :id") suspend fun board(id: Long): BoardEntity?
    @Query("UPDATE boards SET name = :name WHERE id = :id") suspend fun renameBoard(id: Long, name: String)
    @Query("UPDATE items SET boardId = NULL WHERE boardId = :id") suspend fun clearBoard(id: Long)
    @Query("DELETE FROM boards WHERE id = :id") suspend fun deleteBoard(id: Long)
}
