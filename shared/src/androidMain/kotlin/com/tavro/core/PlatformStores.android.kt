// TAVRO Slice C staging (sascio, 2026-12-30) LOCAL, compile UNVERIFIED.
// Android prefs/profile store actuals. Secrets/hashPin = Slice B (not here).
package com.tavro.core

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Context capture: CorePaths alone cannot open DataStore/SharedPreferences.
 * Entry point (Application/Activity) MUST call this once before
 * createTavroCore/createNamedKeyValueStore; actual fails loud otherwise
 * (no silent fallback store = no parallel-store data loss).
 * COMBINE WARNING: delegate below opens the SAME file as core app's
 * `Context.preferencesDataStore` (name "tavro_settings"). Two DataStore
 * instances on one file crash — at combine, delete one delegate and share.
 * Dep: libs.androidx.datastore.preferences (catalog datastore=1.3.0, tip75-land)
 * must be added to shared androidMain (see MANIFEST).
 */
private var appContext: Context? = null
fun registerTavroAndroidContext(context: Context) {
    appContext = context.applicationContext
}
internal fun requireContext(): Context = appContext
    ?: error("registerTavroAndroidContext(context) not called before TavroCore creation")

private val Context.settingsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = TavroStoreNames.SETTINGS)

/** DataStore KV: key type is chosen per-access exactly as core
 *  PreferencesKeys (string/boolean/int/long/float/stringSet). Wrong-type
 *  access on an existing key throws in DataStore — parity enforcement,
 *  e.g. favorite_media_ids must stay comma-String, never stringSet. */
class AndroidDataStoreKeyValueStore(context: Context) : EnumerableKeyValueStore {
    private val dataStore = context.applicationContext.settingsDataStore
    private suspend fun prefs() = dataStore.data.first()
    override suspend fun getString(key: String) = prefs()[stringPreferencesKey(key)]
    override suspend fun putString(key: String, value: String?) {
        dataStore.edit { if (value == null) it.remove(stringPreferencesKey(key))
            else it[stringPreferencesKey(key)] = value }
    }
    override suspend fun getBoolean(key: String, default: Boolean) =
        prefs()[booleanPreferencesKey(key)] ?: default
    override suspend fun putBoolean(key: String, value: Boolean) {
        dataStore.edit { it[booleanPreferencesKey(key)] = value }
    }
    override suspend fun getInt(key: String, default: Int) =
        prefs()[intPreferencesKey(key)] ?: default
    override suspend fun putInt(key: String, value: Int) {
        dataStore.edit { it[intPreferencesKey(key)] = value }
    }
    override suspend fun getLong(key: String, default: Long) =
        prefs()[longPreferencesKey(key)] ?: default
    override suspend fun putLong(key: String, value: Long) {
        dataStore.edit { it[longPreferencesKey(key)] = value }
    }
    override suspend fun getFloat(key: String, default: Float) =
        prefs()[floatPreferencesKey(key)] ?: default
    override suspend fun putFloat(key: String, value: Float) {
        dataStore.edit { it[floatPreferencesKey(key)] = value }
    }
    override suspend fun getStringSet(key: String): Set<String> =
        prefs()[stringSetPreferencesKey(key)]?.toSet() ?: emptySet()
    override suspend fun putStringSet(key: String, value: Set<String>) {
        dataStore.edit { it[stringSetPreferencesKey(key)] = value.toSet() }
    }
    override suspend fun remove(key: String) {
        dataStore.edit { p -> p.asMap().keys.firstOrNull { it.name == key }?.let { p.remove(it) } }
    }
    override suspend fun hasKey(key: String) = prefs().asMap().keys.any { it.name == key }
    override suspend fun keysWithPrefix(prefix: String) =
        prefs().asMap().keys.map { it.name }.filter { it.startsWith(prefix) }.toSet()
}

/** SharedPreferences KV for "tavro_profiles" / "tavro_custom_avatars"
 *  (core storage, unchanged). apply() = core behaviour. */
