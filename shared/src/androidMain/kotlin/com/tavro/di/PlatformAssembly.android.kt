// TAVRO DI — Android platform assembly (sascio). Compile/device UNVERIFIED.
// UNWIRED: nothing calls this yet. Entry-install is a separate gate:
// before any Application/Activity calls this, the duplicate
// "tavro_settings" DataStore delegate in :app (PreferencesRepository)
// must be removed/shared, or two DataStore instances on one file crash.
// Legacy secret migration stays OFF (legacy = null) until its enable
// gates pass; landing this file does not enable migration.
package com.tavro.di

import android.content.Context
import com.tavro.core.CorePaths
import com.tavro.core.KeystoreSecretStore
import com.tavro.core.TavroCore
import com.tavro.core.TavroStoreNames
import com.tavro.core.createCustomAvatarStore
import com.tavro.core.createNamedKeyValueStore
import com.tavro.core.registerTavroAndroidContext
import java.util.UUID

/**
 * Build the single process AppContainer. Caller duties: call exactly
 * once, TavroDi.install() the result once, then
 * core.loadPrefsAndProfiles() before UI reads state. A second container
 * over the same named stores would split StateFlow state.
 *
 * One secrets instance is shared by AppContainer.secrets and
 * CoreStores.secrets; preferences/profiles use the distinct named
 * stores. The other six TavroCore slots keep loud TODO defaults.
 */
fun createAndroidAppContainer(paths: CorePaths, context: Context): AppContainer {
    registerTavroAndroidContext(context)
    val secrets = KeystoreSecretStore(context.applicationContext, legacy = null)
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
            newId = { UUID.randomUUID().toString() },
        ),
    )
    coreRef = core
    return AppContainer(coreFactory = { core }, secretStoreFactory = { secrets })
}
