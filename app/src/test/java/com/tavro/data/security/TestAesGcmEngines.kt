package com.tavro.data.security

import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Plain-JVM AES-256-GCM engine with the exact byte layout of
 * [AndroidKeystoreAesGcmEngine] (`iv(12) || ciphertext`). Lets unit tests
 * exercise the full KeystoreTokenCipher format + crypto path on the JVM,
 * where the Android Keystore does not exist.
 */
class RawAesGcmEngine : AesGcmEngine {
    private val key: SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun seal(plaintext: ByteArray): ByteArray? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.doFinal(plaintext).let { ciphertext -> cipher.iv + ciphertext }
    } catch (e: Exception) {
        null
    }

    override fun open(ivAndCiphertext: ByteArray): ByteArray? {
        if (ivAndCiphertext.size <= 12) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, ivAndCiphertext, 0, 12))
            cipher.doFinal(ivAndCiphertext, 12, ivAndCiphertext.size - 12)
        } catch (e: Exception) {
            null
        }
    }
}

/** Models an unavailable Keystore: every operation fails. */
class FailingAesGcmEngine : AesGcmEngine {
    override fun seal(plaintext: ByteArray): ByteArray? = null
    override fun open(ivAndCiphertext: ByteArray): ByteArray? = null
}
