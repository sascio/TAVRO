// TAVRO expert AH round8 (sascio): layout-style + branding guard test, base 973d080.
package com.tavro.ui.details

import com.tavro.core.EpisodeLayoutStyle
import com.tavro.core.MediaDetailsLayoutStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailsModelsGuardTest {
    @Test fun mediaLayoutLegacyAliasesAndDefault() {
        assertEquals(MediaDetailsLayoutStyle.CLASSIC, MediaDetailsLayoutStyle.fromId("classic"))
        assertEquals(MediaDetailsLayoutStyle.MONOGRAPH, MediaDetailsLayoutStyle.fromId("centered_cinema"))
        assertEquals(MediaDetailsLayoutStyle.POSTER_LEDGER, MediaDetailsLayoutStyle.fromId("poster_lockup"))
        assertEquals(MediaDetailsLayoutStyle.SCREENING_ROOM, MediaDetailsLayoutStyle.fromId("glass_rail"))
        assertEquals(MediaDetailsLayoutStyle.KEY_ART_STAGE, MediaDetailsLayoutStyle.fromId("key_art_stage"))
        assertEquals(MediaDetailsLayoutStyle.MONOGRAPH, MediaDetailsLayoutStyle.fromId(null))
        assertEquals(MediaDetailsLayoutStyle.MONOGRAPH, MediaDetailsLayoutStyle.fromId("unknown"))
    }

    @Test fun episodeLayoutDefault() {
        assertEquals(EpisodeLayoutStyle.VERTICAL, EpisodeLayoutStyle.fromId("vertical"))
        assertEquals(EpisodeLayoutStyle.HORIZONTAL, EpisodeLayoutStyle.fromId(null))
        assertEquals(EpisodeLayoutStyle.HORIZONTAL, EpisodeLayoutStyle.fromId("unknown"))
    }

    @Test fun layoutIdsAreUnique() {
        val ids = MediaDetailsLayoutStyle.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun brandingEmptinessAndDefaults() {
        assertTrue(MediaProviderBranding().isEmpty)
        assertEquals("US", MediaProviderBranding().region)
        val branding = MediaProviderBranding(
            studios = listOf(BrandBadgeItem(id = 1, name = "Studio", logoUrl = null)),
        )
        assertFalse(branding.isEmpty)
        assertTrue(branding.networks.isEmpty() && branding.watchProviders.isEmpty())
    }
}
