// TAVRO S2 (sascio, 2026-12-30) — stripped contract only.
// Source: core-extraction/impl/common/KeyValueStore.kt, interface verbatim.
// STRIPPED (do not re-add here): SecretStore + expect hashPin (S1 keeper,
// com.tavro.core in core/security/), AvatarFileStore and the old single
// createKeyValueStore/createSecretStore/createAvatarFileStore expects
// (replaced by NamedStores createNamedKeyValueStore/createCustomAvatarStore;
// re-adding = duplicate FQCN vs S1 / dangling expects with no actuals).
package com.tavro.core

/**
 * Platform key-value persistence behind Preferences/Profile.
 * Android prefs = DataStore Preferences name "tavro_settings"; profiles =
 * SharedPreferences "tavro_profiles"; custom avatars = SharedPreferences
 * "tavro_custom_avatars" + filesDir/custom_avatars (see NamedStores).
 * iOS: NSUserDefaults suites with the same names. JVM: test/desktop only.
 */
interface KeyValueStore {
    suspend fun getString(key: String): String?
    suspend fun putString(key: String, value: String?)
    suspend fun getBoolean(key: String, default: Boolean): Boolean
    suspend fun putBoolean(key: String, value: Boolean)
    suspend fun getInt(key: String, default: Int): Int
    suspend fun putInt(key: String, value: Int)
    suspend fun getLong(key: String, default: Long): Long
    suspend fun putLong(key: String, value: Long)
    suspend fun getFloat(key: String, default: Float): Float
    suspend fun putFloat(key: String, value: Float)
    // StringSet ONLY for keys that are stringSetPreferencesKey on Android
    // (repository_urls, hidden_default_avatar_ids, disabled_plugins,
    // supabase_pending_deleted_addon_urls, profile deleted/synced ids).
    // favorite_media_ids etc. are plain String keys — wrong type = crash/loss.
    suspend fun getStringSet(key: String): Set<String>
    suspend fun putStringSet(key: String, value: Set<String>)
    suspend fun remove(key: String)
}
