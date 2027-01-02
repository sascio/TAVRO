// TAVRO Slice C staging (sascio, 2026-12-30) LOCAL, compile UNVERIFIED.
// iOS prefs/profile store actuals. Secrets (Keychain)/hashPin = Slice B;
// plaintext NSUserDefaults secret store from earlier draft is DELETED here.
package com.tavro.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDefaults
import platform.Foundation.dataWithBytes
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/**
 * NSUserDefaults suite per named store (tavro_settings / tavro_profiles /
 * tavro_custom_avatars), SAME key names/types/defaults as Android core.
 * Type parity notes: Int/Long both NSNumber integer (values in range:
 * timestamps Long ok), Float stored as float, StringSet as NSArray of
 * NSString (order not preserved — core sets are unordered too).
 * Absent key -> caller default (objectForKey null check), so defaults
 * stay exactly the reconciled ones; nothing registered via
 * registerDefaults (would mask absence checks hasKey/typography-null).
 */
@OptIn(ExperimentalForeignApi::class)
class IosNamedKeyValueStore(storeName: String) : EnumerableKeyValueStore {
    private val defaults = NSUserDefaults(suiteName = storeName)
        ?: error("NSUserDefaults suite '$storeName' unavailable")
    override suspend fun getString(key: String) = defaults.stringForKey(key)
    override suspend fun putString(key: String, value: String?) {
        if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
    }
    override suspend fun getBoolean(key: String, default: Boolean) =
        if (defaults.objectForKey(key) == null) default else defaults.boolForKey(key)
    override suspend fun putBoolean(key: String, value: Boolean) = defaults.setBool(value, key)
    override suspend fun getInt(key: String, default: Int) =
        if (defaults.objectForKey(key) == null) default else defaults.integerForKey(key).toInt()
    override suspend fun putInt(key: String, value: Int) = defaults.setInteger(value.toLong(), key)
    override suspend fun getLong(key: String, default: Long) =
        if (defaults.objectForKey(key) == null) default else defaults.integerForKey(key)
    override suspend fun putLong(key: String, value: Long) = defaults.setInteger(value, key)
    override suspend fun getFloat(key: String, default: Float) =
        if (defaults.objectForKey(key) == null) default else defaults.floatForKey(key)
    override suspend fun putFloat(key: String, value: Float) = defaults.setFloat(value, key)
    override suspend fun getStringSet(key: String): Set<String> =
        defaults.stringArrayForKey(key)?.filterIsInstance<String>()?.toSet() ?: emptySet()
    override suspend fun putStringSet(key: String, value: Set<String>) =
        defaults.setObject(value.toList(), key)
    override suspend fun remove(key: String) = defaults.removeObjectForKey(key)
    override suspend fun hasKey(key: String) = defaults.objectForKey(key) != null
    override suspend fun keysWithPrefix(prefix: String): Set<String> =
        defaults.dictionaryRepresentation().keys
            .filterIsInstance<String>().filter { it.startsWith(prefix) }.toSet()
}

actual fun createNamedKeyValueStore(
    paths: CorePaths, storeName: String,
): EnumerableKeyValueStore = when (storeName) {
    TavroStoreNames.SETTINGS, TavroStoreNames.PROFILES, TavroStoreNames.CUSTOM_AVATARS ->
        IosNamedKeyValueStore(storeName)
    else -> error("Unknown Tavro store '$storeName' — Slice C owns settings/profiles/avatars only")
}

/** Same contract as Android/core: <filesDir>/custom_avatars/
 *  avatar_custom_<epochMs>.png, "custom:<fileName>", max-3 recents in
 *  tavro_custom_avatars suite. filesDir = app Documents (CorePaths from
 *  Swift shell); only relative custom: id is persisted, never absolute
 *  path (iOS container UUID changes). epochMs via NSDate timeInterval. */
@OptIn(ExperimentalForeignApi::class)
class IosCustomAvatarStore(
    filesDir: String,
    recentsStore: EnumerableKeyValueStore,
    private val inUseFileNames: () -> Set<String>,
) : CustomAvatarStore {
    private val dir = "$filesDir/custom_avatars"
    private val recents = AvatarRecents(recentsStore)
    private fun exists(fileName: String) =
        NSFileManager.defaultManager.fileExistsAtPath("$dir/$fileName")
    override suspend fun save(imagePngBytes: ByteArray): String {
        NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
        val epochMs = (NSDate().timeIntervalSince1970 * 1000).toLong()
        val fileName = customAvatarFileName(epochMs)
        val data = imagePngBytes.usePinned {
            NSData.dataWithBytes(it.addressOf(0), imagePngBytes.size.toULong())
        }
        check(data.writeToFile("$dir/$fileName", atomically = true)) {
            "Custom avatar write failed" // no path/bytes in error
        }
        val excess = recents.prepend(fileName) { exists(it) }
        excess.filter { it !in inUseFileNames() }.forEach {
            NSFileManager.defaultManager.removeItemAtPath("$dir/$it", null)
        }
        return "custom:$fileName"
    }
    override suspend fun recentAvatars(): List<String> =
        recents.load { exists(it) }.map { "custom:$it" }
    override fun resolvePath(avatarId: String): String? =
        avatarIdToFileName(avatarId)?.takeIf { exists(it) }?.let { "$dir/$it" }
    override suspend fun delete(avatarId: String) {
        avatarIdToFileName(avatarId)?.let {
            NSFileManager.defaultManager.removeItemAtPath("$dir/$it", null)
        }
    }
}

actual fun createCustomAvatarStore(
    paths: CorePaths,
    recentsStore: EnumerableKeyValueStore,
    inUseFileNames: () -> Set<String>,
): CustomAvatarStore = IosCustomAvatarStore(paths.filesDir, recentsStore, inUseFileNames)

// AgentB combine: createTavroCore actual HELD (see androidMain note).
