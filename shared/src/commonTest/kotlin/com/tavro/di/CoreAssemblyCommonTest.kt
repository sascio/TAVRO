// Expert Q guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Pins the shared platform-assembly body (assembleAppContainer) that the
// Android/iOS wrappers now delegate to: three distinct named stores, one
// shared secrets instance, avatar in-use guard failing loud before
// profiles load, six unbound slots staying loud TODOs, and TavroDi
// install-once. Entry install, DI binding S6a and secret migration stay
// held; these tests install nothing in production code and open no real
// DataStore/NSUserDefaults/Keychain state (store factories are faked).
package com.tavro.di

import com.tavro.core.CorePaths
import com.tavro.core.CustomAvatarStore
import com.tavro.core.EnumerableKeyValueStore
import com.tavro.core.PreferencesImpl
import com.tavro.core.ProfileImpl
import com.tavro.core.TavroStoreNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CoreAssemblyCommonTest {

    /** In-memory EnumerableKeyValueStore; suspend overrides, never called here. */
    private class FakeEnumerableStore : EnumerableKeyValueStore {
        private val map = mutableMapOf<String, Any?>()
        override suspend fun getString(key: String): String? = map[key] as? String
        override suspend fun putString(key: String, value: String?) { map[key] = value }
        override suspend fun getBoolean(key: String, default: Boolean): Boolean =
            map[key] as? Boolean ?: default
        override suspend fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override suspend fun getInt(key: String, default: Int): Int = map[key] as? Int ?: default
        override suspend fun putInt(key: String, value: Int) { map[key] = value }
        override suspend fun getLong(key: String, default: Long): Long = map[key] as? Long ?: default
        override suspend fun putLong(key: String, value: Long) { map[key] = value }
        override suspend fun getFloat(key: String, default: Float): Float = map[key] as? Float ?: default
        override suspend fun putFloat(key: String, value: Float) { map[key] = value }
        override suspend fun getStringSet(key: String): Set<String> =
            (map[key] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
        override suspend fun putStringSet(key: String, value: Set<String>) { map[key] = value }
        override suspend fun remove(key: String) { map.remove(key) }
        override suspend fun hasKey(key: String): Boolean = map.containsKey(key)
        override suspend fun keysWithPrefix(prefix: String): Set<String> =
            map.keys.filter { it.startsWith(prefix) }.toSet()
    }

    private class FakeAvatarStore : CustomAvatarStore {
        override suspend fun save(imagePngBytes: ByteArray): String = "custom:fake.png"
        override suspend fun recentAvatars(): List<String> = emptyList()
        override fun resolvePath(avatarId: String): String? = null
        override suspend fun delete(avatarId: String) = Unit
    }

    private class Harness(
        val secrets: FakeSecretStore = FakeSecretStore(),
        factories: CoreFactories = CoreFactories(),
    ) {
        val requestedStores = mutableListOf<String>()
        val storesByName = mutableMapOf<String, FakeEnumerableStore>()
        var avatarInUse: (() -> Set<String>)? = null
        val container: AppContainer = assembleAppContainer(
            paths = CorePaths(filesDir = "/fake/files", cacheDir = "/fake/cache", downloadsDir = null),
            secrets = secrets,
            newId = { "id-1" },
            factories = factories,
            namedStore = { _, name ->
                requestedStores += name
                storesByName.getOrPut(name) { FakeEnumerableStore() }
            },
            avatarStore = { _, _, inUse ->
                avatarInUse = inUse
                FakeAvatarStore()
            },
        )
    }

    @Test
    fun assemblyRequestsThreeDistinctNamedStores() {
        val h = Harness()
        // Exact set, no duplicates, no invented store (draft_* never):
        // settings/profiles/avatar-recents and nothing else.
        assertEquals(
            setOf(
                TavroStoreNames.SETTINGS,
                TavroStoreNames.PROFILES,
                TavroStoreNames.CUSTOM_AVATARS,
            ),
            h.requestedStores.toSet(),
        )
        assertEquals(3, h.requestedStores.size)
        assertNotSame(
            h.storesByName.getValue(TavroStoreNames.SETTINGS),
            h.storesByName.getValue(TavroStoreNames.PROFILES),
        )
    }

    @Test
    fun oneSecretsInstanceSharedByContainerAndCoreStores() {
        var seenStores: CoreStores? = null
        val h = Harness(
            factories = CoreFactories(
                preferences = { seenStores = it; PreferencesImpl(it.settings, it.secrets) },
            ),
        )
        assertSame(h.secrets, h.container.secrets)
        assertTrue(h.container.core.preferences is PreferencesImpl)
        assertTrue(h.container.core.profiles is ProfileImpl)
        assertSame(h.secrets, seenStores?.secrets)
        assertSame(
            h.storesByName.getValue(TavroStoreNames.SETTINGS),
            seenStores?.settings,
        )
        assertSame(
            h.storesByName.getValue(TavroStoreNames.PROFILES),
            seenStores?.profilesStore,
        )
    }

    @Test
    fun unboundSlotsStayLoudThroughAssembledContainer() {
        val core = Harness().container.core
        assertFailsWith<NotImplementedError> { core.library }
        assertFailsWith<NotImplementedError> { core.playlists }
        assertFailsWith<NotImplementedError> { core.downloads }
        assertFailsWith<NotImplementedError> { core.sync }
        assertFailsWith<NotImplementedError> { core.plugins }
        assertFailsWith<NotImplementedError> { core.services }
    }

    @Test
    fun avatarInUseGuardFailsLoudBeforeProfilesLoad() {
        // Profiles StateFlow starts empty until loadPrefsAndProfiles();
        // the guard must throw, never return emptySet() (which would let
        // avatar save delete a file a profile is still wearing).
        val inUse = Harness().avatarInUse
        assertTrue(inUse != null)
        val error = assertFailsWith<IllegalStateException> { inUse!!() }
        assertTrue(error.message.orEmpty().contains("loadPrefsAndProfiles"))
    }

    @Test
    fun tavroDiInstallsOnceAndRequireFailsBeforeInstall() {
        TavroDi.resetForTest()
        try {
            assertFalse(TavroDi.isInstalled())
            assertFailsWith<IllegalStateException> { TavroDi.require() }
            val container = Harness().container
            TavroDi.install(container)
            assertTrue(TavroDi.isInstalled())
            assertSame(container, TavroDi.require())
            assertFailsWith<IllegalStateException> { TavroDi.install(Harness().container) }
        } finally {
            TavroDi.resetForTest()
        }
    }
}
