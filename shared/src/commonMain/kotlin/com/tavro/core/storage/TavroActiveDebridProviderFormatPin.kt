// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure active-debrid-provider preference format pin (Wave 23).
 *
 * One persisted string under [KEY_NAME] carries which debrid
 * provider is active. Today no shared constant ties the sides
 * together, and the two sides do not even spell the same
 * vocabulary: the integrations settings page offers lowercase
 * ids ([SETTINGS_OPTIONS]), while the core provider enum is
 * matched by its entry names ([ENUM_NAMES]) with a
 * case-insensitive name comparison and a silent fallback to
 * [ENUM_NONE]. Two of the three settings ids therefore do not
 * match any enum name — [SETTINGS_REAL_DEBRID_ID] and
 * [SETTINGS_ALL_DEBRID_ID] have no underscore where
 * [ENUM_REAL_DEBRID] and [ENUM_ALL_DEBRID] do — so a value
 * written by settings is read back as "no provider" by the
 * enum-matching consumers, with no error anywhere. Only
 * [SETTINGS_TORBOX_ID] matches its enum name ignoring case.
 * Settings also offers no "none" option at all, while the
 * stored default is [ENUM_NONE].
 *
 * This pin is names and format only. Provider selection, key
 * handling, unrestrict behaviour and labels stay with their
 * owners; nothing here copies that behaviour, carries any key
 * or credential, or copies a host or path.
 *
 * Five asymmetries are pinned so they are not flattened
 * silently:
 *
 * - Settings ids do not match enum names
 *   ([SETTINGS_IDS_DO_NOT_MATCH_ENUM_NAMES]): see above. A
 *   renamed value on either side does not error on the other;
 *   it quietly becomes [ENUM_NONE] for enum-matching readers.
 * - The settings initial value differs from the stored
 *   default ([SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT]):
 *   a missing key reads as [DEFAULT_WHEN_MISSING]
 *   ([ENUM_NONE]) and the download sheet also starts there,
 *   while the integrations view model starts at
 *   [SETTINGS_INITIAL] ([SETTINGS_REAL_DEBRID_ID]) until the
 *   stored value arrives.
 * - The setter and backup accept any string
 *   ([SETTER_AND_BACKUP_ACCEPT_ANY_STRING]): the preference
 *   setter stores its argument with no validation, and
 *   configuration backup carries the key as a raw string, so
 *   any spelling — settings id, enum name, or neither — can
 *   be what is stored.
 * - "Not NONE" checks count unrecognized values as active
 *   ([NOT_NONE_CHECKS_COUNT_UNRECOGNIZED_VALUES_AS_ACTIVE]):
 *   some readers only test the stored string against
 *   [ENUM_NONE], so a settings id that enum matching reads
 *   as [ENUM_NONE] still counts as an active provider there.
 * - Only some paths fall back to another provider
 *   ([ONLY_SOME_PATHS_FALL_BACK_TO_ANOTHER_PROVIDER]): the
 *   download resolver, when the preferred provider yields no
 *   usable key, tries the remaining providers in
 *   real-debrid, all-debrid, torbox order, while the app and
 *   player activation paths treat an unrecognized value as
 *   inactive with no fallback. The same stored value can
 *   therefore resolve through one provider on one path and
 *   through none on another.
 *
 * Nothing is wired to this object yet: the owners keep their
 * current literals and behaviour, zero change. Wiring — and
 * deciding which vocabulary wins — replaces the literals
 * with these constants when the preference, the settings
 * page and the provider enum move to commonMain.
 */
object TavroActiveDebridProviderFormatPin {

    /** Persisted preference key name for the active provider. */
    const val KEY_NAME: String = "active_debrid_provider"

    /** Settings option id for the real-debrid provider. */
    const val SETTINGS_REAL_DEBRID_ID: String = "realdebrid"

    /** Settings option id for the all-debrid provider. */
    const val SETTINGS_ALL_DEBRID_ID: String = "alldebrid"

    /** Settings option id for the torbox provider. */
    const val SETTINGS_TORBOX_ID: String = "torbox"

    /**
     * Values the integrations settings page offers, in list
     * order. There is no "none" option in this list.
     */
    val SETTINGS_OPTIONS: List<String> = listOf(
        SETTINGS_REAL_DEBRID_ID,
        SETTINGS_ALL_DEBRID_ID,
        SETTINGS_TORBOX_ID,
    )

    /** Core provider enum entry name for no provider. */
    const val ENUM_NONE: String = "NONE"

    /** Core provider enum entry name for real-debrid. */
    const val ENUM_REAL_DEBRID: String = "REAL_DEBRID"

    /** Core provider enum entry name for all-debrid. */
    const val ENUM_ALL_DEBRID: String = "ALL_DEBRID"

    /** Core provider enum entry name for torbox. */
    const val ENUM_TORBOX: String = "TORBOX"

    /**
     * Core provider enum entry names, in declaration order.
     * Enum matching compares the stored string against these
     * names ignoring case and falls back to [ENUM_NONE];
     * that matching is the owner's behaviour and is not
     * copied into this pin.
     */
    val ENUM_NAMES: List<String> = listOf(
        ENUM_NONE, ENUM_REAL_DEBRID, ENUM_ALL_DEBRID, ENUM_TORBOX,
    )

    /** Value read when the key is missing from the store. */
    const val DEFAULT_WHEN_MISSING: String = ENUM_NONE

    /** Value the integrations view model holds before collect. */
    const val SETTINGS_INITIAL: String = SETTINGS_REAL_DEBRID_ID

    /** Value the download sheet holds before collect emits. */
    const val DOWNLOAD_SHEET_INITIAL: String = ENUM_NONE

    /** Settings ids (real/all-debrid) lack the underscore the
     * enum names carry, so enum matching reads them as NONE. */
    const val SETTINGS_IDS_DO_NOT_MATCH_ENUM_NAMES: Boolean = true

    /** Settings starts at the real-debrid id; the stored
     * default and download sheet start at NONE. */
    const val SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT: Boolean =
        true

    /** The setter stores any string and backup carries the
     * key raw; neither validates against either vocabulary. */
    const val SETTER_AND_BACKUP_ACCEPT_ANY_STRING: Boolean = true

    /** Readers that only test against NONE count a settings
     * id as active even where enum matching reads NONE. */
    const val NOT_NONE_CHECKS_COUNT_UNRECOGNIZED_VALUES_AS_ACTIVE:
        Boolean = true

    /** The download resolver falls back across providers in
     * real/all/torbox order; app/player activation does not. */
    const val ONLY_SOME_PATHS_FALL_BACK_TO_ANOTHER_PROVIDER: Boolean =
        true

    /**
     * True when [value] is exactly one of [SETTINGS_OPTIONS].
     * Case and surrounding space matter here; the stored
     * setter performs no normalization, and none is copied
     * into this check.
     */
    fun isSettingsOption(value: String): Boolean =
        value in SETTINGS_OPTIONS

    /** True when [value] is exactly one of [ENUM_NAMES]. */
    fun isEnumName(value: String): Boolean = value in ENUM_NAMES

    /**
     * Returns [value] when it is a settings option, refusing
     * anything else. The shipped setter stores any string and
     * backup import restores it raw; refusing here is a
     * wiring guard so a renamed id fails at the call site
     * instead of quietly reading back as no provider, not a
     * behaviour change to the shipped code, which is not
     * wired to this pin yet.
     */
    fun requireSettingsOption(value: String): String {
        require(isSettingsOption(value)) {
            "Active debrid provider is not a settings option id"
        }
        return value
    }
}
