package com.tavro.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts secret strings (OAuth/session tokens) at rest.
 *
 * Contract:
 *  - [encrypt] returns a self-describing blob (`v1.<iv_b64url>.<ct_b64url>`)
 *    or `null` on failure. A `null` MUST be treated as "do not persist" —
 *    callers never fall back to writing plaintext.
 *  - [decrypt] returns the original string, `null` when the blob is corrupt or
 *    the key is unavailable. Values that do not carry the `v1.` prefix are
 *    legacy pre-encryption plaintext: they are returned unchanged so existing
 *    sessions keep working and are passively re-encrypted on the next write.
 *  - Implementations must never log the input or the output.
 */
interface TokenCipher {
    fun encrypt(plaintext: String): String?
    fun decrypt(stored: String): String?
}

/**
 * Wire format helpers for [TokenCipher] blobs. Pure JVM logic so the exact
 * on-disk format is unit-testable without Android Keystore.
 */
internal object TokenBlob {
    const val PREFIX = "v1."
    const val IV_BYTES = 12

    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun encode(iv: ByteArray, ciphertext: ByteArray): String =
        PREFIX + encoder.encodeToString(iv) + "." + encoder.encodeToString(ciphertext)

    /** Returns `iv || ciphertext`, or `null` when [blob] is malformed. */
    fun decode(blob: String): ByteArray? {
        if (!blob.startsWith(PREFIX)) return null
        val parts = blob.split('.')
        if (parts.size != 3) return null
        return try {
            val iv = decoder.decode(parts[1])
            val ciphertext = decoder.decode(parts[2])
            if (iv.size != IV_BYTES || ciphertext.isEmpty()) return null
            iv + ciphertext
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun isLegacyPlaintext(stored: String): Boolean = !stored.startsWith(PREFIX)
}

/**
 * Raw AES-256-GCM byte engine. The production implementation is backed by
 * the Android Keystore; tests inject a plain-JVM implementation so the full
 * format + crypto path runs without Keystore support (Robolectric).
 * `seal` returns `iv(12) || ciphertext`; `open` consumes the same layout.
 */
interface AesGcmEngine {
    fun seal(plaintext: ByteArray): ByteArray?
    fun open(ivAndCiphertext: ByteArray): ByteArray?
}

/**
 * [TokenCipher] backed by AES-256-GCM through [AesGcmEngine]
 * (Android Keystore by default — keys never leave secure hardware).
 *
 * Failure behavior is deliberate and safe:
 *  - key/keystore unavailable -> [encrypt] returns `null` (nothing is
 *    written; the previous value stays untouched),
 *  - corrupt blob or unavailable key -> [decrypt] returns `null` (the caller
 *    treats the session as absent instead of crashing or leaking bytes).
 */
class KeystoreTokenCipher(
    private val engine: AesGcmEngine = AndroidKeystoreAesGcmEngine,
) : TokenCipher {

    override fun encrypt(plaintext: String): String? {
        val sealed = engine.seal(plaintext.toByteArray(Charsets.UTF_8)) ?: return null
        if (sealed.size <= TokenBlob.IV_BYTES) return null
        val iv = sealed.copyOfRange(0, TokenBlob.IV_BYTES)
        val ciphertext = sealed.copyOfRange(TokenBlob.IV_BYTES, sealed.size)
        return TokenBlob.encode(iv, ciphertext)
    }

    override fun decrypt(stored: String): String? {
        // Legacy value written before token encryption existed: keep it
        // readable (the session flow re-encrypts it on the next write).
        if (TokenBlob.isLegacyPlaintext(stored)) return stored
        val ivAndCiphertext = TokenBlob.decode(stored) ?: return null
        val plaintext = engine.open(ivAndCiphertext) ?: return null
        return String(plaintext, Charsets.UTF_8)
    }
}

/**
 * AES-256-GCM engine rooted in the Android Keystore. The secret key is
 * generated on first use with hardware-backed purposes only; every failure
 * (missing Keystore, corrupted key material, blocked lock screen) collapses
 * to `null` so callers can skip persisting instead of falling back to
 * plaintext. All operations are serialized — AndroidKeyStore ciphers are
 * stateful per instance.
 */
object AndroidKeystoreAesGcmEngine : AesGcmEngine {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "tavro_session_token_key"
    private val lock = Any()

    override fun seal(plaintext: ByteArray): ByteArray? = try {
        synchronized(lock) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            cipher.doFinal(plaintext).let { ciphertext -> cipher.iv + ciphertext }
        }
    } catch (e: Exception) {
        null
    }

    override fun open(ivAndCiphertext: ByteArray): ByteArray? {
        if (ivAndCiphertext.size <= TokenBlob.IV_BYTES) return null
        return try {
            synchronized(lock) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    secretKey(),
                    GCMParameterSpec(128, ivAndCiphertext, 0, TokenBlob.IV_BYTES),
                )
                cipher.doFinal(ivAndCiphertext, TokenBlob.IV_BYTES, ivAndCiphertext.size - TokenBlob.IV_BYTES)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generator.generateKey()
        }
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }
}
