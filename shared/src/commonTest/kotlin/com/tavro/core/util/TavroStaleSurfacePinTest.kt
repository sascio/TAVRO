// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the three stale-surface names exactly as the Android owner
 * writes them at the mark sites and reads them at the baseline
 * sites. The mark store, clock, baseline comparison and serving
 * behaviour stay with their owners and are deliberately not
 * repeated here, so the two cannot drift.
 */
class TavroStaleSurfacePinTest {

    @Test
    fun surfaceNamesArePinnedExactly() {
        assertEquals("search", TavroStaleSurfacePin.SEARCH_SURFACE)
        assertEquals("details", TavroStaleSurfacePin.DETAILS_SURFACE)
        assertEquals("seasons", TavroStaleSurfacePin.SEASONS_SURFACE)
    }

    @Test
    fun allSurfacesArePinnedInOwnerOrderWithoutDuplicates() {
        assertEquals(
            listOf("search", "details", "seasons"),
            TavroStaleSurfacePin.allSurfaces,
        )
        assertEquals(3, TavroStaleSurfacePin.allSurfaces.toSet().size)
    }

    @Test
    fun knownSurfaceCheckIsExactAndCaseSensitive() {
        assertTrue(TavroStaleSurfacePin.isKnownSurface("search"))
        assertTrue(TavroStaleSurfacePin.isKnownSurface("details"))
        assertTrue(TavroStaleSurfacePin.isKnownSurface("seasons"))
        assertFalse(TavroStaleSurfacePin.isKnownSurface("Search"))
        assertFalse(TavroStaleSurfacePin.isKnownSurface(" search"))
        assertFalse(TavroStaleSurfacePin.isKnownSurface("home"))
        assertFalse(TavroStaleSurfacePin.isKnownSurface(""))
    }

    @Test
    fun wellFormedShapeIsOneLowercaseWord() {
        assertTrue(TavroStaleSurfacePin.isWellFormedSurface("search"))
        assertTrue(TavroStaleSurfacePin.isWellFormedSurface("details"))
        assertTrue(TavroStaleSurfacePin.isWellFormedSurface("seasons"))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface(""))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface("Search"))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface("search "))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface("search-results"))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface("search/results"))
        assertFalse(TavroStaleSurfacePin.isWellFormedSurface("search1"))
    }

    @Test
    fun everyPinnedSurfaceIsWellFormed() {
        assertTrue(
            TavroStaleSurfacePin.allSurfaces.all {
                TavroStaleSurfacePin.isWellFormedSurface(it)
            },
        )
    }

    @Test
    fun requireKnownSurfaceReturnsPinnedNamesVerbatim() {
        assertEquals("search", TavroStaleSurfacePin.requireKnownSurface("search"))
        assertEquals("details", TavroStaleSurfacePin.requireKnownSurface("details"))
        assertEquals("seasons", TavroStaleSurfacePin.requireKnownSurface("seasons"))
    }

    @Test
    fun requireKnownSurfaceRefusesUnknownNames() {
        assertFailsWith<IllegalArgumentException> {
            TavroStaleSurfacePin.requireKnownSurface("home")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroStaleSurfacePin.requireKnownSurface("SEARCH")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroStaleSurfacePin.requireKnownSurface("")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(TavroStaleSurfacePin.MARK_RECORDED_BEFORE_STALE_SNAPSHOT_READ)
        assertFalse(TavroStaleSurfacePin.PRODUCTION_CLEAR_CALLER_EXISTS)
        assertTrue(TavroStaleSurfacePin.SEASONS_MARK_IS_SURFACE_WIDE)
    }
}
