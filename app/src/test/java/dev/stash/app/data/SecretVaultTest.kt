package dev.stash.app.data

import dev.stash.app.data.secret.SecretPayload
import dev.stash.app.data.secret.SecretSession
import dev.stash.app.data.secret.SecretVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecretVaultTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val key = newKey()
    private val vault = SecretVault { key }

    @Test fun roundTripKeepsContentAndNote() {
        val p = SecretPayload("ssh-key: ünïcödé 🔑\nline2", "my note")
        assertEquals(p, vault.open(vault.seal(p)))
    }

    @Test fun emptyFieldsRoundTrip() {
        val p = SecretPayload("", "")
        assertEquals(p, vault.open(vault.seal(p)))
    }

    @Test fun sealedBlobDoesNotContainPlaintext() {
        val blob = vault.seal(SecretPayload("hunter2-super-secret", "note"))
        assertFalse(blob.contains("hunter2"))
        val raw = String(Base64.getDecoder().decode(blob), Charsets.ISO_8859_1)
        assertFalse(raw.contains("hunter2"))
    }

    @Test fun sameInputGivesDifferentBlobs() {
        val p = SecretPayload("same", "same")
        assertNotEquals(vault.seal(p), vault.seal(p))
    }

    @Test fun wrongKeyFails() {
        val blob = vault.seal(SecretPayload("x", "y"))
        assertNull(SecretVault { newKey() }.open(blob))
    }

    @Test fun tamperedBlobFails() {
        val raw = Base64.getDecoder().decode(vault.seal(SecretPayload("x", "y")))
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte()
        assertNull(vault.open(Base64.getEncoder().encodeToString(raw)))
    }

    @Test fun garbageFailsWithoutThrowing() {
        assertNull(vault.open(""))
        assertNull(vault.open("not base64 !!"))
        assertNull(vault.open(Base64.getEncoder().encodeToString(ByteArray(5))))
    }

    @Test fun sessionWindowExpires() {
        val s = SecretSession()
        assertFalse(s.isUnlocked())
        s.unlock(now = 1_000L)
        assertTrue(s.isUnlocked(now = 1_000L + SecretSession.WINDOW_NANOS - 1))
        assertFalse(s.isUnlocked(now = 1_000L + SecretSession.WINDOW_NANOS + 1))
        s.unlock(now = 5L); s.lock()
        assertFalse(s.isUnlocked(now = 6L))
    }
}
