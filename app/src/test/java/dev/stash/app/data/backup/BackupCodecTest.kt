package dev.stash.app.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {
    private val sample = BackupData(
        boards = listOf(BackupBoard(3, "Работа ✓"), BackupBoard(7, "Empty")),
        items = listOf(
            BackupItem("TEXT", "plain ünïcödé", "a note", "tag1 tag2", null, null, 3, false, false, 1_700_000_000_000),
            BackupItem("IMAGE", "ocr text", "", "image", null, "a.jpg", null, true, false, 1_700_000_000_500, 1_800_000_000_000L),
            BackupItem("TEXT", "ssh-key: secret", "my note", "secret", null, null, null, false, true, 42L),
        ),
        images = mapOf("a.jpg" to byteArrayOf(1, 2, 3, 0, -1, 127)),
    )

    /** ByteArray uses identity equality, so images are compared by content. */
    private fun assertSameData(expected: BackupData, actual: BackupData) {
        assertEquals(expected.boards, actual.boards)
        assertEquals(expected.items, actual.items)
        assertEquals(expected.images.keys, actual.images.keys)
        for ((name, bytes) in expected.images) assertArrayEquals(bytes, actual.images[name])
    }

    @Test fun roundTripPreservesEverything() {
        assertSameData(sample, BackupCodec.decode(BackupCodec.encode(sample)))
    }

    @Test fun reminderSurvivesRoundTrip() {
        val back = BackupCodec.decode(BackupCodec.encode(sample))
        assertEquals(1_800_000_000_000L, back.items[1].remindAt)
        assertEquals(null, back.items[0].remindAt)
    }

    @Test fun emptyLibraryRoundTrips() {
        val empty = BackupData(emptyList(), emptyList(), emptyMap())
        assertSameData(empty, BackupCodec.decode(BackupCodec.encode(empty)))
    }

    @Test fun nullableFieldsStayNull() {
        val item = sample.items[0]
        val back = BackupCodec.decode(BackupCodec.encode(sample)).items[0]
        assertNull(back.language)
        assertNull(back.imagePath)
        assertEquals(item.boardId, back.boardId)
    }

    @Test fun truncatedPayloadIsRejected() {
        val bytes = BackupCodec.encode(sample)
        assertThrows(Exception::class.java) { BackupCodec.decode(bytes.copyOf(bytes.size - 3)) }
    }

    @Test fun trailingGarbageIsRejected() {
        val bytes = BackupCodec.encode(sample) + byteArrayOf(0)
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(bytes) }
    }

    @Test fun badMagicIsRejected() {
        val bytes = BackupCodec.encode(sample).also { it[0] = 'X'.code.toByte() }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(bytes) }
    }
}
