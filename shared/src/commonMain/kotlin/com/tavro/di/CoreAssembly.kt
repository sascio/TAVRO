// TAVRO DI Step 2, Slice B — createTavroCore assembly (LOCAL staging, sascio).
// Compile/device UNVERIFIED.
//
// The expect already staged in core-extraction/CoreServices.kt:
//   expect fun createTavroCore(paths: CorePaths): TavroCore   (com.tavro.core)
// This file is the common assembly both platform actuals delegate to, so the
// android/ios actuals stay thin (paths + platform stores only) and the V1/V2
// fork is resolved in exactly one place: [CoreFactories] binding at combine.
package com.tavro.di

import com.tavro.core.CustomAvatarStore
import com.tavro.core.DownloadApi
import com.tavro.core.KeyValueStore
import com.tavro.core.LibraryApi
import com.tavro.core.PlaylistApi
import com.tavro.core.PluginAddonApi
import com.tavro.core.PreferencesApi
import com.tavro.core.ProfileApi
import com.tavro.core.SecretStore
import com.tavro.core.ServicesApi
import com.tavro.core.SyncApi
import com.tavro.core.TavroCore

/** Platform stores handed to core impls; created by each platform actual. */
class CoreStores(
    val keyValue: KeyValueStore,
    val secrets: SecretStore,
    val avatars: CustomAvatarStore,
)

/**
 * One factory per [TavroCore] API. Defaults fail loudly: an unbound API is a
 * combine-time bug, not something to silently stub (silent stubs are how the
 * draft_* parallel-store risk happened). Coordinator binds real impls here
 * after the V1/V2 unification; DI code does not change.
 */
class CoreFactories(
    val preferences: (CoreStores) -> PreferencesApi = { TODO("bind at combine: PreferencesApi impl") },
    val profiles: (CoreStores) -> ProfileApi = { TODO("bind at combine: ProfileApi impl") },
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
