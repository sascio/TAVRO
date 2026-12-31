// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure DataStore path pin (Storage Wave 9, first slice).
 *
 * The three existing stores are created today by the Android
 * `preferencesDataStore(name = ...)` delegate in `:app`:
 *
 * - [SETTINGS_NAME] in `PreferencesRepository.kt`
 * - [GIFTS_NAME] in `GiftManager.kt`
 * - [AI_VAULT_NAME] in `GeminiKeyVault.kt`
 *
 * That delegate puts each file at
 * `filesDir/datastore/<name>.preferences_pb`. Those three paths are
 * therefore pinned: when the KMP slice replaces the delegate with
 * `PreferenceDataStoreFactory.createWithPath`, it must be handed
 * exactly [pathUnder] of the platform files directory (Android
 * `filesDir`, iOS Application Support), or existing settings, gift
 * state and vault contents are silently reset instead of read.
 *
 * This slice is deliberately only the pure part: no catalog entry,
 * no DataStore dependency and no delegate change. The delegates stay
 * the single creation point per store until the catalog slice lands
 * (Expert-owned), at which point they are replaced — not duplicated —
 * by one singleton `createWithPath` per store using these paths,
 * proven by a delegate-written `.preferences_pb` round-trip fixture
 * per store and an install-over device check. A second instance for
 * the same file must never be created.
 */
object TavroDataStorePaths {

    const val SETTINGS_NAME: String = "tavro_settings"
    const val GIFTS_NAME: String = "tavro_gifts"
    const val AI_VAULT_NAME: String = "tavro_ai_vault"

    /** Every pinned store name, in creation-owner order above. */
    val allNames: List<String> = listOf(SETTINGS_NAME, GIFTS_NAME, AI_VAULT_NAME)

    // Store names are code constants, never user input. The strict
    // shape is the traversal pin: no separator, dot segment, blank or
    // whitespace can reach the path. A future store whose name does
    // not fit must widen this consciously, with its pin test.
    private val namePattern = Regex("[a-z][a-z0-9_]*")

    /** `datastore/<name>.preferences_pb`, relative to the files dir. */
    fun relativePath(name: String): String {
        require(namePattern.matches(name)) { "Invalid DataStore name: $name" }
        return "datastore/$name.preferences_pb"
    }

    /**
     * Absolute pinned path under [baseDirectory] (Android `filesDir`
     * or iOS Application Support). The base is platform-supplied and
     * trusted; only its trailing separators are normalised so the
     * result is always exactly `<base>/datastore/<name>.preferences_pb`.
     */
    fun pathUnder(baseDirectory: String, name: String): String {
        require(baseDirectory.isNotBlank()) { "DataStore base directory must not be blank" }
        val base = baseDirectory.trimEnd('/')
        return "$base/${relativePath(name)}"
    }
}
