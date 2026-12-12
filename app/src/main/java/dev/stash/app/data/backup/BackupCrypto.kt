package dev.stash.app.data.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based AES-256-GCM for backup files. Key = PBKDF2-HMAC-SHA256(password, salt, iterations).
 *
 * Layout: MAGIC(7) | version(1) | iterations(4, big-endian) | salt(16) | iv(12) | ciphertext+tag.
 * The whole header is bound as AAD, so any changed header byte fails authentication, not just the body.
 */
object BackupCrypto {
    enum class Reason { NOT_A_BACKUP, UNSUPPORTED_VERSION, WRONG_PASSWORD_OR_DAMAGED }

    class CryptoException(val reason: Reason) : Exception(reason.name)

    const val ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 1_000
    private const val MAX_ITERATIONS = 10_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val VERSION: Byte = 1
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"
    private val MAGIC = "STASHBK".toByteArray(Charsets.US_ASCII)
    private val HEADER_BYTES = MAGIC.size + 1 + 4 + SALT_BYTES + IV_BYTES
    private val random = SecureRandom()

    /** Encrypts [plain] under [password]. A fresh salt and IV are used every time. */
    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        require(password.isNotEmpty()) { "Password must not be empty" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_BYTES)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    /** Returns the plaintext, or throws [CryptoException] with the reason. Never returns partial data. */
    fun decrypt(blob: ByteArray, password: CharArray): ByteArray {
        if (blob.size <= HEADER_BYTES || !blob.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            throw CryptoException(Reason.NOT_A_BACKUP)
        }
        if (blob[MAGIC.size] != VERSION) throw CryptoException(Reason.UNSUPPORTED_VERSION)
        val buf = ByteBuffer.wrap(blob, MAGIC.size + 1, blob.size - MAGIC.size - 1)
        val iterations = buf.getInt()
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw CryptoException(Reason.NOT_A_BACKUP)
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        val header = blob.copyOf(HEADER_BYTES)
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(blob, HEADER_BYTES, blob.size - HEADER_BYTES)
        } catch (e: GeneralSecurityException) {
            // Wrong password and tampered data look the same on purpose: GCM cannot tell them apart.
            throw CryptoException(Reason.WRONG_PASSWORD_OR_DAMAGED)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
