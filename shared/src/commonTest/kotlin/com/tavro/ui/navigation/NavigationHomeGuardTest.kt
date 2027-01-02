// Expert W round6 navigation/home (sascio): guard tests pinning the pure
// extractions (route codec/builders, home dedupe, rail clearance) to PR77
// behaviour. kotlin-test only. Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.navigation

import androidx.compose.ui.unit.dp
import com.tavro.core.NavbarStyle
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.ui.home.deduplicateHomeCatalogRows
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationHomeGuardTest {

    @Test
    fun encodeMatchesUrlEncoderSemantics() {
        assertEquals("a%20b%2Bc%2Fd%7Ee*f", rfc3986Encode("a b+c/d~e*f"))
        assertEquals("tmdb%253A123", safeDoubleEncode("tmdb:123"))
    }

    @Test
    fun decodePreservesLiteralPlusAndRejectsBadEscapes() {
        assertEquals("a+b c", safeDecode("a+b%20c"))
        assertEquals("%zz", safeDecode("%zz"))
    }

    @Test
    fun detailsRouteShapePinned() {
        assertEquals(
            "details/tmdb%253A1?provider=tmdb&type=MOVIE&depth=1&title=A%20B",
            buildDetailsRoute(" tmdb:1 ", title = "A B")
        )
    }

    @Test
    fun dedupeDropsIdAndTitleYearDuplicatesAndEmptyRows() {
        fun item(id: String, title: String) = MediaItem(
            id = id, title = title, url = "", posterUrl = null,
            type = MediaType.MOVIE, year = 2020
        )
        val rows = deduplicateHomeCatalogRows(
            topTenItems = listOf(item("tmdb:1", "Alpha")),
            rows = listOf(
                CatalogRow("R1", listOf(item("1", "Other"), item("2", "Alpha!"), item("3", "Beta"))),
                CatalogRow("R2", listOf(item("3", "Beta")))
            )
        )
        assertEquals(1, rows.size)
        assertEquals(listOf("3"), rows[0].items.map { it.id })
    }

    @Test
    fun railClearancePinned() {
        assertEquals(86.dp, calculateSideRailStartClearance(NavbarStyle.FLOATING, true, 10.dp))
        assertEquals(84.dp, calculateSideRailStartClearance(NavbarStyle.DOCKED, false, 0.dp))
    }
}
