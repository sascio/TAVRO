// TAVRO Slice C staging (sascio, 2026-12-30) LOCAL, compile UNVERIFIED.
package com.tavro.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Named stores — fixes single-KV gap (agentC C3.4): Android prefs =
 * DataStore "tavro_settings", profiles = SharedPreferences
 * "tavro_profiles", avatar recents = SharedPreferences
 * "tavro_custom_avatars" (all pinned, RECONCILED.md). iOS = NSUserDefaults
 * suites with the SAME names, same key names/defaults inside.
 * Integrator: merge into KeyValueStore.kt; delete old single
 * createKeyValueStore/createAvatarFileStore expects + AvatarFileStore.
 */
object TavroStoreNames {
    const val SETTINGS = "tavro_settings"
    const val PROFILES = "tavro_profiles"
    const val CUSTOM_AVATARS = "tavro_custom_avatars"
    // NOT this slice, pinned names only: "tavro_gifts", ai_vault (other slices).
}

/** KV + enumeration. Needed for legacy recent-search claim rule and
 *  nullable-boolean absence (typography) without invented marker keys. */
interface EnumerableKeyValueStore : KeyValueStore {
    suspend fun hasKey(key: String): Boolean
    suspend fun keysWithPrefix(prefix: String): Set<String>
}

/** storeName must be one of [TavroStoreNames] for prefs/profile use.
 *  Android actual needs Context registered (see androidMain) because
 *  SharedPreferences/DataStore delegates are Context-bound; iOS ignores
 *  paths except avatar files. */
expect fun createNamedKeyValueStore(paths: CorePaths, storeName: String): EnumerableKeyValueStore

/**
 * Custom avatar contract = core CustomAvatarRepository exactly:
 * file "<filesDir>/custom_avatars/avatar_custom_<epochMs>.png",
 * avatarId "custom:<fileName>" (relative — never persist absolute path,
 * iOS container path changes across installs), recents max 3 stored as
 * JSON list of BARE fileNames under "key_recent_avatars" in
 * [TavroStoreNames.CUSTOM_AVATARS]. Excess files deleted unless in use —
 * in-use check needs profile list, so platform impls take [inUseFileNames]
 * from ProfileImpl wiring; default empty = core behaviour only when no
 * profile wears an excess file (flagged in PERSIST-GAPS.md).
 * Bytes are PNG bytes from caller (core compresses Bitmap PNG 100 on
 * Android; common caller must hand PNG — no re-encode in store).
 */
interface CustomAvatarStore {
    suspend fun save(imagePngBytes: ByteArray): String // "custom:<fileName>"
    suspend fun recentAvatars(): List<String> // "custom:<fileName>", newest first, max 3, existing files only
    /** Resolve avatarId to absolute path for display, or null if not a
     *  custom avatar / file missing. Handles custom:, bare fileName;
     *  default1..8/gift:/file://content:// are NOT resolved here. */
    fun resolvePath(avatarId: String): String?
    suspend fun delete(avatarId: String)
}

expect fun createCustomAvatarStore(
    paths: CorePaths,
    recentsStore: EnumerableKeyValueStore,
    inUseFileNames: () -> Set<String>,
): CustomAvatarStore

/** Shared recents bookkeeping (identical both platforms). */
internal class AvatarRecents(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun load(exists: (String) -> Boolean): List<String> {
        val raw = store.getString(KEY)
        val list = if (raw.isNullOrBlank()) emptyList()
            else runCatching { json.decodeFromString<List<String>>(raw) }.getOrElse { emptyList() }
        return list.filter(exists)
    }
    /** Returns excess fileNames beyond max-3 for caller to delete if unused. */
    suspend fun prepend(fileName: String, exists: (String) -> Boolean): List<String> {
        val current = (listOf(fileName) + load(exists).filter { it != fileName })
        val kept = current.take(MAX)
        store.putString(KEY, json.encodeToString(kept))
        return current.drop(MAX)
    }
    companion object { const val KEY = "key_recent_avatars"; const val MAX = 3 }
}

internal fun customAvatarFileName(epochMs: Long) = "avatar_custom_$epochMs.png"
internal fun avatarIdToFileName(avatarId: String): String? = when {
    avatarId.startsWith("custom:") -> avatarId.removePrefix("custom:")
        .takeIf { it.isNotBlank() && '/' !in it }
    avatarId.startsWith("avatar_custom_") && '/' !in avatarId -> avatarId
    else -> null // default/gift/file/content/absolute: not ours to resolve
}
