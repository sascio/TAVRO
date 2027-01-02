// TAVRO secrets Slice B — Android Keystore actual (LOCAL staging, sascio).
// Compile/device UNVERIFIED. Delegates crypto to the EXISTING core
// TokenCipher/KeystoreTokenCipher (AES-256-GCM, AndroidKeyStore alias
// "tavro_session_token_key", v1.<iv>.<ct> blob) — no new dependency
// (EncryptedSharedPreferences rejected: deprecated-leaning + new dep),
// no new key alias (a new alias would orphan existing Supabase blobs).
package com.tavro.core

import android.content.Context
import android.content.SharedPreferences
import com.tavro.data.security.KeystoreTokenCipher
import com.tavro.data.security.TokenCipher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Encrypted blobs live in dedicated SharedPreferences [STORE_NAME]
 * (values are v1. blobs only — plaintext is never written here).
 * SharedPreferences over DataStore for this store: synchronous commit()
 * gives migration a hard durability point before legacy plaintext is
 * deleted; DataStore edit is async and would widen the crash window.
 *
 * [legacy] supplies read/delete of pre-migration locations (see
 * LegacySecretMigration). get() migrates lazily per key; put() writes
 * encrypted first and only then clears any legacy copy.
 */
class KeystoreSecretStore(
    context: Context,
    private val cipher: TokenCipher = KeystoreTokenCipher(),
    private val legacy: LegacySecretSource? = null,
) : SecretStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(STORE_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    override suspend fun get(key: String): String? = mutex.withLock {
        prefs.getString(key, null)?.let { blob ->
            // Our store must only ever hold v1. blobs. TokenCipher.decrypt
            // passes non-v1 values through as legacy plaintext — accepting
            // that here would silently bless plaintext, so reject instead.
            if (!blob.startsWith("v1.")) {
                throw SecretStoreException("android secret store: non-encrypted entry")
            }
            return cipher.decrypt(blob)
                ?: throw SecretStoreException("android secret store: decrypt failed")
        }
        val source = legacy ?: return null
        val migrated = source.readLegacy(key) ?: return null
        // read-old -> write-new -> verify -> delete-old. Any failure
        // before delete leaves the legacy copy intact (no data loss);
        // the value is still returned so the user is not logged out by
        // a migration hiccup, and migration retries on next get().
        val written = writeEncryptedLocked(key, migrated.value)
        if (written && prefs.getString(key, null)?.let { cipher.decrypt(it) } == migrated.value) {
            source.deleteLegacy(key)
        }
        migrated.value
    }

    override suspend fun put(key: String, value: String?) {
        mutex.withLock {
            if (value == null) {
                if (!prefs.edit().remove(key).commit()) {
                    throw SecretStoreException("android secret store: delete commit failed")
                }
                legacy?.deleteLegacy(key) // logout must clear legacy too
                return
            }
            if (!writeEncryptedLocked(key, value)) {
                // Cipher unavailable: fail loud, write NOTHING. Never fall
                // back to plaintext (TokenCipher contract, core-verified).
                throw SecretStoreException("android secret store: encrypt failed")
            }
            legacy?.deleteLegacy(key)
        }
    }

    /** Returns false (writing nothing) if encryption/commit fails. */
    private fun writeEncryptedLocked(key: String, value: String): Boolean {
        val blob = cipher.encrypt(value) ?: return false
        return prefs.edit().putString(key, blob).commit()
    }

    companion object {
        const val STORE_NAME = "tavro_secrets_enc"
    }
}

/** A legacy value plus whether it was already a v1. encrypted blob. */
class LegacySecretValue(val value: String, val wasEncryptedBlob: Boolean)

/**
 * Pre-migration locations, implemented at combine against real stores
 * (DataStore tavro_settings, SharedPrefs trakt_auth_prefs/simkl_auth_prefs).
 * readLegacy must return the DECRYPTED value for already-encrypted keys
 * (Supabase) so get() can re-seal uniformly — or, if the integrator moves
 * Supabase blobs verbatim instead, that path must bypass this interface
 * entirely (see MIGRATION.md; never decrypt+re-encrypt under a new alias).
 */
interface LegacySecretSource {
    suspend fun readLegacy(key: String): LegacySecretValue?
    suspend fun deleteLegacy(key: String)
}
