// TAVRO DI — shared platform-assembly body (sascio). Compile/device UNVERIFIED.
// UNWIRED: nothing calls this except the two platform wrappers, and nothing
// calls those yet. Entry-install stays HELD (Android duplicate
// "tavro_settings" DataStore delegate vs :app PreferencesRepository; iOS
// Keychain Security-framework/entitlement device gate). Landing this file
// enables neither install nor secret migration (Android legacy = null stays
// in the Android wrapper, the only place it can be passed).
//
// Why: createAndroidAppContainer / createIosAppContainer carried byte-for-
// byte the same body (avatar-store cycle lambda, distinct named stores, one
// shared secrets instance) differing only in secrets impl + id generator.
// Two copies drift: a store-name or wiring fix landing on one platform
// only is exactly how a parallel-store bug ships. The body now lives once
// here; wrappers keep only what is genuinely platform (Context register +
// Keystore legacy=null on Android, Keychain + NSUUID on iOS).
package com.tavro.di

import com.tavro.core.CorePaths
import com.tavro.core.CustomAvatarStore
import com.tavro.core.EnumerableKeyValueStore
import com.tavro.core.SecretStore
import com.tavro.core.TavroCore
import com.tavro.core.TavroStoreNames
import com.tavro.core.createCustomAvatarStore
import com.tavro.core.createNamedKeyValueStore

/**
 * Build the single process [AppContainer] from platform-supplied secrets
 * and id generator. Caller duties unchanged from the platform wrappers:
 * call exactly once, TavroDi.install() the result once, then
 * core.loadPrefsAndProfiles() before UI reads state. A second container
 * over the same named stores would split StateFlow state.
 *
 * Invariants pinned here (previously only documented in both wrappers):
 * - settings/profiles/avatar-recents are the three DISTINCT named stores
 *   ([TavroStoreNames]); binding two impls to one store mixes
 *   tavro_settings/tavro_profiles.
 * - One [secrets] instance is shared by AppContainer.secrets and
 *   CoreStores.secrets; secrets never go through a named KV store.
 * - The other six TavroCore slots keep CoreFactories loud TODO defaults
 *   (DI binding S6a held; never stub them here).
 *
 * [namedStore]/[avatarStore] default to the platform expect actuals and
 * exist only so commonTest can assert the wiring without opening real
 * DataStore/NSUserDefaults/Keychain state. Production wrappers must not
 * override them.
 */
internal fun assembleAppContainer(
    paths: CorePaths,
    secrets: SecretStore,
    newId: () -> String,
    factories: CoreFactories = CoreFactories(),
    namedStore: (CorePaths, String) -> EnumerableKeyValueStore =
        ::createNamedKeyValueStore,
    avatarStore: (
        CorePaths,
        EnumerableKeyValueStore,
        () -> Set<String>,
    ) -> CustomAvatarStore = ::createCustomAvatarStore,
): AppContainer {
    check(
        setOf(
            TavroStoreNames.SETTINGS,
            TavroStoreNames.PROFILES,
            TavroStoreNames.CUSTOM_AVATARS,
        ).size == 3,
    ) { "TavroStoreNames must stay three distinct stores" }
    var coreRef: TavroCore? = null
    val avatars = avatarStore(
        paths,
        namedStore(paths, TavroStoreNames.CUSTOM_AVATARS),
    ) { inUseAvatarFileNames(coreRef) }
    val core = TavroCoreImpl(
        CoreStores(
            settings = namedStore(paths, TavroStoreNames.SETTINGS),
            profilesStore = namedStore(paths, TavroStoreNames.PROFILES),
            secrets = secrets,
            avatars = avatars,
            newId = newId,
        ),
        factories,
    )
    coreRef = core
    return AppContainer(coreFactory = { core }, secretStoreFactory = { secrets })
}
