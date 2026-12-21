package com.tavro.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * Unit tests for the at-rest token encryption format used by
 * PreferencesRepository (Phase 1 security hardening):
 *  - round-trip through AES-GCM with a random IV per encryption,
 *  - strict `v1.<iv_b64url>.<ct_b64url>` wire format (what the app writes
 *    into the DataStore on every device),
 *  - legacy pre-encryption plaintext stays readable (session preservation),
 *  - corrupt blobs and unavailable keys fail to `null` — never to plaintext.
 */
class TokenCipherTest {

    private val token =
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJhLWJjIn0.signature-part"

    @Test
    fun roundTrip_preservesOriginalValue() {
        val cipher = KeystoreTokenCipher(RawAesGcmEngine())
        val blob = cipher.encrypt(token)
        assertNotNull(blob)
        assertEquals(token, cipher.decrypt(blob!!))
    }

    @Test
    fun blob_usesVersionedBase64urlFormatWithThreeParts() {
        val blob = KeystoreTokenCipher(RawAesGcmEngine()).encrypt(token)!!
        assertTrue("blob must carry the v1 prefix: $blob", blob.startsWith("v1."))
        val parts = blob.split('.')
        assertEquals("expected v1.<iv>.<ct> layout: $blob", 3, parts.size)
        assertEquals("v1", parts[0])
        val b64url = Regex("^[A-Za-z0-9_-]+$")
        assertTrue("iv must be unpadded base64url", b64url.matches(parts[1]))
        assertTrue("ct must be unpadded base64url", b64url.matches(parts[2]))
        // IV is 12 bytes -> 16 base64url chars without padding.
        assertEquals(16, parts[1].length)
    }

    @Test
    fun encrypt_randomIvProducesDistinctBlobs() {
        val cipher = KeystoreTokenCipher(RawAesGcmEngine())
        val first = cipher.encrypt(token)
        val second = cipher.encrypt(token)
        assertNotEquals(
            "same plaintext must encrypt differently (fresh random IV)",
            first,
            second,
        )
        assertEquals(token, cipher.decrypt(first!!))
        assertEquals(token, cipher.decrypt(second!!))
    }

    @Test
    fun encrypt_neverLeavesPlaintextOrStandardBase64InBlob() {
        val blob = KeystoreTokenCipher(RawAesGcmEngine()).encrypt(token)!!
        assertFalse("raw token leaked into blob", blob.contains(token))
        val std = Base64.getEncoder().encodeToString(token.toByteArray())
        assertFalse("standard base64 token leaked into blob", blob.contains(std))
        val url = Base64.getUrlEncoder().withoutPadding().encodeToString(token.toByteArray())
        assertFalse("base64url token leaked into blob", blob.contains(url))
    }

    @Test
    fun decrypt_legacyPlaintextPassesThroughForMigration() {
        val cipher = KeystoreTokenCipher(RawAesGcmEngine())
        // Pre-upgrade sessions are plain JWT strings (contain dots but no v1 prefix).
        val legacy = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhIn0.c2ln"
        assertEquals(legacy, cipher.decrypt(legacy))
        assertTrue(TokenBlob.isLegacyPlaintext(legacy))
    }

    @Test
    fun decrypt_malformedV1BlobReturnsNull() {
        val cipher = KeystoreTokenCipher(RawAesGcmEngine())
        assertNull(cipher.decrypt("v1.only-two-parts"))
        assertNull(cipher.decrypt("v1.!!not-base64!!.zzzz"))
        assertNull(cipher.decrypt("v1.${'A'.repeat(16)}.!!"))
        // Wrong IV length is rejected by the format layer.
        val shortIv = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(8))
        assertNull(cipher.decrypt("v1.$shortIv.ciphertext"))
    }

    @Test
    fun encrypt_unavailableKeystoreReturnsNull_neverPlaintext() {
        val cipher = KeystoreTokenCipher(FailingAesGcmEngine())
        assertNull(
            "encrypt must fail to null when the key is unavailable",
            cipher.encrypt(token),
        )
    }

    @Test
    fun decrypt_wrongKeyOrCorruptionReturnsNull() {
        val writer = KeystoreTokenCipher(RawAesGcmEngine())
        val blob = writer.encrypt(token)!!
        val otherDevice = KeystoreTokenCipher(RawAesGcmEngine())
        assertNull("foreign key must not decrypt", otherDevice.decrypt(blob))

        val tampered = blob.dropLast(2) + "AA"
        assertNull("corrupt ciphertext must not decrypt", writer.decrypt(tampered))
    }
}
