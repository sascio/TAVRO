// TAVRO S2 (sascio, 2026-12-30) — JVM actuals, compile UNVERIFIED locally.
// shared has a plain jvm {} target (jvmTest), so NamedStores' two expects
// need JVM actuals or JVM compile fails. JVM is test/desktop only — never
// production persistence; on-disk format below is private to this file and
// must never be read by Android/iOS (their stores/keys stay canonical).
package com.tavro.core

import java.io.File
import java.util.Properties

/**
 * File-backed KV under `<filesDir>/jvm-stores/<storeName>.properties`.
 * Values carry a one-char type tag (s/b/i/l/f/t) so typed getters never
 * silently coerce; wrong-type access returns the caller default / null,
 * mirroring absent-key behaviour on iOS. Synchronized: single-process
 * test use only, no cross-process locking.
 */
class JvmNamedKeyValueStore(filesDir: String, storeName: String) :
    EnumerableKeyValueStore {
    private val file = File(File(filesDir, "jvm-stores"), "$storeName.properties")
    private val props = Properties()

    init {
        if (file.isFile) file.inputStream().use { props.load(it) }
    }

    @Synchronized
    private fun persist() {
        file.parentFile?.mkdirs()
        file.outputStream().use { props.store(it, "tavro jvm store") }
    }

    @Synchronized
    private fun raw(key: String, tag: Char): String? =
        props.getProperty(key)?.takeIf { it.length >= 2 && it[0] == tag }
            ?.substring(2)

    @Synchronized
    private fun put(key: String, tag: Char, value: String) {
        props.setProperty(key, "$tag:$value")
        persist()
    }

    override suspend fun getString(key: String): String? = raw(key, 's')
    override suspend fun putString(key: String, value: String?) {
        if (value == null) remove(key) else put(key, 's', value)
    }
    override suspend fun getBoolean(key: String, default: Boolean): Boolean =
        raw(key, 'b')?.toBooleanStrictOrNull() ?: default
    override suspend fun putBoolean(key: String, value: Boolean) =
        put(key, 'b', value.toString())
    override suspend fun getInt(key: String, default: Int): Int =
        raw(key, 'i')?.toIntOrNull() ?: default
    override suspend fun putInt(key: String, value: Int) =
        put(key, 'i', value.toString())
    override suspend fun getLong(key: String, default: Long): Long =
        raw(key, 'l')?.toLongOrNull() ?: default
    override suspend fun putLong(key: String, value: Long) =
        put(key, 'l', value.toString())
    override suspend fun getFloat(key: String, default: Float): Float =
        raw(key, 'f')?.toFloatOrNull() ?: default
    override suspend fun putFloat(key: String, value: Float) =
        put(key, 'f', value.toString())
    override suspend fun getStringSet(key: String): Set<String> =
        raw(key, 't')?.takeIf { it.isNotEmpty() }
            ?.split('\u0001')?.toSet() ?: emptySet()
    override suspend fun putStringSet(key: String, value: Set<String>) =
        put(key, 't', value.joinToString("\u0001"))
    // @Synchronized is illegal on suspend functions. These bodies contain
    // no suspension points (only non-suspending Properties ops + persist()),
    // so guard them with a synchronized block on the same monitor (`this`)
    // that the @Synchronized raw()/put()/persist() helpers use. That keeps
    // remove+persist atomic vs concurrent put/raw, and the monitor is never
    // held across a suspension. persist() re-enters the monitor (reentrant).
    override suspend fun remove(key: String) {
        synchronized(this) {
            props.remove(key)
            persist()
        }
    }
    override suspend fun hasKey(key: String): Boolean =
        synchronized(this) { props.containsKey(key) }
    override suspend fun keysWithPrefix(prefix: String): Set<String> =
        synchronized(this) {
            props.stringPropertyNames().filter { it.startsWith(prefix) }.toSet()
        }
}

actual fun createNamedKeyValueStore(
    paths: CorePaths, storeName: String,
): EnumerableKeyValueStore = when (storeName) {
    TavroStoreNames.SETTINGS, TavroStoreNames.PROFILES,
    TavroStoreNames.CUSTOM_AVATARS ->
        JvmNamedKeyValueStore(paths.filesDir, storeName)
    else -> error("Unknown Tavro store '$storeName' — S2 owns settings/profiles/avatars only")
}

/** Same file contract as Android/iOS: <filesDir>/custom_avatars/
 *  avatar_custom_<epochMs>.png, "custom:<fileName>", max-3 recents. */
class JvmCustomAvatarStore(
    filesDir: String,
    recentsStore: EnumerableKeyValueStore,
    private val inUseFileNames: () -> Set<String>,
) : CustomAvatarStore {
    private val dir = File(filesDir, "custom_avatars")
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
): CustomAvatarStore = JvmCustomAvatarStore(paths.filesDir, recentsStore, inUseFileNames)
