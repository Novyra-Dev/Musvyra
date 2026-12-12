package dev.stash.app.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

data class BackupBoard(val id: Long, val name: String)

/**
 * One item in a backup. For secret items [content] and [note] hold the decrypted payload; that is safe
 * because the whole backup is encrypted with the backup password before it is written.
 */
data class BackupItem(
    val type: String,
    val content: String,
    val note: String,
    val tags: String,
    val language: String?,
    val imagePath: String?,
    val boardId: Long?,
    val archived: Boolean,
    val secret: Boolean,
    val createdAt: Long,
    /** Pending reminder (epoch ms), so a restored item keeps its reminder. */
    val remindAt: Long? = null,
)

data class BackupData(
    val boards: List<BackupBoard>,
    val items: List<BackupItem>,
    /** Image file name (as referenced by [BackupItem.imagePath]) to JPEG bytes. */
    val images: Map<String, ByteArray>,
)

/** Binary plaintext format, encrypted by [BackupCrypto]. Versioned so a future change is detectable. */
object BackupCodec {
    private val MAGIC = "STASHDAT".toByteArray(Charsets.US_ASCII)
    const val FORMAT = 1
    private const val MAX_COUNT = 1_000_000

    fun encode(data: BackupData): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.write(MAGIC)
            d.writeInt(FORMAT)
            d.writeInt(data.boards.size)
            for (b in data.boards) {
                d.writeLong(b.id)
                d.writeStr(b.name)
            }
            d.writeInt(data.items.size)
            for (i in data.items) {
                d.writeStr(i.type)
                d.writeStr(i.content)
                d.writeStr(i.note)
                d.writeStr(i.tags)
                d.writeNullableStr(i.language)
                d.writeNullableStr(i.imagePath)
                val boardId = i.boardId
                d.writeBoolean(boardId != null)
                if (boardId != null) d.writeLong(boardId)
                d.writeBoolean(i.archived)
                d.writeBoolean(i.secret)
                d.writeLong(i.createdAt)
                val remind = i.remindAt
                d.writeBoolean(remind != null)
                if (remind != null) d.writeLong(remind)
            }
            d.writeInt(data.images.size)
            for ((name, bytes) in data.images) {
                d.writeStr(name)
                d.writeInt(bytes.size)
                d.write(bytes)
            }
        }
        return out.toByteArray()
    }

    /** Throws if [bytes] is not a complete, well-formed payload. Lengths are checked before allocating. */
    fun decode(bytes: ByteArray): BackupData {
        val d = DataInputStream(ByteArrayInputStream(bytes))
        val limit = bytes.size
        fun str(): String {
            val n = d.readInt()
            require(n in 0..limit) { "Bad string length" }
            return ByteArray(n).also { d.readFully(it) }.toString(Charsets.UTF_8)
        }
        fun nStr(): String? = if (d.readBoolean()) str() else null
        fun nLong(): Long? = if (d.readBoolean()) d.readLong() else null
        fun count(): Int {
            val n = d.readInt()
            require(n in 0..MAX_COUNT) { "Bad count" }
            return n
        }

        val magic = ByteArray(MAGIC.size).also { d.readFully(it) }
        require(magic.contentEquals(MAGIC)) { "Not a Stash payload" }
        require(d.readInt() == FORMAT) { "Unsupported payload format" }

        val boards = List(count()) {
            val id = d.readLong()
            BackupBoard(id, str())
        }
        val items = List(count()) {
            val type = str()
            val content = str()
            val note = str()
            val tags = str()
            val language = nStr()
            val imagePath = nStr()
            val boardId = nLong()
            val archived = d.readBoolean()
            val secret = d.readBoolean()
            val createdAt = d.readLong()
            val remindAt = nLong()
            BackupItem(type, content, note, tags, language, imagePath, boardId, archived, secret, createdAt, remindAt)
        }
        val images = HashMap<String, ByteArray>()
        repeat(count()) {
            val name = str()
            val n = d.readInt()
            require(n in 0..limit) { "Bad image length" }
            images[name] = ByteArray(n).also { d.readFully(it) }
        }
        require(d.available() == 0) { "Trailing data" }
        return BackupData(boards, items, images)
    }

    private fun DataOutputStream.writeStr(s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        writeInt(b.size)
        write(b)
    }

    private fun DataOutputStream.writeNullableStr(s: String?) {
        writeBoolean(s != null)
        if (s != null) writeStr(s)
    }
}
