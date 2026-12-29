package com.tavro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentRegionPresetCommonTest {

    @Test
    fun fromIdFallsBackToGlobal() {
        assertEquals(ContentRegionPreset.INDIA_ALL, ContentRegionPreset.fromId("india_all"))
        assertEquals(ContentRegionPreset.GLOBAL, ContentRegionPreset.fromId(null))
        assertEquals(ContentRegionPreset.GLOBAL, ContentRegionPreset.fromId("nope"))
        assertTrue(ContentRegionPreset.SOUTH_INDIA_TAMIL.isIndianRegion)
        assertFalse(ContentRegionPreset.JAPAN.isIndianRegion)
        assertEquals("Global", ContentRegionPreset.GLOBAL.cleanName)
    }

    @Test
    fun parseListDeduplicatesCapsAndFallsBack() {
        assertEquals(
            listOf(ContentRegionPreset.INDIA_ALL, ContentRegionPreset.JAPAN),
            ContentRegionPreset.parseList("india_all, jp, india_all, unknown"),
        )
        assertEquals(
            ContentRegionPreset.MAX_SELECTED_REGIONS,
            ContentRegionPreset.parseList("global,india_all,jp,kr,us,gb").size,
        )
        assertEquals(
            listOf(ContentRegionPreset.JAPAN),
            ContentRegionPreset.parseList("", fallbackSingleId = "jp"),
        )
        assertEquals(
            listOf(ContentRegionPreset.GLOBAL),
            ContentRegionPreset.parseList(null),
        )
    }

    @Test
    fun encodeSummaryAndToggleRules() {
        assertEquals(
            "india_all,jp",
            ContentRegionPreset.encodeList(
                listOf(ContentRegionPreset.INDIA_ALL, ContentRegionPreset.JAPAN, ContentRegionPreset.JAPAN),
            ),
        )
        assertEquals("global", ContentRegionPreset.encodeList(emptyList()))
        assertEquals(
            "Pan-India · Japan",
            ContentRegionPreset.formatSelectionSummary(
                listOf(ContentRegionPreset.INDIA_ALL, ContentRegionPreset.JAPAN),
            ),
        )
        assertEquals(
            "Pan-India + 2",
            ContentRegionPreset.formatSelectionSummary(
                listOf(
                    ContentRegionPreset.INDIA_ALL,
                    ContentRegionPreset.JAPAN,
                    ContentRegionPreset.SOUTH_KOREA,
                ),
            ),
        )

        // Last remaining preset cannot be toggled off.
        assertEquals(
            listOf(ContentRegionPreset.GLOBAL),
            ContentRegionPreset.toggleSelection(
                listOf(ContentRegionPreset.GLOBAL),
                ContentRegionPreset.GLOBAL,
            ),
        )
        // Full selection ignores additions.
        val full = listOf(
            ContentRegionPreset.INDIA_ALL,
            ContentRegionPreset.JAPAN,
            ContentRegionPreset.SOUTH_KOREA,
            ContentRegionPreset.UNITED_STATES,
        )
        assertEquals(full, ContentRegionPreset.toggleSelection(full, ContentRegionPreset.GERMANY))
        assertEquals("TE", ContentRegionPreset.shortCode(ContentRegionPreset.SOUTH_INDIA_TELUGU))
    }
}
