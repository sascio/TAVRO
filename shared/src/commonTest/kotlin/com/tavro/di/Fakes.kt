// TAVRO DI Step 2, Slice B — test fakes (LOCAL staging, sascio).
// Compile/device UNVERIFIED. commonTest only; never ship in release source sets.
package com.tavro.di

import com.tavro.core.SecretStore
import com.tavro.core.TavroCore
import com.tavro.ui.platform.PlatformFilePicker
import com.tavro.ui.platform.PlatformHaptic
import com.tavro.ui.platform.PlatformKeyValueStore
import com.tavro.ui.platform.PlatformOrientation

/** In-memory [SecretStore]; same contract as Keychain/Keystore (null = delete). */
class FakeSecretStore(
    initial: Map<String, String> = emptyMap(),
) : SecretStore {
    val values: MutableMap<String, String> = initial.toMutableMap()
    override suspend fun get(key: String): String? = values[key]
    override suspend fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

/** In-memory non-secret prefs for [FakePlatformPort.prefs]. */
class FakeKeyValueStore : PlatformKeyValueStore {
    private val map = mutableMapOf<String, Any>()
    override fun getString(key: String, default: String?): String? =
        map[key] as? String ?: default
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun getBoolean(key: String, default: Boolean): Boolean =
        map[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    override fun getInt(key: String, default: Int): Int = map[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getLong(key: String, default: Long): Long = map[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { map[key] = value }
    override fun contains(key: String): Boolean = map.containsKey(key)
    override fun remove(key: String) { map.remove(key) }
    override fun clear() { map.clear() }
}

/** Records calls instead of touching the platform; assert on the lists. */
class FakePlatformPort(
    var versionName: String = "0.0.0-test",
) : PlatformPort {
    val sharedTexts = mutableListOf<Pair<String?, String>>()
    val orientations = mutableListOf<PlatformOrientation>()
    val haptics = mutableListOf<PlatformHaptic>()
    val openedUrls = mutableListOf<String>()
    private val stores = mutableMapOf<String, FakeKeyValueStore>()

    override fun shareText(subject: String?, text: String): Boolean {
        sharedTexts += subject to text; return true
    }
    override fun setOrientation(orientation: PlatformOrientation): Boolean {
        orientations += orientation; return true
    }
    override fun appVersionName(): String = versionName
    override fun performHaptic(haptic: PlatformHaptic) { haptics += haptic }
    override fun openUrl(url: String): Boolean { openedUrls += url; return true }
    override fun prefs(store: String): PlatformKeyValueStore =
        stores.getOrPut(store) { FakeKeyValueStore() }
    override fun filePicker(): PlatformFilePicker = object : PlatformFilePicker {
        override val isAvailable: Boolean = false
        override fun pickFile(mimeTypes: List<String>, onPicked: (String?) -> Unit) =
            onPicked(null)
    }
}

/**
 * Test composition root. [core] has no default fake on purpose: a test that
 * touches core must pass a real/fake TavroCore explicitly (faking all 8 APIs
 * silently would hide missing coverage). Secrets/platform default to fakes.
 */
fun AppContainer.Companion.forTest(
    core: TavroCore,
    secrets: SecretStore = FakeSecretStore(),
    platform: PlatformPort = FakePlatformPort(),
    sessionFactories: SessionFactories = SessionFactories(
        librarySession = { Any() },
        downloadSession = { Any() },
        syncSession = { Any() },
    ),
): AppContainer = AppContainer(
    coreFactory = { core },
    secretStoreFactory = { secrets },
    platform = platform,
    sessionFactories = sessionFactories,
)
