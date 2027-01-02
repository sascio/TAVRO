// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure subtitle-mode preference format pin (Wave 22).
 *
 * One persisted string under [KEY_NAME] carries the subtitle
 * selection mode from playback settings to the player. Today no
 * shared constant or enum ties the sides together: the settings
 * page keeps its own option list, the preference setter keeps its
 * own valid set, and the player matches the literals in its own
 * `when` branches. The setter does validate (trim, uppercase,
 * valid-set check, invalid falls back to [OFF]), so drift is
 * caught at that one write path — but every other side still
 * spells the four values itself, and a renamed value on one side
 * does not error on the others.
 *
 * This pin is names and format only. Subtitle selection, language
 * matching, labels and the setter's normalization stay with their
 * owners; nothing here copies that behaviour, and there is no
 * host or path to copy.
 *
 * Four asymmetries are pinned so they are not flattened silently:
 *
 * - The settings initial value differs from the stored default
 *   ([SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT]): a missing
 *   key reads as [DEFAULT_WHEN_MISSING], the player starts at
 *   [PLAYER_INITIAL] and reset writes [RESET_VALUE] — all
 *   [FIRST_AVAILABLE] — while the settings view model starts at
 *   [SETTINGS_INITIAL] ([OFF]) until the stored value arrives.
 * - Blank is only mapped to off in the player
 *   ([BLANK_PASSES_THROUGH_PREFS_BUT_PLAYER_MAPS_TO_OFF]): the
 *   preference flow emits a stored blank as-is, so settings shows
 *   no matching option, while the player collects it as [OFF].
 *   The setter never stores blank; it writes [OFF] instead.
 * - Backup import bypasses setter validation
 *   ([BACKUP_IMPORT_BYPASSES_SETTER_VALIDATION]): export and
 *   import carry the raw string under the same [KEY_NAME], and
 *   import writes it back without the setter's trim, uppercase
 *   or valid-set check.
 * - An unknown value behaves as first-available in the player
 *   ([UNKNOWN_VALUE_BEHAVES_AS_FIRST_AVAILABLE_IN_PLAYER]):
 *   [FIRST_AVAILABLE] has no explicit player branch — it is the
 *   `else` — so any unrecognized stored value (for example one
 *   that arrived through backup import) selects like
 *   [FIRST_AVAILABLE], even though the setter maps unknown input
 *   to [OFF] and settings shows no matching option for it.
 *
 * The same literal is also the settings-search entry id
 * ([SETTINGS_SEARCH_ID]); the two namespaces are separate, so
 * renaming one does not rename the other.
 *
 * Nothing is wired to this object yet: the owners keep their
 * current literals and behaviour, zero change. Wiring replaces
 * the literals with these constants when the preferences, the
 * settings page and the player mode handling move to commonMain.
 */
object TavroSubtitleModeFormatPin {

    /** Persisted preference key name for the subtitle mode. */
    const val KEY_NAME: String = "subtitle_mode"

    /** Settings-search entry id; same literal, separate namespace. */
    const val SETTINGS_SEARCH_ID: String = "subtitle_mode"

    /** Never show subtitles automatically. */
    const val OFF: String = "OFF"

    /** Match the preferred subtitle language. */
    const val PREFERRED_LANGUAGE: String = "PREFERRED_LANGUAGE"

    /** Match the audio/original language. */
    const val ORIGINAL_LANGUAGE: String = "ORIGINAL_LANGUAGE"

    /** Any subtitle when none is chosen; the pre-existing default. */
    const val FIRST_AVAILABLE: String = "FIRST_AVAILABLE"

    /**
     * Values the preference setter accepts, in its valid-set
     * order. Anything else is stored as [OFF] by the setter;
     * that normalization is the owner's behaviour and is not
     * copied into this pin.
     */
    val VALID_VALUES: List<String> = listOf(
        OFF, PREFERRED_LANGUAGE, ORIGINAL_LANGUAGE, FIRST_AVAILABLE,
    )

    /**
     * Values the playback settings page offers, in list order.
     * Same four values as [VALID_VALUES], different order:
     * [FIRST_AVAILABLE] first, [OFF] last.
     */
    val SETTINGS_OPTIONS: List<String> = listOf(
        FIRST_AVAILABLE, PREFERRED_LANGUAGE, ORIGINAL_LANGUAGE, OFF,
    )

    /** Value read when the key is missing from the store. */
    const val DEFAULT_WHEN_MISSING: String = FIRST_AVAILABLE

    /** Value settings reset-to-defaults writes. */
    const val RESET_VALUE: String = FIRST_AVAILABLE

    /** Value the player holds before the stored mode arrives. */
    const val PLAYER_INITIAL: String = FIRST_AVAILABLE

    /** Value the settings view model holds before collect emits. */
    const val SETTINGS_INITIAL: String = OFF

    /** Value the setter stores for input outside [VALID_VALUES]. */
    const val INVALID_SETTER_FALLBACK: String = OFF

    /** Value the player substitutes for a stored blank. */
    const val BLANK_PLAYER_FALLBACK: String = OFF

    /** Settings starts at OFF; stored default/reset/player start
     * at FIRST_AVAILABLE. */
    const val SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT: Boolean = true

    /** Blank flows through preferences as-is; only the player
     * maps it to OFF. */
    const val BLANK_PASSES_THROUGH_PREFS_BUT_PLAYER_MAPS_TO_OFF: Boolean = true

    /** Backup import writes the raw string, skipping the setter's
     * trim/uppercase/valid-set check. */
    const val BACKUP_IMPORT_BYPASSES_SETTER_VALIDATION: Boolean = true

    /** FIRST_AVAILABLE is the player's else branch, so unknown
     * stored values select like FIRST_AVAILABLE there. */
    const val UNKNOWN_VALUE_BEHAVES_AS_FIRST_AVAILABLE_IN_PLAYER: Boolean = true

    /**
     * True when [value] is exactly one of [VALID_VALUES]. Case
     * and surrounding space matter here; the stored setter trims
     * and uppercases before writing, which is the owner's
     * behaviour and is not copied into this check.
     */
    fun isValidMode(value: String): Boolean = value in VALID_VALUES

    /** True when [value] is exactly a settings-offered option. */
    fun isSettingsOption(value: String): Boolean = value in SETTINGS_OPTIONS

    /**
     * Returns [value] when it is a valid mode, refusing anything
     * else. The shipped setter maps unknown input to [OFF] and
     * backup import stores it raw; refusing here is a wiring
     * guard so a renamed value fails at the call site instead of
     * quietly changing selection, not a behaviour change to the
     * shipped code, which is not wired to this pin yet.
     */
    fun requireValidMode(value: String): String {
        require(isValidMode(value)) {
            "Subtitle mode is not a valid stored value"
        }
        return value
    }
}
