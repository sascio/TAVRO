// TAVRO DI — common core assembly (sascio). Compile/device UNVERIFIED.
//
// preferences/profiles are bound to the landed S2 impls; the other six
// slots keep loud TODO defaults (no impl yet — never stub them silently).
// There is deliberately no expect createTavroCore: shared also has a jvm()
// target with no SecretStore actual, so platform assembly stays in
// androidMain/iosMain and hands stores to [TavroCoreImpl] here.
//
// Caller duties (platform assembly slice, not this file):
// - Construct exactly ONE TavroCoreImpl/AppContainer per process and
//   TavroDi.install() it once; a second PreferencesImpl/ProfileImpl over
//   the same named stores would split StateFlow state.
// - settings/profilesStore must be the distinct named stores
//   (TavroStoreNames.SETTINGS / PROFILES via createNamedKeyValueStore);
//   binding both impls to one store mixes tavro_settings/tavro_profiles.
// - secrets must be the platform SecretStore (Android Keystore / iOS
//   Keychain), never a plaintext KV store. Android legacy migration stays
//   unwired (legacy = null) until its enable gates pass.
// - load() preferences and profiles before UI reads their state.
package com.tavro.di

import com.tavro.core.CustomAvatarStore
import com.tavro.core.DownloadApi
import com.tavro.core.EnumerableKeyValueStore
import com.tavro.core.LibraryApi
import com.tavro.core.PlaylistApi
import com.tavro.core.PluginAddonApi
import com.tavro.core.PreferencesApi
import com.tavro.core.PreferencesImpl
import com.tavro.core.ProfileApi
import com.tavro.core.ProfileImpl
import com.tavro.core.SecretStore
import com.tavro.core.ServicesApi
import com.tavro.core.SyncApi
import com.tavro.core.TavroCore

/** Platform stores handed to core impls; created by platform assembly. */
class CoreStores(
    /** TavroStoreNames.SETTINGS store, for [PreferencesImpl]. */
    val settings: EnumerableKeyValueStore,
    /** TavroStoreNames.PROFILES store, for [ProfileImpl]. */
    val profilesStore: EnumerableKeyValueStore,
    val secrets: SecretStore,
    val avatars: CustomAvatarStore,
    /** Platform id generator for new profiles (UUID / NSUUID). */
    val newId: () -> String,
)

/**
 * One factory per [TavroCore] API. preferences/profiles default to the
 * landed impls; unbound APIs fail loudly: an unbound API is a combine-time
 * bug, not something to silently stub (silent stubs are how the draft_*
 * parallel-store risk happened).
 */
class CoreFactories(
    val preferences: (CoreStores) -> PreferencesApi =
        { PreferencesImpl(it.settings, it.secrets) },
    val profiles: (CoreStores) -> ProfileApi =
        { ProfileImpl(it.profilesStore, it.avatars, it.newId) },
    val library: (CoreStores) -> LibraryApi = { TODO("bind at combine: LibraryApi impl") },
    val playlists: (CoreStores) -> PlaylistApi = { TODO("bind at combine: PlaylistApi impl") },
    val downloads: (CoreStores) -> DownloadApi = { TODO("bind at combine: DownloadApi impl") },
    val sync: (CoreStores) -> SyncApi = { TODO("bind at combine: SyncApi impl") },
    val plugins: (CoreStores) -> PluginAddonApi = { TODO("bind at combine: PluginAddonApi impl") },
    val services: (CoreStores) -> ServicesApi = { TODO("bind at combine: ServicesApi impl") },
)

/**
 * [TavroCore] assembled from factories; each API is a lazy singleton so
 * startup pays only for what the first screen touches.
 */
class TavroCoreImpl(
    private val stores: CoreStores,
    private val factories: CoreFactories = CoreFactories(),
) : TavroCore {
    override val preferences: PreferencesApi by lazy { factories.preferences(stores) }
    override val profiles: ProfileApi by lazy { factories.profiles(stores) }
    override val library: LibraryApi by lazy { factories.library(stores) }
    override val playlists: PlaylistApi by lazy { factories.playlists(stores) }
    override val downloads: DownloadApi by lazy { factories.downloads(stores) }
    override val sync: SyncApi by lazy { factories.sync(stores) }
    override val plugins: PluginAddonApi by lazy { factories.plugins(stores) }
    override val services: ServicesApi by lazy { factories.services(stores) }
}
