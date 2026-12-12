package dev.stash.app.data

import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.db.ItemDao
import dev.stash.app.reminder.ReminderScheduler
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.data.secret.SecretPayload
import dev.stash.app.data.secret.SecretVault
import dev.stash.app.domain.Classifier
import dev.stash.app.domain.ItemType
import dev.stash.app.domain.MarkdownExporter
import dev.stash.app.domain.SecretDetector
import dev.stash.app.domain.SortOrder
import dev.stash.app.domain.TagEditor
import dev.stash.app.domain.Tagger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ItemRepository @Inject constructor(
    private val dao: ItemDao,
    private val vault: SecretVault,
    private val scrubber: DbScrubber,
    private val scheduler: ReminderScheduler,
) {

    val boards: Flow<List<BoardEntity>> = dao.boards()
    val archived: Flow<List<ItemEntity>> = dao.archived()
    val trashed: Flow<List<ItemEntity>> = dao.trashed()

    /**
     * Classifies, tags and stores [raw] in one DB write. Returns the new row id.
     * Stored encrypted when [secret] is set or the text looks like a credential ([SecretDetector]);
     * in that case nothing derived from the text (type, tags, language) is stored in the clear.
     */
    suspend fun capture(raw: String, note: String = "", boardId: Long? = null, secret: Boolean = false): Long {
        val text = raw.trim()
        if (secret || SecretDetector.looksSensitive(text)) return captureSecret(text, note, boardId)
        val c = Classifier.classify(text)
        val tags = Tagger.tags(text, c)
        return dao.insert(
            ItemEntity(type = c.type.name, content = text, note = note,
                tags = tags.joinToString(" "), language = c.language, boardId = boardId)
        )
    }

    private suspend fun captureSecret(text: String, note: String, boardId: Long?): Long {
        val blob = seal(SecretPayload(text, note))
        return dao.insert(
            ItemEntity(type = ItemType.TEXT.name, content = "", tags = SECRET_TAG, boardId = boardId, secret = true, cipher = blob)
        )
    }

    /** Saves an image item instantly; its OCR text arrives later through [applyOcr]. */
    suspend fun captureImage(fileName: String, boardId: Long? = null): Long =
        dao.insert(ItemEntity(type = ItemType.IMAGE.name, content = "", tags = "image", imagePath = fileName, boardId = boardId))

    /** Stores recognized text (indexed by FTS via triggers) and derives tags from it. No-op for blank text. */
    suspend fun applyOcr(id: Long, text: String) {
        val t = text.trim()
        if (t.isNotEmpty()) dao.setOcr(id, t, Tagger.imageTags(t).joinToString(" "))
    }

    suspend fun imageNames(): List<String> = dao.imageNames()

    /** Notes on secret items are re-encrypted, never written in the clear. */
    suspend fun setNote(id: Long, note: String) {
        val item = dao.get(id)
        if (item?.secret == true) {
            val p = open(item) ?: return
            dao.setCipher(id, seal(p.copy(note = note)))
        } else dao.setNote(id, note)
    }

    fun observe(id: Long): Flow<ItemEntity?> = dao.observe(id)

    /** Tags of secret items are fixed ("secret"), so this is a no-op for them (the query also guards it). */
    suspend fun setTags(id: Long, input: String) =
        dao.setTags(id, TagEditor.normalize(input).joinToString(" "))

    suspend fun setBoard(id: Long, boardId: Long?) = dao.setBoard(id, boardId)
    suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)

    /** "Delete" moves the item to the trash (it can be restored for [TRASH_DAYS] days). Its reminder alarm is cancelled. */
    suspend fun delete(id: Long) {
        scheduler.cancel(id)
        dao.setDeletedAt(id, System.currentTimeMillis())
    }

    /** Brings an item back from the trash ("Undo" and the Trash screen). Its reminder is armed again. */
    suspend fun restore(item: ItemEntity) {
        if (dao.get(item.id) == null) dao.insert(item.copy(deletedAt = null)) else dao.setDeletedAt(item.id, null)
        item.remindAt?.let { scheduler.schedule(item.id, maxOf(it, System.currentTimeMillis() + 5_000L)) }
    }

    /** Removes one item for good. Its image file is cleaned up by the orphan sweep at the next app start. */
    suspend fun deleteForever(id: Long) {
        scheduler.cancel(id)
        dao.deleteById(id)
    }

    suspend fun emptyTrash() = dao.deleteAllTrashed()

    /** Removes items that have been in the trash for more than [TRASH_DAYS] days. */
    suspend fun purgeOldTrash() = dao.deleteTrashedBefore(System.currentTimeMillis() - TRASH_DAYS * 86_400_000L)

    // ---- reminders ----

    /** Stores the time, then arms the alarm. The database is written first, so a restart can always re-arm it. */
    suspend fun setReminder(id: Long, at: Long) {
        dao.setRemindAt(id, at)
        scheduler.schedule(id, at)
    }

    suspend fun clearReminder(id: Long) {
        dao.setRemindAt(id, null)
        scheduler.cancel(id)
    }

    suspend fun reminderTarget(id: Long): ItemEntity? = dao.get(id)

    /** After reboot or app update the alarms are gone. Overdue reminders fire a few seconds from now. */
    suspend fun rescheduleReminders() {
        val now = System.currentTimeMillis()
        dao.withReminders().forEach { r ->
            r.remindAt?.let { scheduler.schedule(r.id, maxOf(it, now + 5_000L)) }
        }
    }

    // ---- secrets ----

    /** Encrypts an existing item in place and wipes its plaintext from the index. Images are not supported. */
    suspend fun makeSecret(id: Long): Boolean {
        val item = dao.get(id) ?: return false
        if (item.secret || item.type == ItemType.IMAGE.name) return false
        val blob = seal(SecretPayload(item.content, item.note))
        dao.setSecretState(id, ItemType.TEXT.name, "", "", SECRET_TAG, null, true, blob)
        scrubber.scrub()
        return true
    }

    /** Decrypts a secret item back into a normal, searchable one (re-classified and re-tagged). */
    suspend fun removeSecret(id: Long): Boolean {
        val item = dao.get(id)?.takeIf { it.secret } ?: return false
        val p = open(item) ?: return false
        val c = Classifier.classify(p.content)
        dao.setSecretState(id, c.type.name, p.content, p.note, Tagger.tags(p.content, c).joinToString(" "), c.language, false, null)
        return true
    }

    /** Plain text of any item; null if a secret cannot be decrypted. Callers must have authenticated first. */
    suspend fun reveal(item: ItemEntity): SecretPayload? =
        if (item.secret) open(item) else SecretPayload(item.content, item.note)

    private suspend fun seal(p: SecretPayload): String = withContext(Dispatchers.Default) { vault.seal(p) }
    private suspend fun open(item: ItemEntity): SecretPayload? =
        item.cipher?.let { blob -> withContext(Dispatchers.Default) { vault.open(blob) } }

    /** [limit] caps one page; the Home list asks for more as the user scrolls (see HomeViewModel.loadMore). */
    fun search(
        query: String, type: String? = null, boardId: Long? = null, since: Long = 0L,
        limit: Int = PAGE_SIZE,
        sort: SortOrder = SortOrder.NEWEST,
    ): Flow<List<ItemEntity>> {
        val match = toFtsQuery(query) ?: return dao.filtered(type, boardId, since, limit, sort.code)
        return dao.search(match, type, boardId, since, limit, sort.code)
    }

    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun createBoard(name: String): Long = dao.insertBoard(BoardEntity(name = name.trim()))
    suspend fun renameBoard(id: Long, name: String) = dao.renameBoard(id, name.trim())

    /** Deletes the board only; its items stay in the stash, unassigned. */
    suspend fun deleteBoard(id: Long) {
        dao.clearBoard(id)
        dao.deleteBoard(id)
    }

    /** Markdown for a board. Secret items are never exported. */
    suspend fun exportBoard(id: Long): String? {
        val board = dao.board(id) ?: return null
        return MarkdownExporter.export(board.name, dao.itemsInBoard(id).filterNot { it.secret })
    }

    companion object {
        const val SECRET_TAG = "secret"
        const val PAGE_SIZE = 50
        const val TRASH_DAYS = 30L

        /**
         * Turns free user input into a safe FTS expression: each word becomes a quoted prefix term,
         * so "git comm" matches "git commit" and quotes/operators can't break the query.
         */
        fun toFtsQuery(input: String): String? {
            val terms = input.split(Regex("\\s+")).map { it.replace("\"", "").trim() }.filter { it.isNotEmpty() }
            if (terms.isEmpty()) return null
            return terms.joinToString(" ") { "\"$it\"*" }
        }
    }
}
