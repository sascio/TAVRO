// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure playback-buffer-size preference format pin (Wave 24).
 *
 * One persisted integer under [KEY_NAME] carries the forward
 * buffer size in megabytes. Today no shared constant ties the
 * sides together: the settings page spells the selectable
 * options ([SETTINGS_OPTIONS]), the preferences companion
 * spells a device-memory cap in a different vocabulary
 * ([RAM_CAPS_MB]), the player silently clamps whatever was
 * stored into [PLAYER_CLAMP_MIN_MB]..[PLAYER_CLAMP_MAX_MB] and
 * then applies its own memory byte cap
 * ([PLAYER_LOW_RAM_BYTE_CAP_MB] / [PLAYER_HIGH_RAM_BYTE_CAP_MB]),
 * and the settings preview maps the same value over yet
 * another range ([PREVIEW_PROGRESS_MIN_MB]..
 * [PREVIEW_PROGRESS_MAX_MB]). A value renamed or re-ranged on
 * one side does not error on the others; it quietly becomes a
 * different buffer, a disabled option, or a preview that does
 * not match playback.
 *
 * This pin is names and format only. Load-control behaviour,
 * memory probing and labels stay with their owners; nothing
 * here copies that behaviour or carries a host or path.
 *
 * Five asymmetries are pinned so they are not flattened
 * silently:
 *
 * - The 75 MB option is never a memory cap
 *   ([OPTION_75_IS_NEVER_A_RAM_CAP]): settings offers
 *   [SETTINGS_OPTIONS] but the memory cap only ever returns
 *   [RAM_CAPS_MB], so on a mid-memory device the 75 MB option
 *   is shown disabled while the player's clamp would accept
 *   a stored 75 as-is.
 * - The setter and backup accept any integer, and sync does
 *   not carry the key at all
 *   ([SETTER_AND_BACKUP_ACCEPT_ANY_INT_SYNC_OMITS_KEY]): the
 *   preference and view-model setters store their argument
 *   with no validation, configuration backup carries the key
 *   as a raw integer, and the syncable-settings export/import
 *   lists omit it entirely, so a restored or hand-edited
 *   value can be any integer and a synced device keeps
 *   whatever it already had.
 * - The player silently clamps the stored value
 *   ([PLAYER_SILENTLY_CLAMPS_STORED_VALUE]): playback reads
 *   the stored integer and clamps it into
 *   [PLAYER_CLAMP_MIN_MB]..[PLAYER_CLAMP_MAX_MB] for both the
 *   requested bytes and the duration scale, so an
 *   out-of-range stored value plays at the nearest bound
 *   with no error, while settings may show no option
 *   selected for that same value.
 * - The memory caps differ between settings and player
 *   ([RAM_CAPS_DIFFER_BETWEEN_SETTINGS_AND_PLAYER]): settings
 *   caps by total memory in whole gigabytes
 *   ([RAM_CAP_LOW_MAX_GB] / [RAM_CAP_MID_MAX_GB] thresholds
 *   giving [RAM_CAPS_MB]), while the player caps requested
 *   bytes at [PLAYER_LOW_RAM_BYTE_CAP_MB] or
 *   [PLAYER_HIGH_RAM_BYTE_CAP_MB] by a different test
 *   (memory class at least
 *   [PLAYER_HIGH_RAM_MEMORY_CLASS_MIN] or total memory over
 *   [PLAYER_HIGH_RAM_TOTAL_MB_OVER] MB), and its duration
 *   scale is taken from the clamped request, not from the
 *   byte-capped result. The same stored value can therefore
 *   be selectable, byte-capped and duration-scaled by three
 *   different readings of the device.
 * - The preview progress uses a 0..100 range
 *   ([PREVIEW_PROGRESS_RANGE_DIFFERS_FROM_PLAYER_CLAMP]):
 *   the settings preview maps the stored value over
 *   [PREVIEW_PROGRESS_MIN_MB]..[PREVIEW_PROGRESS_MAX_MB],
 *   while playback clamps to [PLAYER_CLAMP_MIN_MB]..
 *   [PLAYER_CLAMP_MAX_MB], so a stored 0 previews as empty
 *   but plays at [PLAYER_CLAMP_MIN_MB] MB.
 *
 * The default is the one consistent number: a missing key,
 * the settings initial value, the settings reset value and
 * the player's read-failure fallback are all [DEFAULT_MB].
 *
 * Nothing is wired to this object yet: the owners keep their
 * current literals and behaviour, zero change. Wiring
 * replaces the literals with these constants when the
 * preference, the settings page and the player move to
 * commonMain.
 */
object TavroPlaybackBufferSizeFormatPin {

    /** Persisted preference key name for the buffer size. */
    const val KEY_NAME: String = "playback_buffer_size_mb"

    /** Smallest settings option, in megabytes. */
    const val OPTION_25_MB: Int = 25

    /** Middle settings option, in megabytes. */
    const val OPTION_50_MB: Int = 50

