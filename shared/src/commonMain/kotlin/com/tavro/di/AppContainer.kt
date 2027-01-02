// TAVRO DI Step 2, Slice B — composition root (LOCAL staging, sascio).
// Compile/device UNVERIFIED. Manual DI: no framework (see PLAN.md).
package com.tavro.di

import com.tavro.core.SecretStore
import com.tavro.core.TavroCore
import com.tavro.ui.platform.PlatformFilePicker
import com.tavro.ui.platform.PlatformHaptic
import com.tavro.ui.platform.PlatformKeyValueStore
import com.tavro.ui.platform.PlatformOrientation
import com.tavro.ui.platform.PlatformServices

/**
 * Fakeable port over the staged `expect object PlatformServices`
 * (platform-services slice). Production delegates 1:1; tests inject
 * [com.tavro.di.FakePlatformPort]. Non-secret prefs only — secrets go
 * through [SecretStore], never [prefs] (iOS NSUserDefaults is plaintext).
 */
interface PlatformPort {
    fun shareText(subject: String?, text: String): Boolean
    fun setOrientation(orientation: PlatformOrientation): Boolean
    fun appVersionName(): String
    fun performHaptic(haptic: PlatformHaptic)
    fun openUrl(url: String): Boolean
    fun prefs(store: String): PlatformKeyValueStore
    fun filePicker(): PlatformFilePicker
}

/** Production [PlatformPort]: pure delegation, no behaviour change. */
object DefaultPlatformPort : PlatformPort {
    override fun shareText(subject: String?, text: String): Boolean =
        PlatformServices.shareText(subject, text)
    override fun setOrientation(orientation: PlatformOrientation): Boolean =
        PlatformServices.setOrientation(orientation)
    override fun appVersionName(): String = PlatformServices.appVersionName()
    override fun performHaptic(haptic: PlatformHaptic) =
        PlatformServices.performHaptic(haptic)
    override fun openUrl(url: String): Boolean = PlatformServices.openUrl(url)
    override fun prefs(store: String): PlatformKeyValueStore = PlatformServices.prefs(store)
    override fun filePicker(): PlatformFilePicker = PlatformServices.filePicker()
}

/**
 * Composition root. Built once per process at startup (Android Application /
 * iOS app delegate via the platform entry point), then handed to UI/ViewModels
 * by constructor. All app-scoped singletons are [lazy] (SYNCHRONIZED default:
 * safe from any thread on Android + iOS/Native).
 *
 * Factories are injected so the unresolved V1/V2 core-API fork and test fakes
 * never change DI code: this class depends on interfaces only.
 */
class AppContainer(
    coreFactory: () -> TavroCore,
    secretStoreFactory: () -> SecretStore,
    val platform: PlatformPort = DefaultPlatformPort,
    private val sessionFactories: SessionFactories = SessionFactories(),
) {
    /** Core APIs (preferences/profiles/library/downloads/sync/plugins/services). */
    val core: TavroCore by lazy(coreFactory)

    /** Secrets only: iOS Keychain / Android Keystore. Never log values. */
    val secrets: SecretStore by lazy(secretStoreFactory)

    private var currentSession: SessionContainer? = null

    /**
     * Profile/session scope. Calling with a new [profileId] closes the previous
     * session first, so per-profile state cannot leak across a profile switch.
     * Same id returns the live session. Main-thread only (profile switching is
     * a UI action); TODO(combine): confirm with core owner if a background
     * caller ever switches profiles.
     */
    fun session(profileId: String): SessionContainer {
        currentSession?.let { if (it.profileId == profileId && !it.isClosed) return it }
        currentSession?.close()
        return SessionContainer(profileId, this, sessionFactories)
            .also { currentSession = it }
    }

    /** Active session or null (e.g. before profile selection / after logout). */
    fun currentSessionOrNull(): SessionContainer? =
        currentSession?.takeUnless { it.isClosed }

    /** Logout: close and drop the session scope; app singletons stay alive. */
    fun clearSession() {
        currentSession?.close()
        currentSession = null
    }

    companion object // forTest(...) extension lives in commonTest/Fakes.kt
}
