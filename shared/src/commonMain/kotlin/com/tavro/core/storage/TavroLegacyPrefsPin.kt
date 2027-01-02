// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure legacy SharedPreferences layout pin (Storage Wave 15).
 *
 * Wave 9 pinned the three DataStore files. The other half of the
 * on-device key-value layout was never pinned: eleven legacy
 * SharedPreferences stores, opened from thirty call sites, every
 * one private-mode. Their names are scattered as literals and
 * per-owner constants across `:app` and `:core`, so the storage
 * slice that replaces them on iOS (user-defaults suites or an owned
 * store) had no single list to reproduce — a renamed or dropped
 * store silently resets whatever it held (launch counter, locale,
 * profile selection, pairing, auth verifier state) instead of
 * reading it.
 *
 * This pin is names and placement only. Keys, value types and
 * defaults stay with each store's owner file and are deliberately
 * not copied here, so there is no second copy to drift; the wiring
 * slice reads them from the owners when it migrates each store.
 *
 * Two asymmetries are pinned so they are not flattened silently:
 *
 * - Backup treatment splits the eleven: the two auth stores in
 *   [BACKUP_EXCLUDED_NAMES] are excluded from cloud backup and
 *   device transfer in both backup rule files, while the other
 *   nine stores stay backup-eligible today. If a security review
 *   moves any store across that line, that change wins and this
 *   pin is updated with it; the pin must never be used to widen
 *   what leaves the device.
 * - [SETTINGS_NAME] collides with the Wave 9 DataStore store of
 *   the same name. They are different files
 *   (`shared_prefs/tavro_settings.xml` here versus
 *   `datastore/tavro_settings.preferences_pb` there) with opposite
 *   backup treatment: this legacy store is backup-eligible, the
 *   DataStore file is excluded. Merging them by name would mix
 *   onboarding/locale flags with session state.
 *
 * Nothing is wired to this object yet: every owner keeps its
 * current literal or constant and behaviour, zero change. Wiring
 * replaces the literals with these constants store by store.
 */
object TavroLegacyPrefsPin {

    /** Launch-session counter store, opened at startup. */
    const val SESSION_NAME: String = "tavro_session"

    /**
     * Legacy settings store (onboarding and locale flags). Same
     * name as the Wave 9 DataStore store, different file — see the
     * class note. Never merge the two by name.
     */
    const val SETTINGS_NAME: String = "tavro_settings"

    /** Smart-cache maintenance bookkeeping store. */
    const val SMART_CACHE_NAME: String = "smart_cache_prefs"

    /** Typography sync store, read synchronously at startup. */
    const val TYPOGRAPHY_SYNC_NAME: String = "tavro_typography_sync"

    /** Recent custom-avatar selection store. */
    const val CUSTOM_AVATARS_NAME: String = "tavro_custom_avatars"

    /** User-profile selection store. */
    const val PROFILES_NAME: String = "tavro_profiles"

    /** Crash-reporting opt-in and install-hash store. */
    const val TELEMETRY_NAME: String = "tavro_telemetry"

    /** Paired-TV companion store. */
    const val TV_COMPANION_NAME: String = "tv_companion_prefs"

    /** P2P streaming settings store, the one store owned in `:core`. */
    const val P2P_SETTINGS_NAME: String = "p2p_settings"

    /** Trakt auth store. Backup-excluded, see [BACKUP_EXCLUDED_NAMES]. */
    const val TRAKT_AUTH_NAME: String = "trakt_auth_prefs"

    /** Simkl auth store. Backup-excluded, see [BACKUP_EXCLUDED_NAMES]. */
    const val SIMKL_AUTH_NAME: String = "simkl_auth_prefs"

    /** Every pinned store name, in the order declared above. */
    val allNames: List<String> = listOf(
        SESSION_NAME,
        SETTINGS_NAME,
        SMART_CACHE_NAME,
        TYPOGRAPHY_SYNC_NAME,
        CUSTOM_AVATARS_NAME,
        PROFILES_NAME,
        TELEMETRY_NAME,
        TV_COMPANION_NAME,
        P2P_SETTINGS_NAME,
        TRAKT_AUTH_NAME,
        SIMKL_AUTH_NAME,
    )

    /**
     * The only stores excluded from cloud backup and device
     * transfer today, in both backup rule files. The other nine
     * stores in [allNames] are backup-eligible; that split is
     * pinned as-is, not endorsed — a security change to it wins
     * over this pin.
     */
    val BACKUP_EXCLUDED_NAMES: List<String> = listOf(TRAKT_AUTH_NAME, SIMKL_AUTH_NAME)

    /** Every store is opened private-mode today; none is world-readable. */
    const val PRIVATE_MODE_ONLY: Boolean = true

    /**
     * [SETTINGS_NAME] is the same string as the Wave 9 DataStore
     * settings name, but a different file with opposite backup
     * treatment. Pinned so name-based migration cannot merge them.
     */
    const val SETTINGS_NAME_COLLIDES_WITH_DATASTORE: Boolean = true

    // Store names are code constants, never user input. The strict
    // shape is the traversal pin: no separator, dot segment, blank
    // or whitespace can reach the path. A future store whose name
    // does not fit must widen this consciously, with its pin test.
    private val namePattern = Regex("[a-z][a-z0-9_]*")

    /** True when [name] is one of the eleven pinned stores. */
    fun isKnownStore(name: String): Boolean = name in allNames

    /** True when [name] is backup-excluded today (the two auth stores). */
    fun isBackupExcluded(name: String): Boolean = name in BACKUP_EXCLUDED_NAMES

    /** `shared_prefs/<name>.xml`, relative to the app data directory. */
    fun relativePath(name: String): String {
        require(namePattern.matches(name)) { "Invalid legacy prefs name: $name" }
        return "shared_prefs/$name.xml"
    }

    /**
     * Absolute pinned path under [baseDirectory] (Android app data
     * directory, or the iOS equivalent the wiring slice chooses).
     * The base is platform-supplied and trusted; only its trailing
     * separators are normalised.
     */
    fun pathUnder(baseDirectory: String, name: String): String {
        require(baseDirectory.isNotBlank()) { "Legacy prefs base directory must not be blank" }
        return "${baseDirectory.trimEnd('/')}/${relativePath(name)}"
    }

    /**
     * The colliding settings files, legacy first: this pin's
     * `shared_prefs/tavro_settings.xml` and Wave 9's DataStore
     * path, referenced from its owner pin rather than copied, so
     * the pair can never drift into looking like one file.
     */
    fun collidingSettingsPaths(): Pair<String, String> =
        relativePath(SETTINGS_NAME) to
            TavroDataStorePaths.relativePath(TavroDataStorePaths.SETTINGS_NAME)
}
