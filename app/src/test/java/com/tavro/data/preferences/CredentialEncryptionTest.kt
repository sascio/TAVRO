package com.tavro.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.tavro.data.security.FailingAesGcmEngine
import com.tavro.data.security.KeystoreTokenCipher
import com.tavro.data.security.RawAesGcmEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Trakt/Simkl OAuth tokens, PKCE verifiers and debrid API keys must be
 * encrypted at rest with the same Keystore-backed cipher as the Supabase
 * session: legacy plaintext stays readable and is migrated, and an
 * encryption failure never falls back to writing plaintext.
 *
 * Robolectric has no Android Keystore, so tests inject [RawAesGcmEngine] —
 * same wire format, same code paths. Sample values are synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CredentialEncryptionTest {

    private lateinit var context: Context

    private val credentialKeys = listOf(
        "trakt_access_token",
        "trakt_refresh_token",
        "trakt_code_verifier",
        "simkl_access_token",
        "simkl_code_verifier",
        "real_debrid_api_key",
        "all_debrid_api_key",
        "torbox_api_key",
    ).map { stringPreferencesKey(it) }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun encryptedRepository() =
        PreferencesRepository.createForTesting(context, KeystoreTokenCipher(RawAesGcmEngine()))

    private suspend fun clearCredentials() {
        context.preferencesDataStore.edit { prefs ->
            credentialKeys.forEach { prefs.remove(it) }
        }
    }

    @Test
    fun credentials_roundTripThroughEncryptedStorage() = runBlocking {
        clearCredentials()
        val repository = encryptedRepository()

        repository.setTraktAuth("trakt-access-sample", "trakt-refresh-sample", "tester")
        repository.setSimklAuth("simkl-access-sample")
        repository.setTraktCodeVerifier("trakt-verifier-sample")
        repository.setSimklCodeVerifier("simkl-verifier-sample")
        repository.setRealDebridApiKey("real-debrid-sample")
        repository.setAllDebridApiKey("all-debrid-sample")
        repository.setTorBoxApiKey("torbox-sample")

        val stored = context.preferencesDataStore.data.first()
        for (key in credentialKeys) {
            val raw = stored[key]
            assertTrue("${key.name} must be encrypted at rest", raw?.startsWith("v1.") == true)
            assertFalse("${key.name} plaintext on disk", raw!!.contains("sample"))
        }

        assertEquals("trakt-access-sample", repository.traktAccessToken.first())
        assertEquals("trakt-refresh-sample", repository.traktRefreshToken.first())
        assertEquals("simkl-access-sample", repository.simklAccessToken.first())
        assertEquals("trakt-verifier-sample", repository.traktCodeVerifier.first())
        assertEquals("simkl-verifier-sample", repository.simklCodeVerifier.first())
        assertEquals("real-debrid-sample", repository.realDebridApiKey.first())
        assertEquals("all-debrid-sample", repository.allDebridApiKey.first())
        assertEquals("torbox-sample", repository.torBoxApiKey.first())
    }

    @Test
    fun legacyPlaintextCredentials_stayReadable_andAreMigrated() = runBlocking {
        clearCredentials()
        // Plant the exact pre-upgrade layout: raw plaintext strings.
        context.preferencesDataStore.edit { prefs ->
            prefs[stringPreferencesKey("trakt_access_token")] = "legacy-trakt-sample"
            prefs[stringPreferencesKey("real_debrid_api_key")] = "legacy-debrid-sample"
        }
        val repository = encryptedRepository()

        // Readable before migration (legacy pass-through).
        assertEquals("legacy-trakt-sample", repository.traktAccessToken.first())
        assertEquals("legacy-debrid-sample", repository.realDebridApiKey.first())

        repository.migrateLegacyCredentials()

        val stored = context.preferencesDataStore.data.first()
        assertTrue(stored[stringPreferencesKey("trakt_access_token")]?.startsWith("v1.") == true)
        assertTrue(stored[stringPreferencesKey("real_debrid_api_key")]?.startsWith("v1.") == true)
        assertEquals("legacy-trakt-sample", repository.traktAccessToken.first())
        assertEquals("legacy-debrid-sample", repository.realDebridApiKey.first())
    }

    @Test
    fun encryptionFailure_neverWritesPlaintext() = runBlocking {
        clearCredentials()
        val repository = PreferencesRepository.createForTesting(
            context,
            KeystoreTokenCipher(FailingAesGcmEngine()),
        )

        repository.setTraktAuth("trakt-access-sample", "trakt-refresh-sample", "tester")
        repository.setSimklAuth("simkl-access-sample")
        repository.setRealDebridApiKey("real-debrid-sample")

        val stored = context.preferencesDataStore.data.first()
        assertNull(stored[stringPreferencesKey("trakt_access_token")])
        assertNull(stored[stringPreferencesKey("trakt_refresh_token")])
        assertNull(stored[stringPreferencesKey("simkl_access_token")])
        assertNull(stored[stringPreferencesKey("real_debrid_api_key")])
        assertEquals("", repository.traktAccessToken.first())
    }

    @Test
    fun blankCredential_clearsStoredValue() = runBlocking {
        clearCredentials()
        val repository = encryptedRepository()
        repository.setRealDebridApiKey("real-debrid-sample")
        assertEquals("real-debrid-sample", repository.realDebridApiKey.first())

        repository.setRealDebridApiKey("")

        assertNull(context.preferencesDataStore.data.first()[stringPreferencesKey("real_debrid_api_key")])
        assertEquals("", repository.realDebridApiKey.first())
    }

    @Test
    fun disconnect_clearsPendingCodeVerifier() = runBlocking {
        clearCredentials()
        val repository = encryptedRepository()
        repository.setTraktAuth("trakt-access-sample", "trakt-refresh-sample", "tester")
        repository.setSimklAuth("simkl-access-sample")
        repository.setTraktCodeVerifier("trakt-verifier-sample")
        repository.setSimklCodeVerifier("simkl-verifier-sample")

        repository.clearTraktAuth()
        repository.clearSimklAuth()

        val stored = context.preferencesDataStore.data.first()
        assertNull(stored[stringPreferencesKey("trakt_code_verifier")])
        assertNull(stored[stringPreferencesKey("simkl_code_verifier")])
        assertEquals("", repository.traktCodeVerifier.first())
        assertEquals("", repository.simklCodeVerifier.first())
    }
}
