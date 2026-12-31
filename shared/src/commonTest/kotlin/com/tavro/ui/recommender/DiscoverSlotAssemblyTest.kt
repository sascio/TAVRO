// Expert DZ round31 discover slot tests (sascio, 2026-12-31).
// Pure stage/back/count/route/coverage semantics only; no Compose,
// no key/model/secret surface. Compile UNVERIFIED, unwired.
package com.tavro.ui.recommender

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiscoverSlotAssemblyTest {

    @Test
    fun paneMatrixMirrorsShippedVisualStage() {
        // Error wins even mid-fetch with picks present.
        assertEquals(
            DiscoverPane.ERROR,
            discoverPaneFor(DiscoverStage.ERROR, isFetching = true, pickCount = 6),
        )
        assertEquals(
            DiscoverPane.CANOPY,
            discoverPaneFor(DiscoverStage.LOADING, isFetching = true, pickCount = 0),
        )
        assertEquals(
            DiscoverPane.CANOPY,
            discoverPaneFor(DiscoverStage.RESULTS, isFetching = false, pickCount = 1),
        )
        // Empty results never show a blank canopy.
        assertEquals(
            DiscoverPane.COMPOSER,
            discoverPaneFor(DiscoverStage.RESULTS, isFetching = false, pickCount = 0),
        )
        assertEquals(
            DiscoverPane.COMPOSER,
            discoverPaneFor(DiscoverStage.COMPOSER, isFetching = false, pickCount = 0),
        )
        // LOADING without the fetch flag is composer, as shipped.
        assertEquals(
            DiscoverPane.COMPOSER,
            discoverPaneFor(DiscoverStage.LOADING, isFetching = false, pickCount = 0),
        )
    }

    @Test
    fun backActionMirrorsShippedHandler() {
        assertEquals(
            DiscoverBackAction.DISMISS_MODAL,
            discoverBackAction(DiscoverStage.RESULTS, isFetching = true, modalOpen = true),
        )
        assertEquals(
            DiscoverBackAction.CANCEL_FETCH,
            discoverBackAction(DiscoverStage.LOADING, isFetching = true, modalOpen = false),
        )
        assertEquals(
            DiscoverBackAction.RETURN_TO_COMPOSER,
            discoverBackAction(DiscoverStage.RESULTS, isFetching = false, modalOpen = false),
        )
        assertEquals(
            DiscoverBackAction.RETURN_TO_COMPOSER,
            discoverBackAction(DiscoverStage.ERROR, isFetching = false, modalOpen = false),
        )
        assertEquals(
            DiscoverBackAction.EXIT_DISCOVER,
            discoverBackAction(DiscoverStage.COMPOSER, isFetching = false, modalOpen = false),
        )
    }

    @Test
    fun hangingCountCapsAndClamps() {
        assertEquals(0, discoverHangingCount(DiscoverPane.COMPOSER, true, 6))
        assertEquals(0, discoverHangingCount(DiscoverPane.ERROR, true, 6))
        assertEquals(6, discoverHangingCount(DiscoverPane.CANOPY, true, 0))
        assertEquals(6, discoverHangingCount(DiscoverPane.CANOPY, false, 9))
        assertEquals(3, discoverHangingCount(DiscoverPane.CANOPY, false, 3))
        assertEquals(0, discoverHangingCount(DiscoverPane.CANOPY, false, -2))
    }

    @Test
    fun routeMatchesRecommenderOnly() {
        assertTrue(isDiscoverRoute("recommender"))
        assertTrue(isDiscoverRoute("/recommender/"))
        assertTrue(isDiscoverRoute("recommender/pick?uid=1"))
        assertFalse(isDiscoverRoute("recommenderx"))
        assertFalse(isDiscoverRoute("home"))
        assertFalse(isDiscoverRoute(null))
        assertFalse(isDiscoverRoute(""))
    }

    @Test
    fun unboundSurfacesAudit() {
        assertEquals(
            listOf(
                "composer", "canopy", "error",
                "modal:key_setup", "modal:seed_picker", "modal:filters",
            ),
            discoverUnboundSurfaces(DiscoverSlots()),
        )
        val bound = DiscoverSlots(
            composer = {},
            canopy = {},
            error = {},
            keySetup = {},
            seedPicker = {},
            filters = {},
        )
        assertEquals(emptyList(), discoverUnboundSurfaces(bound))
    }
}
