// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure recent-search storage format pin (Wave 18).
 *
 * Recent searches are stored as one string per profile in the
 * preferences store: the legacy shared key [LEGACY_KEY_NAME], and one
 * profile key per profile built as that name, an underscore and the
 * profile id ([profileKeyName]). The entries inside the string are
 * joined with the unit separator U+001F ([SEPARATOR]), never a comma.
 * Today every one of those facts is a bare literal repeated at the
 * read, write and backup sites in two files, with nothing tying the
 * sides together: a separator or key-name typo on either side does
 * not error, it silently reads back as an empty or single-entry
 * history, and a backup restored under a mistyped key is simply
 * never found again.
 *
 * This pin is names and format only. The preferences store, the
 * profile migration, the entry cap, de-duplication, ordering and
 * every screen decision stay with their owners; nothing here copies
 * that behaviour, and there is no host or path to copy.
 *
 * Three asymmetries are pinned so they are not flattened silently:
 *
 * - The key name says "csv" but the separator is not a comma
 *   ([KEY_NAME_SAYS_CSV_BUT_SEPARATOR_IS_UNIT_SEPARATOR]). A comma
 *   inside a query is ordinary text and round-trips; the separator
 *   character itself can never appear inside a stored entry.
 * - Adding an entry trims, de-duplicates case-insensitively and caps
 *   the list, but the restore joins write the items back as given,
 *   with no cap, trim or de-duplication
 *   ([RESTORE_JOIN_APPLIES_NO_CAP_TRIM_OR_DEDUPE]). The stored
 *   string can therefore hold more, or messier, entries than the
 *   add path would ever produce.
 * - Clearing writes the empty string instead of removing the key
 *   ([CLEAR_WRITES_EMPTY_STRING_NOT_KEY_REMOVAL]), and the backup
 *   section for the legacy shared key is the literal
 *   [GLOBAL_BACKUP_SECTION_NAME], not a profile id. A profile whose
 *   id equalled that literal would collide with the legacy section;
 *   whether that needs a guard is the owner's call.
 *
 * Nothing is wired to this object yet: the owners keep their current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants when the preferences store moves to
 * commonMain.
 */
object TavroRecentSearchFormatPin {

    /** Legacy shared preferences key name for recent searches. */
    const val LEGACY_KEY_NAME: String = "recent_searches_csv"

    /** Separator joining entries inside the stored string: U+001F. */
    const val SEPARATOR: String = "\u001F"

    /** Code point of [SEPARATOR], the ASCII unit separator. */
    const val SEPARATOR_CODE_POINT: Int = 0x1F

    /** Backup section name under which the legacy key is exported. */
    const val GLOBAL_BACKUP_SECTION_NAME: String = "__global__"

    /** The key name says csv; the separator is U+001F, not a comma. */
    const val KEY_NAME_SAYS_CSV_BUT_SEPARATOR_IS_UNIT_SEPARATOR: Boolean = true

    /** Restore joins apply no cap, trim or de-duplication. */
    const val RESTORE_JOIN_APPLIES_NO_CAP_TRIM_OR_DEDUPE: Boolean = true

    /** Clearing writes the empty string; the key itself stays. */
    const val CLEAR_WRITES_EMPTY_STRING_NOT_KEY_REMOVAL: Boolean = true

    /**
     * The profile key name for [profileId]: the legacy key name, an
     * underscore and the id verbatim, exactly as the owners build it.
     */
    fun profileKeyName(profileId: String): String =
        LEGACY_KEY_NAME + "_" + profileId

    /**
     * True when [keyName] is the legacy key or a profile key built
     * from a non-empty profile id, exactly and case-sensitively. The
     * claimed-profile check in the owner is a plain prefix test, so
     * any longer name with the profile prefix counts as claimed.
     */
    fun isRecentSearchKeyName(keyName: String): Boolean =
        keyName == LEGACY_KEY_NAME ||
            (keyName.startsWith(LEGACY_KEY_NAME + "_") &&
                keyName.length > LEGACY_KEY_NAME.length + 1)

    /**
     * True when [entry] can be stored as one entry: non-blank and
     * free of the separator. A blank entry is dropped on every read,
     * and an entry containing the separator would read back as two
     * entries, so neither round-trips as written.
     */
    fun isWellFormedEntry(entry: String): Boolean =
        entry.isNotBlank() && !entry.contains(SEPARATOR)

    /**
     * Returns [entry] when it is storable as one entry, refusing
     * anything else. The owners accept any string today; refusing
     * here is a wiring guard so an entry that cannot round-trip
     * fails at the call site instead of silently splitting or
     * vanishing, not a behaviour change to the shipped code, which
     * is not wired to this pin yet.
     */
    fun requireWellFormedEntry(entry: String): String {
        require(isWellFormedEntry(entry)) {
            "Recent-search entry cannot round-trip: blank or separator inside"
        }
        return entry
    }
}
