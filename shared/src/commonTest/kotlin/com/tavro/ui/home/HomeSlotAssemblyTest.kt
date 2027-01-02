// Expert DY round31 (sascio). Compile UNVERIFIED; CI gate.
// Pins home-slot pure seams only: feed-state precedence
// (stale-while-revalidate), header glass fraction, and caller-key
// dedupe. No CatalogRow/MediaItem is constructed -- row identity
// stays caller-side by design.
package com.tavro.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals

class HomeSlotAssemblyTest {

    @Test
    fun contentWinsOverLoadingAndError() {
        assertEquals(
            HomeFeedState.CONTENT,
            homeFeedState(
                isLoading = true,
                errorMessage = "boom",
                rowCount = 3,
                hasHero = false,
            ),
        )
        assertEquals(
            HomeFeedState.CONTENT,
            homeFeedState(
                isLoading = true,
                errorMessage = "boom",
                rowCount = 0,
                hasHero = true,
            ),
        )
    }

    @Test
    fun errorOutranksLoadingAndBlankErrorIsIgnored() {
        assertEquals(
            HomeFeedState.ERROR,
            homeFeedState(
                isLoading = true,
                errorMessage = "offline",
                rowCount = 0,
                hasHero = false,
            ),
        )
        assertEquals(
            HomeFeedState.LOADING,
            homeFeedState(
                isLoading = true,
                errorMessage = "  ",
                rowCount = 0,
                hasHero = false,
            ),
        )
        assertEquals(
            HomeFeedState.EMPTY,
            homeFeedState(
                isLoading = false,
                errorMessage = null,
                rowCount = 0,
                hasHero = false,
            ),
        )
    }

    @Test
    fun headerGlassFractionTracksFirstItemScroll() {
        assertEquals(0f, homeHeaderGlassFraction(0, 0))
        assertEquals(0.5f, homeHeaderGlassFraction(0, 120))
        assertEquals(1f, homeHeaderGlassFraction(0, 480))
        assertEquals(1f, homeHeaderGlassFraction(2, 0))
        assertEquals(0f, homeHeaderGlassFraction(0, 0, thresholdPx = 0))
        assertEquals(1f, homeHeaderGlassFraction(0, 1, thresholdPx = 0))
    }

    @Test
    fun dedupeByCallerKeyKeepsFirstAndOrder() {
        val entries = listOf(
            "trending" to 1,
            "popular" to 2,
            "trending" to 3,
            "anime" to 4,
            "popular" to 5,
        )
        assertEquals(
            listOf("trending" to 1, "popular" to 2, "anime" to 4),
            homeDedupeByCallerKey(entries) { it.first },
        )
        assertEquals(
            emptyList(),
            homeDedupeByCallerKey(emptyList<Pair<String, Int>>()) { it.first },
        )
    }
}