class AndroidSharedPrefsKeyValueStore(context: Context, storeName: String) :
    EnumerableKeyValueStore {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(storeName, Context.MODE_PRIVATE)
    override suspend fun getString(key: String) = prefs.getString(key, null)
    override suspend fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
    override suspend fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override suspend fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
    override suspend fun getInt(key: String, default: Int) = prefs.getInt(key, default)
    override suspend fun putInt(key: String, value: Int) { prefs.edit().putInt(key, value).apply() }
    override suspend fun getLong(key: String, default: Long) = prefs.getLong(key, default)
    override suspend fun putLong(key: String, value: Long) { prefs.edit().putLong(key, value).apply() }
    override suspend fun getFloat(key: String, default: Float) = prefs.getFloat(key, default)
    override suspend fun putFloat(key: String, value: Float) { prefs.edit().putFloat(key, value).apply() }
    override suspend fun getStringSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
    override suspend fun putStringSet(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value.toSet()).apply()
    }
    override suspend fun remove(key: String) { prefs.edit().remove(key).apply() }
    override suspend fun hasKey(key: String) = prefs.contains(key)
    override suspend fun keysWithPrefix(prefix: String) =
        prefs.all.keys.filter { it.startsWith(prefix) }.toSet()
}

actual fun createNamedKeyValueStore(
    paths: CorePaths, storeName: String,
): EnumerableKeyValueStore {
    val context = requireContext()
    return when (storeName) {
        TavroStoreNames.SETTINGS -> AndroidDataStoreKeyValueStore(context)
        TavroStoreNames.PROFILES, TavroStoreNames.CUSTOM_AVATARS ->
            AndroidSharedPrefsKeyValueStore(context, storeName)
        else -> error("Unknown Tavro store '$storeName' — Slice C owns settings/profiles/avatars only")
    }
}

/** Core CustomAvatarRepository: filesDir/custom_avatars/
 *  avatar_custom_<epochMs>.png, "custom:<fileName>", max-3 recents,
 *  excess deleted unless a profile wears it. Caller hands PNG bytes
 *  (core Bitmap.compress PNG 100 stays in UI/crop layer). */
class AndroidCustomAvatarStore(
    context: Context,
    recentsStore: EnumerableKeyValueStore,
    private val inUseFileNames: () -> Set<String>,
) : CustomAvatarStore {
    private val dir = File(context.applicationContext.filesDir, "custom_avatars")
    private val recents = AvatarRecents(recentsStore)
    override suspend fun save(imagePngBytes: ByteArray): String {
        dir.mkdirs()
        val fileName = customAvatarFileName(System.currentTimeMillis())
        File(dir, fileName).writeBytes(imagePngBytes)
        val excess = recents.prepend(fileName) { File(dir, it).exists() }
        excess.filter { it !in inUseFileNames() }
            .forEach { runCatching { File(dir, it).delete() } }
        return "custom:$fileName"
    }
    override suspend fun recentAvatars(): List<String> =
        recents.load { File(dir, it).exists() }.map { "custom:$it" }
    override fun resolvePath(avatarId: String): String? =
        avatarIdToFileName(avatarId)?.let { File(dir, it) }
            ?.takeIf { it.exists() }?.absolutePath
    override suspend fun delete(avatarId: String) {
        avatarIdToFileName(avatarId)?.let { runCatching { File(dir, it).delete() } }
    }
}

actual fun createCustomAvatarStore(
    paths: CorePaths,
    recentsStore: EnumerableKeyValueStore,
    inUseFileNames: () -> Set<String>,
): CustomAvatarStore = AndroidCustomAvatarStore(requireContext(), recentsStore, inUseFileNames)

// AgentB combine: createTavroCore actual HELD (HOLD/PrefsProfileCore.kt) —
// PartialTavroCore loud-fails 6 slots, not shippable; factory lands last
// with Slice A + Plugin/Services. Prefs/profile assembly via
// assemblePrefsProfileCore equivalent at that step; caller load() duty stands.
