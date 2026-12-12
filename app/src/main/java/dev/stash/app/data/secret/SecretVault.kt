package dev.stash.app.data.secret

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

/** What is sealed inside a secret item: the content and the user's note. */
data class SecretPayload(val content: String, val note: String)

/**
 * AES-256-GCM sealing of [SecretPayload]s. The key comes from [keyProvider] (the Android Keystore in the app,
 * a plain software key in tests). Blob layout (Base64): version(1) | iv(12) | ciphertext+tag.
 * The item purpose is bound as AAD, so blobs can't be swapped in from another context.
 */
class SecretVault(private val keyProvider: () -> SecretKey) {

    fun seal(payload: SecretPayload): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        cipher.updateAAD(AAD)
        val ct = cipher.doFinal(encode(payload))
        val iv = cipher.iv
        require(iv.size == IV_BYTES) { "Unexpected IV length ${iv.size}" }
        return Base64.getEncoder().encodeToString(byteArrayOf(VERSION) + iv + ct)
    }

    /** Returns null for a wrong key, tampered data or garbage; never throws. */
    fun open(blob: String): SecretPayload? = runCatching {
        val raw = Base64.getDecoder().decode(blob)
        require(raw.size > 1 + IV_BYTES && raw[0] == VERSION)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, raw, 1, IV_BYTES))
        cipher.updateAAD(AAD)
        decode(cipher.doFinal(raw, 1 + IV_BYTES, raw.size - 1 - IV_BYTES))
    }.getOrNull()

    private fun encode(p: SecretPayload): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            for (s in listOf(p.content, p.note)) {
                val b = s.toByteArray(Charsets.UTF_8)
                d.writeInt(b.size); d.write(b)
            }
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): SecretPayload =
        DataInputStream(ByteArrayInputStream(bytes)).use { d ->
            fun field(): String {
                val n = d.readInt()
                require(n in 0..bytes.size)
                return ByteArray(n).also { d.readFully(it) }.toString(Charsets.UTF_8)
            }
            val content = field()
            SecretPayload(content, field())
        }

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val VERSION: Byte = 1
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        val AAD = "stash-secret-v1".toByteArray(Charsets.UTF_8)
    }
}

/**
 * The app's non-exportable, hardware-backed (where available) AES key. It is not user-auth-bound on purpose:
 * binding it to biometrics would destroy every secret when the user enrolls a new fingerprint. The biometric
 * prompt gates the UI instead (see ui/secret/BiometricGate).
 */
object KeystoreKey {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "stash_secret_v1"

    @Synchronized
    fun get(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }
}
