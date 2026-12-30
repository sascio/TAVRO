// TAVRO platform services facade — common expect surface (LOCAL staging, sascio).
// Compile/device UNVERIFIED.
//
// Scope: the NON-composable platform calls that the per-chunk composable hooks
// (components/settings/theme/player/chunk8 *Platform.kt expects in ui-push)
// cannot serve: managers and other non-composable code needing share text,
// orientation, app version, haptics, open-URL/browser, and legacy key-value
// prefs. This file deliberately does NOT redeclare those chunk expects; when
// both land, chunk hooks may delegate here or stay as-is (coordinator call at
// combine time — rewiring call sites is not part of this slice).
//
// Core managers (Preferences/Profile/Download/Plugin/...) are NOT modelled
// here and no core API is invented: they stay behind their own interfaces /
// TODO until the core widening + DI decision (COMBINE-ORDER-PLAN P0#5-7).
// PlatformKeyValueStore / PlatformFilePicker are plain common interfaces so
// that future DI can fake/inject them in tests.
package com.tavro.ui.platform

/** Requested screen orientation. [Unspecified] restores the platform default. */
enum class PlatformOrientation { Portrait, Landscape, Unspecified }

/** Haptic kinds matching the Compose HapticFeedbackType usages in ui-push. */
enum class PlatformHaptic { Tick, Confirm, LongPress }

/**
 * Named key-value store (Android: SharedPreferences(name), iOS: NSUserDefaults
 * suiteName=name — same mapping as the existing platformAuthPrefs* actuals, so
 * legacy stores such as "tavro_settings" keep their data on Android).
 *
 * NON-SECRET VALUES ONLY. Tokens, PINs and other secrets must never go through
 * this interface: iOS NSUserDefaults is plaintext (COMBINE-ORDER-PLAN P0#6);
 * secrets wait for the core PlatformStores/Keychain work.
 */
interface PlatformKeyValueStore {
    fun getString(key: String, default: String? = null): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String, default: Boolean = false): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getInt(key: String, default: Int = 0): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, default: Long = 0L): Long
    fun putLong(key: String, value: Long)
    fun contains(key: String): Boolean
    fun remove(key: String)
    fun clear()
}

/**
 * File-picker stub interface. Real picking is already expected as the
 * composable `settings.rememberPlatformFilePicker` (Android needs
 * ActivityResult launcher registration inside composition; iOS needs a
 * retained UIDocumentPicker delegate — both staged in ui-fix-prep actuals2).
 * This interface exists so non-composable callers/DI can depend on a picker
 * abstraction now; the staged actuals are unavailable stubs (see actuals)
 * until the coordinator wires delegation at combine time. [onPicked] receives
 * an opaque platform reference (content URI string / file URL string) or
 * null on cancel/unavailable — same contract as the settings expect.
 */
interface PlatformFilePicker {
    val isAvailable: Boolean
    fun pickFile(mimeTypes: List<String>, onPicked: (String?) -> Unit)
}

/**
 * Platform services facade. All calls fail soft (false / empty / no-op)
 * instead of crashing when the platform side is not ready (Android: before
 * TavroAndroidPlatform.init; iOS: no root view controller).
 *
 * Threading: share/openUrl/orientation/haptics touch UI and must be called
 * on the main thread; actuals do not hop threads (no coroutines dependency
 * is assumed here). TODO(combine): confirm main-thread dispatch convention
 * with the core/DI decision if manager callers run on IO dispatchers.
 */
expect object PlatformServices {

    /** Share plain text via the system share sheet. False if it could not be presented. */
    fun shareText(subject: String?, text: String): Boolean

    /** Request an orientation; [PlatformOrientation.Unspecified] restores default. */
    fun setOrientation(orientation: PlatformOrientation): Boolean

    /** App version name (Android versionName / iOS CFBundleShortVersionString); "" if unknown. */
    fun appVersionName(): String

    /** Fire a haptic. Enable/disable preference stays at the call site
     *  (LocalHapticFeedbackEnabled in ui-push theme/Motion.kt). */
    fun performHaptic(haptic: PlatformHaptic)

    /**
     * Open [url] in the external browser/app. Plain external open only:
     * OAuth (Custom Tabs / ASWebAuthenticationSession + callback bus) stays
     * with the existing settings/chunk8 expects, not this facade.
     * False on malformed URL or no handler.
     */
    fun openUrl(url: String): Boolean

    /** Named non-secret key-value store; see [PlatformKeyValueStore] warning. */
    fun prefs(store: String): PlatformKeyValueStore

    /** File-picker stub; see [PlatformFilePicker]. */
    fun filePicker(): PlatformFilePicker
}
