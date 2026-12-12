package dev.stash.app.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupCryptoTest {
    private val plain = "stash backup payload ünïcödé 🔑".repeat(20).toByteArray(Charsets.UTF_8)
    private val pw = "correct horse".toCharArray()
    private val fast = 1_000 // real default is 600k; tests use less so the suite stays quick

    private fun reason(block: () -> Unit): BackupCrypto.Reason {
        try {
            block()
        } catch (e: BackupCrypto.CryptoException) {
            return e.reason
        }
        fail("Expected CryptoException")
        throw IllegalStateException()
    }

    @Test fun roundTripRestoresExactBytes() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        assertArrayEquals(plain, BackupCrypto.decrypt(blob, pw))
    }

    @Test fun roundTripWithDefaultIterations() {
        val blob = BackupCrypto.encrypt(plain, pw)
        assertArrayEquals(plain, BackupCrypto.decrypt(blob, pw))
    }

    @Test fun ciphertextDoesNotContainPlaintext() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        assertEquals(-1, String(blob, Charsets.ISO_8859_1).indexOf("stash backup payload"))
    }

    @Test fun samePlaintextEncryptsDifferentlyEachTime() {
        val a = BackupCrypto.encrypt(plain, pw, fast)
        val b = BackupCrypto.encrypt(plain, pw, fast)
        assertNotEquals(a.toList(), b.toList())
    }

    @Test fun wrongPasswordIsRejected() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        val r = reason { BackupCrypto.decrypt(blob, "wrong password".toCharArray()) }
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, r)
    }

    @Test fun flippedCiphertextByteIsRejected() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        blob[blob.size - 5] = (blob[blob.size - 5].toInt() xor 0x01).toByte()
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(blob, pw) })
    }

    @Test fun flippedAuthTagByteIsRejected() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 0x80).toByte()
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(blob, pw) })
    }

    @Test fun flippedSaltAndIvAreRejected() {
        val salt = BackupCrypto.encrypt(plain, pw, fast).also { it[20] = (it[20].toInt() xor 0x01).toByte() }
        val iv = BackupCrypto.encrypt(plain, pw, fast).also { it[35] = (it[35].toInt() xor 0x01).toByte() }
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(salt, pw) })
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(iv, pw) })
    }

    @Test fun changedIterationCountIsRejected() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        blob[11] = (blob[11].toInt() xor 0x01).toByte() // low byte of the iteration count
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(blob, pw) })
    }

    @Test fun truncatedFileIsRejected() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        assertEquals(BackupCrypto.Reason.WRONG_PASSWORD_OR_DAMAGED, reason { BackupCrypto.decrypt(blob.copyOf(blob.size - 1), pw) })
        assertEquals(BackupCrypto.Reason.NOT_A_BACKUP, reason { BackupCrypto.decrypt(blob.copyOf(10), pw) })
    }

    @Test fun foreignFileIsNotABackup() {
        assertEquals(BackupCrypto.Reason.NOT_A_BACKUP, reason { BackupCrypto.decrypt("hello, this is just text, nothing to see here".toByteArray(), pw) })
    }

    @Test fun unknownVersionIsReported() {
        val blob = BackupCrypto.encrypt(plain, pw, fast)
        blob[7] = 9
        assertEquals(BackupCrypto.Reason.UNSUPPORTED_VERSION, reason { BackupCrypto.decrypt(blob, pw) })
    }

    @Test fun emptyPasswordIsRefused() {
        try {
            BackupCrypto.encrypt(plain, CharArray(0), fast)
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }
}
