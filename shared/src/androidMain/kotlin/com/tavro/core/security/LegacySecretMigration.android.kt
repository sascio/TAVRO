// TAVRO secrets Slice B — Android legacy source sketch (LOCAL, sascio).
// Compile/device UNVERIFIED. Shows exact legacy locations per canonical key;
// DataStore access is injected as lambdas because the preferencesDataStore
// delegate lives in core PreferencesRepository (integrator wires the real
// one — a second delegate for "tavro_settings" would crash/corrupt).
package com.tavro.core

import android.content.Context
import com.tavro.data.security.KeystoreTokenCipher
import com.tavro.data.security.TokenCipher

/**
 * Legacy map (SECRET-KEYS.md has file:line for each):
 * - DataStore "tavro_settings", same key string, PLAIN:
 *   debrid x3, trakt_access/refresh/code_verifier, simkl_access/code_verifier
 * - DataStore "tavro_settings", same key string, v1. ENCRYPTED:
 *   supabase_access_token, supabase_refresh_token
 * - SharedPrefs "trakt_auth_prefs": pending_code_verifier / pending_state
 * - SharedPrefs "simkl_auth_prefs": pending_code_verifier / pending_state
 * Gemini vault (tavro_ai_vault) is NOT a legacy source: already encrypted
 * under its own alias, left untouched.
 */
class AndroidLegacySecretSource(
    context: Context,
    private val cipher: TokenCipher = KeystoreTokenCipher(),
    /** Read a string key from DataStore tavro_settings (null = absent). */
    private val dataStoreRead: suspend (String) -> String?,
    /** Remove a string key from DataStore tavro_settings. */
    private val dataStoreDelete: suspend (String) -> Unit,
) : LegacySecretSource {

    private val appContext = context.applicationContext

    override suspend fun readLegacy(key: String): LegacySecretValue? {
        pendingPrefsName(key)?.let { prefsName ->
            val raw = appContext
                .getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                .getString(pendingLegacyKey(key), null)
            return raw?.takeIf { it.isNotEmpty() }
                ?.let { LegacySecretValue(it, wasEncryptedBlob = false) }
        }
        if (key !in DATASTORE_KEYS) return null
        val raw = dataStoreRead(key)?.takeIf { it.isNotEmpty() } ?: return null
        return if (key in SecretKeys.ANDROID_ENCRYPTED_LEGACY) {
            // Already a v1. blob under the same alias: decrypt for the
            // uniform re-seal in KeystoreSecretStore.get(). A blob that
            // fails decrypt = corrupt/key lost: return null (session
            // absent, core behaviour) rather than migrating garbage.
            // A non-v1 value here is pre-encryption legacy plaintext,
            // which TokenCipher.decrypt passes through — migrating it
            // into encrypted storage is exactly right.
            cipher.decrypt(raw)?.let {
                LegacySecretValue(it, wasEncryptedBlob = raw.startsWith("v1."))
            }
        } else {
            LegacySecretValue(raw, wasEncryptedBlob = false)
        }
    }

    override suspend fun deleteLegacy(key: String) {
        pendingPrefsName(key)?.let { prefsName ->
            appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                .edit().remove(pendingLegacyKey(key)).commit()
            return
        }
        if (key in DATASTORE_KEYS) dataStoreDelete(key)
    }

    private fun pendingPrefsName(key: String): String? = when (key) {
        SecretKeys.TRAKT_PENDING_CODE_VERIFIER, SecretKeys.TRAKT_PENDING_STATE ->
            "trakt_auth_prefs"
        SecretKeys.SIMKL_PENDING_CODE_VERIFIER, SecretKeys.SIMKL_PENDING_STATE ->
            "simkl_auth_prefs"
        else -> null
    }

    private fun pendingLegacyKey(key: String): String = when (key) {
        SecretKeys.TRAKT_PENDING_CODE_VERIFIER, SecretKeys.SIMKL_PENDING_CODE_VERIFIER ->
            "pending_code_verifier"
        else -> "pending_state"
    }

    companion object {
        private val DATASTORE_KEYS: Set<String> = setOf(
            SecretKeys.REAL_DEBRID_API_KEY, SecretKeys.ALL_DEBRID_API_KEY,
            SecretKeys.TORBOX_API_KEY, SecretKeys.TRAKT_ACCESS_TOKEN,
            SecretKeys.TRAKT_REFRESH_TOKEN, SecretKeys.TRAKT_CODE_VERIFIER,
            SecretKeys.SIMKL_ACCESS_TOKEN, SecretKeys.SIMKL_CODE_VERIFIER,
            SecretKeys.SUPABASE_ACCESS_TOKEN, SecretKeys.SUPABASE_REFRESH_TOKEN,
        )
    }
}