    /** Settings option that is never a memory cap. */
    const val OPTION_75_MB: Int = 75

    /** Largest settings option, in megabytes. */
    const val OPTION_100_MB: Int = 100

    /** Values the settings page offers, in list order. */
    val SETTINGS_OPTIONS_MB: List<Int> = listOf(
        OPTION_25_MB, OPTION_50_MB, OPTION_75_MB, OPTION_100_MB,
    )

    /** Value read when the key is missing from the store. */
    const val DEFAULT_MB: Int = OPTION_50_MB

    /** Value the settings view model holds before collect. */
    const val SETTINGS_INITIAL_MB: Int = OPTION_50_MB

    /** Value the settings reset restores. */
    const val RESET_MB: Int = OPTION_50_MB

    /** Value playback uses when reading the preference fails. */
    const val PLAYER_READ_FAILURE_FALLBACK_MB: Int = OPTION_50_MB

    /** Memory cap for the smallest devices, in megabytes. */
    const val RAM_CAP_LOW_MB: Int = 25

    /** Memory cap for mid-memory devices, in megabytes. */
    const val RAM_CAP_MID_MB: Int = 50

    /** Memory cap for larger devices, in megabytes. */
    const val RAM_CAP_HIGH_MB: Int = 100

    /**
     * Every value the settings memory cap can return, in
     * ascending order. [OPTION_75_MB] is not among them.
     */
    val RAM_CAPS_MB: List<Int> = listOf(
        RAM_CAP_LOW_MB, RAM_CAP_MID_MB, RAM_CAP_HIGH_MB,
    )

    /** Total memory at or below this many GB gets the low cap. */
    const val RAM_CAP_LOW_MAX_GB: Int = 2

    /** Total memory at or below this many GB gets the mid cap. */
    const val RAM_CAP_MID_MAX_GB: Int = 4

    /** Lower bound playback clamps the stored value to. */
    const val PLAYER_CLAMP_MIN_MB: Int = 25

    /** Upper bound playback clamps the stored value to. */
    const val PLAYER_CLAMP_MAX_MB: Int = 100

    /** Requested-byte cap on lower-memory devices. */
    const val PLAYER_LOW_RAM_BYTE_CAP_MB: Int = 64

    /** Requested-byte cap on higher-memory devices. */
    const val PLAYER_HIGH_RAM_BYTE_CAP_MB: Int = 128

    /** Memory class at or above this counts as higher-memory. */
    const val PLAYER_HIGH_RAM_MEMORY_CLASS_MIN: Int = 384

    /** Total memory over this many MB counts as higher-memory. */
    const val PLAYER_HIGH_RAM_TOTAL_MB_OVER: Int = 4500

    /** Reference size the duration scale divides by. */
    const val PLAYER_SCALE_REFERENCE_MB: Int = 50

    /** Lower bound of the settings preview progress range. */
    const val PREVIEW_PROGRESS_MIN_MB: Int = 0

    /** Upper bound of the settings preview progress range. */
    const val PREVIEW_PROGRESS_MAX_MB: Int = 100

    /** 75 MB is offered but the memory cap never returns it. */
    const val OPTION_75_IS_NEVER_A_RAM_CAP: Boolean = true

    /** Setters store any integer, backup carries it raw, and
     * syncable-settings export/import omit the key entirely. */
    const val SETTER_AND_BACKUP_ACCEPT_ANY_INT_SYNC_OMITS_KEY:
        Boolean = true

    /** Playback clamps the stored value into 25..100 with no
     * error, for requested bytes and duration scale alike. */
    const val PLAYER_SILENTLY_CLAMPS_STORED_VALUE: Boolean = true

    /** Settings caps by whole-GB thresholds; the player caps
     * bytes by memory class / total MB and scales durations
     * from the clamped request, not the capped bytes. */
    const val RAM_CAPS_DIFFER_BETWEEN_SETTINGS_AND_PLAYER:
        Boolean = true

    /** Preview progress maps over 0..100 while playback
     * clamps to 25..100, so stored 0 previews empty. */
    const val PREVIEW_PROGRESS_RANGE_DIFFERS_FROM_PLAYER_CLAMP:
        Boolean = true

    /** True when [valueMb] is exactly a settings option. */
    fun isSettingsOption(valueMb: Int): Boolean =
        valueMb in SETTINGS_OPTIONS_MB

    /** True when [valueMb] is a value the memory cap returns. */
    fun isRamCap(valueMb: Int): Boolean = valueMb in RAM_CAPS_MB

    /**
     * Returns [valueMb] when it is a settings option,
     * refusing anything else. The shipped setters store any
     * integer and backup restores it raw; refusing here is a
     * wiring guard so a re-ranged option fails at the call
     * site instead of quietly clamping in playback, not a
     * behaviour change to the shipped code, which is not
     * wired to this pin yet.
     */
    fun requireSettingsOption(valueMb: Int): Int {
        require(isSettingsOption(valueMb)) {
            "Playback buffer size is not a settings option"
        }
        return valueMb
    }
}
