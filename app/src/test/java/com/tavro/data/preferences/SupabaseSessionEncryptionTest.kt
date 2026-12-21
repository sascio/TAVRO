package com.tavro.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.sync.supabase.SupabaseSession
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
 * Phase 1 security hardening: Supabase session tokens must be encrypted at
 * rest (Android Keystore-backed in production), legacy plaintext sessions
 * must keep working and be passively migrated, and encryption failure must
 * never fall back to writing plaintext.
 *
 * The Android Keystore is unavailable under Robolectric, so these tests
 * inject [RawAesGcmEngine] — same wire format, same code paths.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupabaseSessionEncryptionTest {

    private lateinit var context: Context

    // Realistic-looking JWT shape so legacy detection sees a true pre-upgrade value.
    private val sample = SupabaseSession(
        accessToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJhYSJ9.access-sig",
        refreshToken = "rt_0123456789abcdef_refresh_token_value",
        expiresIn = 3600L,
        expiresAtMs = 1_900_000_000_000L,
        userId = "aaaaaaaa-0000-4000-8000-000000000001",
        email = "user@tavro.test",
        displayName = "TAVRO Tester",
        avatarUrl = null,
    )

    private val accessTokenKey = stringPreferencesKey<String>("supabase_access_token")
    private val refreshTokenKey = stringPreferencesKey<String>("supabase_refresh_token")
    private val userIdKey = stringPreferencesKey<String>("supabase_user_id")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun encryptedRepository() =
        PreferencesRepository.createForTesting(context, KeystoreTokenCipher(RawAesGcmEngine()))

    @Test
    fun session_roundTripsThroughEncryptedStorage() = runBlocking {
        val repository = encryptedRepository()
        repository.setSupabaseSession(null) // clean slate

        repository.setSupabaseSession(sample)

        val stored = context.preferencesDataStore.data.first()
        val storedToken = stored[accessTokenKey]
        val storedRefresh = stored[refreshTokenKey]
        assertTrue("token must be encrypted at rest", storedToken?.startsWith("v1.") == true)
        assertTrue("refresh token must be encrypted at rest", storedRefresh?.startsWith("v1.") == true)
        assertFalse("plaintext access token written to disk", storedToken!!.contains(sample.accessToken))
        assertFalse("plaintext refresh token written to disk", storedRefresh!!.contains(sample.refreshToken))

        val loaded = repository.supabaseSession.first()
        assertEquals(sample, loaded)
        assertEquals(sample.userId, loaded?.userId)
        assertEquals(sample.email, loaded?.email)
    }

    @Test
    fun legacyPlaintextSession_staysReadable_andIsMigratedToEncryption() = runBlocking {
        // Plant the exact pre-upgrade layout: raw plaintext strings in DataStore.
        context.preferencesDataStore.edit { preferences ->
            preferences[accessTokenKey] = sample.accessToken
            preferences[refreshTokenKey] = sample.refreshToken
            preferences[longPreferencesKey("supabase_expires_in")] = sample.expiresIn
            preferences[longPreferencesKey("supabase_expires_at")] = sample.expiresAtMs
            preferences[userIdKey] = sample.userId
            preferences[stringPreferencesKey("supabase_user_email")] = sample.email!!
            preferences[stringPreferencesKey("supabase_user_display_name")] = sample.displayName!!
        }

        val repository = encryptedRepository()

        // Existing session must remain valid through the upgrade (readable
        // whether the one-shot migration has already run or not).
        assertEquals(sample, repository.supabaseSession.first())

        // Explicit migration call (the same idempotent work init schedules).
        repository.migrateLegacySupabaseSession()

        val stored = context.preferencesDataStore.data.first()
        val storedToken = stored[accessTokenKey]
        val storedRefresh = stored[refreshTokenKey]
        assertTrue("legacy token must be re-encrypted", storedToken?.startsWith("v1.") == true)
        assertTrue("legacy refresh must be re-encrypted", storedRefresh?.startsWith("v1.") == true)
        assertFalse("plaintext token remains after migration", storedToken!!.contains(sample.accessToken))
        assertFalse("plaintext refresh remains after migration", storedRefresh!!.contains(sample.refreshToken))

        // Still the same session after migration — no logout, no data loss.
        assertEquals(sample, repository.supabaseSession.first())
    }

    @Test
    fun clearSupabaseSession_removesEveryTokenFromDisk() = runBlocking {
        val repository = encryptedRepository()
        repository.setSupabaseSession(sample)
        repository.clearSupabaseSession()

        val stored = context.preferencesDataStore.data.first()
        assertNull(stored[accessTokenKey])
        assertNull(stored[refreshTokenKey])
        assertNull(stored[userIdKey])
        assertNull(repository.supabaseSession.first())
    }

    @Test
    fun encryptionFailure_neverWritesPlaintext_andSurfacesSignedOut() = runBlocking {
        // Simulate an unavailable/blocked Keystore: encryption always fails.
        val repository =
            PreferencesRepository.createForTesting(context, KeystoreTokenCipher(FailingAesGcmEngine()))
        context.preferencesDataStore.edit { preferences ->
            preferences.remove(accessTokenKey)
            preferences.remove(refreshTokenKey)
            preferences.remove(userIdKey)
        }

        repository.setSupabaseSession(sample)

        val stored = context.preferencesDataStore.data.first()
        assertNull(
            "plaintext token must never be persisted when encryption fails",
            stored[accessTokenKey],
        )
        assertNull(stored[refreshTokenKey])
        assertNull(
            "unreadable session must surface as signed out, not as broken data",
            repository.supabaseSession.first(),
        )
    }
}
