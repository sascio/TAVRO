// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure preferred-language preference format pin (Wave 21).
 *
 * Two persisted strings under [AUDIO_KEY_NAME] and
 * [SUBTITLE_KEY_NAME] carry the preferred audio and subtitle
 * language from playback settings to the player. Today no shared
 * constant ties the sides together: the settings page keeps its own
 * option list, the player keeps two more lists of its own, and the
 * preference setters only trim — they validate nothing. A renamed
 * or mistyped code on one side does not error; it silently matches
 * no track on the other and the automatic fallback takes over.
 *
 * This pin is names and format only. Language matching, alias
 * handling, labels and every track-selection decision stay with
 * their owners; nothing here copies that behaviour, and there is
 * no host or path to copy.
 *
 * Three asymmetries are pinned so they are not flattened silently:
 *
 * - The automatic sentinel differs by side
 *   ([BLANK_VS_AUTO_OFF_SENTINELS_DIFFER]): settings writes
 *   [AUTO_STORED] (blank) for automatic and reset writes blank too,
 *   while the player lists spell it [PLAYER_AUTO] and, for
 *   subtitles only, [PLAYER_OFF]. Settings can write neither
 *   player sentinel, and the player lists have no blank entry.
 * - The vocabularies differ
 *   ([SETTINGS_AND_PLAYER_VOCABULARIES_DIFFER]): settings offers
 *   [SETTINGS_OPTIONS] — one list shared by audio and subtitle —
 *   including eight codes the player lists do not carry
 *   ([SETTINGS_ONLY_CODES]), while the player lists carry
 *   [PLAYER_ONLY_CODES] settings never offers, and the player
 *   subtitle list has an off entry the audio list lacks.
 * - Regional codes exist only in settings
 *   ([REGIONAL_CODES_ONLY_IN_SETTINGS]): settings writes
 *   [PORTUGUESE_BRAZIL] and [CHINESE_SIMPLIFIED] where the player
 *   lists carry only the base codes, so exact membership differs
 *   even where the language is the same.
 *
 * Nothing is wired to this object yet: the owners keep their
 * current literals and behaviour, zero change. Wiring replaces the
 * literals with these constants when the preferences and the
 * player language lists move to commonMain.
 */
object TavroPreferredLanguageFormatPin {

    /** Persisted preference key name for the preferred audio language. */
    const val AUDIO_KEY_NAME: String = "preferred_audio_language"

    /** Persisted preference key name for the preferred subtitle language. */
    const val SUBTITLE_KEY_NAME: String = "preferred_subtitle_language"

    /** Automatic value as settings stores it: blank, also the default. */
    const val AUTO_STORED: String = ""

    /** Automatic sentinel in the player language lists; never stored. */
    const val PLAYER_AUTO: String = "auto"

    /** Off sentinel in the player subtitle list; never stored. */
    const val PLAYER_OFF: String = "off"

    /** Regional Portuguese code only the settings list writes. */
    const val PORTUGUESE_BRAZIL: String = "pt-BR"

    /** Regional Chinese code only the settings list writes. */
    const val CHINESE_SIMPLIFIED: String = "zh-CN"

    /**
     * Codes the playback settings page can write, in list order.
     * One list serves both the audio and the subtitle preference.
     */
    val SETTINGS_OPTIONS: List<String> = listOf(
        AUTO_STORED, "en", "hi", "ja", "ko", "es", "fr", "de",
        PORTUGUESE_BRAZIL, "it", "ru", "ar", CHINESE_SIMPLIFIED,
        "ta", "ml", "te", "kn", "bn", "mr", "ur", "nl", "tr",
    )

    /** Codes in the player audio language list, in list order. */
    val PLAYER_AUDIO_OPTIONS: List<String> = listOf(
        "en", PLAYER_AUTO, "hi", "es", "fr", "de", "ja", "ko",
        "zh", "pt", "it", "ru", "ar", "tr", "id",
    )

    /** Codes in the player subtitle language list, in list order. */
    val PLAYER_SUBTITLE_OPTIONS: List<String> = listOf(
        "en", PLAYER_OFF, PLAYER_AUTO, "hi", "es", "fr", "de", "ja",
        "ko", "zh", "pt", "it", "ru", "ar", "tr", "id",
    )

    /** Language codes settings offers that no player list carries. */
    val SETTINGS_ONLY_CODES: List<String> =
        listOf("ta", "ml", "te", "kn", "bn", "mr", "ur", "nl")

    /** Codes the player lists carry that settings never offers. */
    val PLAYER_ONLY_CODES: List<String> =
        listOf(PLAYER_AUTO, PLAYER_OFF, "zh", "pt", "id")

    /** Settings stores blank for automatic; player lists say auto/off. */
    const val BLANK_VS_AUTO_OFF_SENTINELS_DIFFER: Boolean = true

    /** One shared settings list vs two different player lists. */
    const val SETTINGS_AND_PLAYER_VOCABULARIES_DIFFER: Boolean = true

    /** pt-BR and zh-CN are settings-only; player lists use pt and zh. */
    const val REGIONAL_CODES_ONLY_IN_SETTINGS: Boolean = true

    /**
     * True when [value] is exactly one of the codes settings can
     * write. Case and surrounding space matter here; the stored
     * setters trim before writing, which is the owners' behaviour
     * and is not copied into this check.
     */
    fun isSettingsOption(value: String): Boolean = value in SETTINGS_OPTIONS

    /** True when [value] is exactly a player audio-list code. */
    fun isPlayerAudioOption(value: String): Boolean =
        value in PLAYER_AUDIO_OPTIONS

    /** True when [value] is exactly a player subtitle-list code. */
    fun isPlayerSubtitleOption(value: String): Boolean =
        value in PLAYER_SUBTITLE_OPTIONS

    /**
     * Returns [value] when it is a settings-writable code, refusing
     * anything else. The owners accept any string today (trim only)
     * and an unknown code silently matches no track; refusing here
     * is a wiring guard so a renamed code fails at the call site
     * instead of quietly losing the preference, not a behaviour
     * change to the shipped code, which is not wired to this pin
     * yet.
     */
    fun requireSettingsOption(value: String): String {
        require(isSettingsOption(value)) {
            "Preferred language is not a settings-writable code"
        }
        return value
    }
}
