// TAVRO DI — iOS platform assembly (sascio). Compile/device UNVERIFIED.
// UNWIRED: nothing calls this yet. Entry-install is a separate gate:
// Swift shell must supply CorePaths (filesDir = app Documents), link the
// Security framework and verify the keychain-access-groups entitlement
// on device before install. Secrets go to Keychain only, never
// NSUserDefaults.
package com.tavro.di

import com.tavro.core.CorePaths
import com.tavro.core.KeychainSecretStore
import com.tavro.core.TavroCore
import com.tavro.core.TavroStoreNames
import com.tavro.core.createCustomAvatarStore
import com.tavro.core.createNamedKeyValueStore
import platform.Foundation.NSUUID

/**
 * Build the single process AppContainer. Caller duties: call exactly
 * once, TavroDi.install() the result once, then
 * core.loadPrefsAndProfiles() before UI reads state. A second container
 * over the same named stores would split StateFlow state.
 *
 * One secrets instance is shared by AppContainer.secrets and
 * CoreStores.secrets; preferences/profiles use the distinct named
 * stores. The other six TavroCore slots keep loud TODO defaults.
 * NSUUID().UUIDString spelling follows earlier staging; CI verifies.
 */
fun createIosAppContainer(paths: CorePaths): AppContainer {
    val secrets = KeychainSecretStore()
    var coreRef: TavroCore? = null
    val avatars = createCustomAvatarStore(
        paths,
        createNamedKeyValueStore(paths, TavroStoreNames.CUSTOM_AVATARS),
    ) { inUseAvatarFileNames(coreRef) }
    val core = TavroCoreImpl(
        CoreStores(
            settings = createNamedKeyValueStore(paths, TavroStoreNames.SETTINGS),
            profilesStore = createNamedKeyValueStore(paths, TavroStoreNames.PROFILES),
            secrets = secrets,
            avatars = avatars,
            newId = { NSUUID().UUIDString },
        ),
    )
    coreRef = core
    return AppContainer(coreFactory = { core }, secretStoreFactory = { secrets })
}
