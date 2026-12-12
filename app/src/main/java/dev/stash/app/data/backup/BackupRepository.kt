package dev.stash.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.stash.app.data.ImageStore
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.db.ItemDao
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.data.db.StashDatabase
import dev.stash.app.data.secret.SecretPayload
import dev.stash.app.data.secret.SecretVault
import dev.stash.app.reminder.ReminderScheduler
import dev.stash.app.domain.ItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A message that is safe to show the user as-is. */
class BackupException(message: String) : Exception(message)

enum class ImportMode { MERGE, REPLACE }

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: StashDatabase,
    private val dao: ItemDao,
    private val vault: SecretVault,
    private val scheduler: ReminderScheduler,
) {
    data class Summary(val items: Int, val boards: Int)

    /**
     * Writes an encrypted backup to [target]. If any secret cannot be unlocked, nothing is written:
     * silently dropping it would look like a good backup and be a bad one.
     */
    suspend fun export(target: Uri, password: CharArray): Summary = withContext(Dispatchers.IO) {
        val boards = dao.allBoards()
        val rows = dao.allItems()
        val items = ArrayList<BackupItem>(rows.size)
        val images = HashMap<String, ByteArray>()
        for (row in rows) {
            var content = row.content
            var note = row.note
            if (row.secret) {
                val payload: SecretPayload = row.cipher?.let { vault.open(it) }
                    ?: throw BackupException("Couldn't unlock a secret item on this device. No backup was written.")
                content = payload.content
                note = payload.note
            }
            row.imagePath?.let { name ->
                if (name !in images) ImageStore.file(context, name).takeIf { it.exists() }?.let { images[name] = it.readBytes() }
            }
            items.add(
                BackupItem(row.type, content, note, row.tags, row.language, row.imagePath,
                    row.boardId, row.archived, row.secret, row.createdAt, row.remindAt)
            )
        }
        val plain = BackupCodec.encode(
            BackupData(boards.map { BackupBoard(it.id, it.name) }, items, images)
        )
        val blob = BackupCrypto.encrypt(plain, password)
        val out = context.contentResolver.openOutputStream(target, "wt")
            ?: throw BackupException("Couldn't open the file for writing.")
        out.use { it.write(blob) }
        Summary(items = items.size, boards = boards.size)
    }

    /** Reads and validates a backup first; the library is only touched once everything has parsed. */
    suspend fun import(source: Uri, password: CharArray, mode: ImportMode): Summary = withContext(Dispatchers.IO) {
        val blob = context.contentResolver.openInputStream(source)?.use { it.readBytes() }
            ?: throw BackupException("Couldn't open the file.")
        val data = try {
            BackupCodec.decode(BackupCrypto.decrypt(blob, password))
        } catch (e: BackupCrypto.CryptoException) {
            throw BackupException(
                when (e.reason) {
                    BackupCrypto.Reason.NOT_A_BACKUP -> "This isn't a Stash backup file."
                    BackupCrypto.Reason.UNSUPPORTED_VERSION -> "This backup was made by a newer version of Stash."
                    BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED -> "Wrong password, or the file is damaged."
                }
            )
        } catch (e: Exception) {
            throw BackupException("The backup file is damaged.")
        }

        val validTypes = ItemType.entries.map { it.name }.toSet()
        if (data.items.any { it.type !in validTypes }) throw BackupException("The backup contains an unknown item type.")

        // Keystore work happens before the transaction: it can't be rolled back, so keep it out.
        val sealed: List<String?> = data.items.map { item ->
            if (item.secret) vault.seal(SecretPayload(item.content, item.note)) else null
        }

        // Images get fresh file names, so an import never overwrites an existing image.
        val newImageName = HashMap<String, String>()
        for ((oldName, bytes) in data.images) {
            val newName = "${UUID.randomUUID()}.jpg"
            ImageStore.file(context, newName).apply { parentFile?.mkdirs() }.writeBytes(bytes)
            newImageName[oldName] = newName
        }

        val reminders = ArrayList<Pair<Long, Long>>()
        db.withTransaction {
            if (mode == ImportMode.REPLACE) {
                dao.deleteAllItems()
                dao.deleteAllBoards()
            }
            val boardIds = HashMap<Long, Long>()
            for (b in data.boards) boardIds[b.id] = dao.insertBoard(BoardEntity(name = b.name))
            data.items.forEachIndexed { idx, item ->
                val boardId = item.boardId?.let { boardIds[it] }
                val entity = if (item.secret) {
                    ItemEntity(
                        type = ItemType.TEXT.name, content = "", tags = ItemRepository.SECRET_TAG,
                        boardId = boardId, archived = item.archived, secret = true,
                        cipher = sealed[idx], createdAt = item.createdAt,
                    )
                } else {
                    ItemEntity(
                        type = item.type, content = item.content, note = item.note, tags = item.tags,
                        language = item.language, imagePath = item.imagePath?.let { newImageName[it] },
                        boardId = boardId, archived = item.archived, createdAt = item.createdAt,
                    )
                }
                val newId = dao.insert(entity)
                item.remindAt?.let { reminders += newId to it }
            }
        }
        // Alarms only after the commit, so a failed import never leaves armed alarms for missing rows.
        val now = System.currentTimeMillis()
        reminders.forEach { (id, at) -> scheduler.schedule(id, maxOf(at, now + 5_000L)) }
        Summary(items = data.items.size, boards = data.boards.size)
    }
}
