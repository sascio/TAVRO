// Expert B guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// CoreAssembly loud-TODO locks: preferences/profiles default to the landed
// impls; the other six slots MUST keep failing loudly (NotImplementedError
// naming the API) until their real impl binds at combine. Silently stubbing
// any of them is the draft_* parallel-store failure mode. DI binding S6a
// and entry install stay held; this test binds nothing new.
package com.tavro.di

import com.tavro.core.CustomAvatarStore
import com.tavro.core.EnumerableKeyValueStore
import com.tavro.core.PreferencesImpl
import com.tavro.core.ProfileImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CoreAssemblyTest {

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

    private fun stores() = CoreStores(
        settings = FakeEnumerableStore(),
        profilesStore = FakeEnumerableStore(),
        secrets = FakeSecretStore(), // com.tavro.di fake from Fakes.kt
        avatars = FakeAvatarStore(),
        newId = { "id-1" },
    )

    @Test
    fun preferencesAndProfilesDefaultToLandedImpls() {
        val factories = CoreFactories()
        assertTrue(factories.preferences(stores()) is PreferencesImpl)
        assertTrue(factories.profiles(stores()) is ProfileImpl)
    }

    @Test
    fun unboundSlotsFailLoudlyNamingTheApi() {
        val factories = CoreFactories()
        val s = stores()
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.library(s) }
                .message.orEmpty().contains("LibraryApi"),
        )
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.playlists(s) }
                .message.orEmpty().contains("PlaylistApi"),
        )
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.downloads(s) }
                .message.orEmpty().contains("DownloadApi"),
        )
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.sync(s) }
                .message.orEmpty().contains("SyncApi"),
        )
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.plugins(s) }
                .message.orEmpty().contains("PluginAddonApi"),
        )
        assertTrue(
            assertFailsWith<NotImplementedError> { factories.services(s) }
                .message.orEmpty().contains("ServicesApi"),
        )
    }

    @Test
    fun coreImplIsLazyAndSingletonPerApi() {
        var preferenceBuilds = 0
        val factories = CoreFactories(
            preferences = { preferenceBuilds++; PreferencesImpl(it.settings, it.secrets) },
        )
        // Constructing the core must not build anything (and must not trip
        // the six loud TODOs) until an API is actually touched.
        val core = TavroCoreImpl(stores(), factories)
        assertEquals(0, preferenceBuilds)
        val first = core.preferences
        assertSame(first, core.preferences)
        assertEquals(1, preferenceBuilds)
    }

    @Test
    fun coreImplUnboundApiThrowsOnAccessNotOnConstruction() {
        val core = TavroCoreImpl(stores())
        assertTrue(core.preferences is PreferencesImpl)
        assertTrue(core.profiles is ProfileImpl)
        assertFailsWith<NotImplementedError> { core.library }
        assertFailsWith<NotImplementedError> { core.playlists }
        assertFailsWith<NotImplementedError> { core.downloads }
        assertFailsWith<NotImplementedError> { core.sync }
        assertFailsWith<NotImplementedError> { core.plugins }
        assertFailsWith<NotImplementedError> { core.services }
    }
}
