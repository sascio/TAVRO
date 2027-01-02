// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure default-quality preference format pin (Wave 20).
 *
 * One persisted string under [KEY_NAME] carries the preferred stream
 * quality from onboarding and playback settings to the player and the
 * download planners. The value vocabulary is small — [AUTO], [Q_4K],
 * [Q_1080P], [Q_720P], [Q_480P] — but today every one of those names
 * is a bare literal repeated across the settings page, onboarding,
 * the preference store and the quality parsers, with nothing tying
 * the sides together: a renamed value on one side does not error, it
 * silently falls back to a default height or to "Best" on the other.
 *
 * This pin is names and format only. Height mapping, stream scoring
 * and selection, bandwidth estimation, download planning and every
 * screen decision stay with their owners; nothing here copies that
 * behaviour, and there is no host or path to copy.
 *
 * Three asymmetries are pinned so they are not flattened silently:
 *
 * - The two option lists differ
 *   ([SETTINGS_AND_ONBOARDING_OPTIONS_DIFFER]): settings offers
 *   [SETTINGS_OPTIONS] with no 4K, onboarding offers
 *   [ONBOARDING_OPTIONS] with no 480p, so neither surface can write
 *   the full vocabulary the other can.
 * - The height parser is substring-based, not exact
 *   ([HEIGHT_PARSER_IS_SUBSTRING_NOT_EXACT]): it recognises labels
 *   neither surface offers (2160, 1440, 2K, 360) and has no explicit
 *   1080 branch, so Auto, an unknown value and 1080p all land on the
 *   same fallback height, while onboarding normalisation is exact
 *   and case-sensitive membership in [ONBOARDING_OPTIONS].
 * - The batch-download vocabulary differs
 *   ([BATCH_VOCABULARY_DIFFERS]): it replaces Auto with [BATCH_BEST]
 *   and has no 4K entry, so a stored 4K preference maps to Best
 *   there instead of to a 2160 target.
 *
 * Nothing is wired to this object yet: the owners keep their current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants when the preference and its parsers move to
 * commonMain.
 */
object TavroDefaultQualityFormatPin {

    /** Persisted preference key name for the default quality value. */
    const val KEY_NAME: String = "default_quality"

    /** Adaptive value; also the fallback when nothing is stored. */
    const val AUTO: String = "Auto"

    /** Highest stored value; offered by onboarding, not settings. */
    const val Q_4K: String = "4K"

    /** Full-HD stored value, offered by both surfaces. */
    const val Q_1080P: String = "1080p"

    /** HD stored value, offered by both surfaces. */
    const val Q_720P: String = "720p"

    /** SD stored value; offered by settings, not onboarding. */
    const val Q_480P: String = "480p"

    /** Batch-download label that stands in for Auto and for 4K. */
    const val BATCH_BEST: String = "Best"

    /** Values the playback settings page can write, in list order. */
    val SETTINGS_OPTIONS: List<String> = listOf(AUTO, Q_1080P, Q_720P, Q_480P)

    /** Values onboarding can write, in list order. */
    val ONBOARDING_OPTIONS: List<String> = listOf(AUTO, Q_4K, Q_1080P, Q_720P)

    /** Batch-download labels, in list order; not stored values. */
    val BATCH_OPTIONS: List<String> = listOf(BATCH_BEST, Q_1080P, Q_720P, Q_480P)

    /** Every value either surface can store, highest first. */
    val KNOWN_VALUES: List<String> = listOf(AUTO, Q_4K, Q_1080P, Q_720P, Q_480P)

    /** Settings has no 4K, onboarding has no 480p. */
    const val SETTINGS_AND_ONBOARDING_OPTIONS_DIFFER: Boolean = true

    /** Substring height parsing vs exact onboarding normalisation. */
    const val HEIGHT_PARSER_IS_SUBSTRING_NOT_EXACT: Boolean = true

    /** Batch labels use Best and have no 4K entry. */
    const val BATCH_VOCABULARY_DIFFERS: Boolean = true

    /**
     * True when [value] is exactly one of the stored values either
     * surface can write. Case and surrounding space matter, matching
     * onboarding normalisation; the substring height parser accepts
     * more than this, which is the pinned asymmetry above.
     */
    fun isKnownValue(value: String): Boolean = value in KNOWN_VALUES

    /** True when [value] is exactly a settings-writable value. */
    fun isSettingsOption(value: String): Boolean = value in SETTINGS_OPTIONS

    /** True when [value] is exactly an onboarding-writable value. */
    fun isOnboardingOption(value: String): Boolean = value in ONBOARDING_OPTIONS

    /**
     * Returns [value] when it is a known stored value, refusing
     * anything else. The owners accept any string today and fall
     * back silently; refusing here is a wiring guard so a renamed
     * value fails at the call site instead of quietly changing the
     * preferred height, not a behaviour change to the shipped code,
     * which is not wired to this pin yet.
     */
    fun requireKnownValue(value: String): String {
        require(isKnownValue(value)) {
            "Default quality is not a known stored value"
        }
        return value
    }
}
