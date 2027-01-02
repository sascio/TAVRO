// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.util

/**
 * Pure stale-surface name pin (Wave 17).
 *
 * When a metadata fetch fails, the Android owner serves the expired
 * disk snapshot instead of failing (the layout itself is pinned by
 * the Wave 13 metadata-cache pin) and records a stale mark keyed by
 * surface name, so the search and details screens can tell a fresh
 * fetch from cached data that may be outdated. The three surface
 * names are plain string literals today, written at the mark sites
 * in one file and read back at the baseline sites in two others.
 * Nothing ties the two sides together: a renamed or mistyped literal
 * on either side fails silently — the screen simply never learns the
 * data was stale, and no error surfaces anywhere.
 *
 * This pin is names and format only. The mark store, the clock, the
 * baseline comparison, the stale-on-failure serving itself and every
 * screen decision stay with their owners; nothing here copies that
 * behaviour, and there is no host or path to copy.
 *
 * Three asymmetries are pinned so they are not flattened silently:
 *
 * - Every mark is recorded before the stale snapshot is read
 *   ([MARK_RECORDED_BEFORE_STALE_SNAPSHOT_READ]), so a mark can exist
 *   even when no snapshot was there to serve. Whether that should
 *   change is the owner's call, not a wiring detail.
 * - No production caller clears a mark today
 *   ([PRODUCTION_CLEAR_CALLER_EXISTS] is false); marks live for the
 *   process and only a newer baseline separates one fetch from the
 *   next.
 * - The seasons mark is surface-wide, not per season
 *   ([SEASONS_MARK_IS_SURFACE_WIDE]): one season falling back marks
 *   the whole seasons surface, however many seasons were fetched.
 *
 * Nothing is wired to this object yet: the owner keeps its current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants when the tracker moves to commonMain.
 */
object TavroStaleSurfacePin {

    /** Surface name for the search stale mark. */
    const val SEARCH_SURFACE: String = "search"

    /** Surface name for the details stale mark. */
    const val DETAILS_SURFACE: String = "details"

    /** Surface name for the seasons stale mark. */
    const val SEASONS_SURFACE: String = "seasons"

    /** Every pinned surface name, in owner documentation order. */
    val allSurfaces: List<String> =
        listOf(SEARCH_SURFACE, DETAILS_SURFACE, SEASONS_SURFACE)

    /**
     * Every mark site records the mark before reading the stale
     * snapshot, so a mark does not prove anything was served.
     */
    const val MARK_RECORDED_BEFORE_STALE_SNAPSHOT_READ: Boolean = true

    /** No production caller clears a mark today; only tests do. */
    const val PRODUCTION_CLEAR_CALLER_EXISTS: Boolean = false

    /** One season falling back marks the whole seasons surface. */
    const val SEASONS_MARK_IS_SURFACE_WIDE: Boolean = true

    /** True when [surface] is one of the three pinned names, exactly. */
    fun isKnownSurface(surface: String): Boolean = surface in allSurfaces

    /**
     * True when [surface] has the pinned name shape: one lowercase
     * ASCII word, no padding, separator or case variation. A future
     * surface must keep this shape or update the pin deliberately;
     * a padded or capitalised literal can never match a mark.
     */
    fun isWellFormedSurface(surface: String): Boolean =
        surface.isNotEmpty() && surface.all { it in 'a'..'z' }

    /**
     * Returns [surface] when it is a pinned name, refusing anything
     * else. The owner accepts any string today; refusing unknown
     * names here is a wiring guard so a mistyped literal fails at
     * the call site instead of silently never matching, not a
     * behaviour change to the shipped code, which is not wired to
     * this pin yet.
     */
    fun requireKnownSurface(surface: String): String {
        require(isKnownSurface(surface)) { "Unknown stale surface: $surface" }
        return surface
    }
}
