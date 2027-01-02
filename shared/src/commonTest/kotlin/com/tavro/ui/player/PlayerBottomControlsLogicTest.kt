// Expert BA round13 (sascio): pins PlayerBottomControlsLogic to
// :app PlayerBottomControls semantics. kotlin-test only.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerBottomControlsLogicTest {

    @Test
    fun metadataBlankFieldsHideAndGenresCapAtTwo() {
        val meta = playerBottomMetadata(
            rating = "  ",
            contentRating = null,
            genres = listOf("", "Drama", " ", "Thriller", "Comedy"),
            logoUrl = ""
        )
        assertFalse(meta.hasRating)
        assertFalse(meta.hasContentRating)
        assertEquals(listOf("Drama", "Thriller"), meta.topGenres)
        assertTrue(meta.hasGenres)
        assertFalse(meta.hasLogo)
        assertTrue(meta.showGenres)
        assertFalse(meta.showGenreDot)
    }

    @Test
    fun metadataLogoSuppressesGenresAndDotNeedsBadge() {
        val withLogo = playerBottomMetadata("8.1", "PG-13", listOf("Drama"), "https://x/logo.png")
        assertTrue(withLogo.hasRating)
        assertTrue(withLogo.hasContentRating)
        assertTrue(withLogo.hasLogo)
        assertFalse(withLogo.showGenres)
        assertFalse(withLogo.showGenreDot)

        val noLogo = playerBottomMetadata("8.1", null, listOf("Drama"), null)
        assertTrue(noLogo.showGenres)
        assertTrue(noLogo.showGenreDot)
    }

    @Test
    fun aspectPillLabelsMatchAppNotEnumLabel() {
        assertEquals("Fit", playerAspectPillLabel(AspectRatioMode.FIT))
        assertEquals("Fill", playerAspectPillLabel(AspectRatioMode.ZOOM))
        assertEquals("16:9", playerAspectPillLabel(AspectRatioMode.FIXED_16_9))
        assertEquals("Stretch", playerAspectPillLabel(AspectRatioMode.STRETCH))
    }

    @Test
    fun speedOptionsAndLabels() {
        assertEquals(listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f), PlayerSpeedOptions)
        assertEquals("1x", playerSpeedOptionLabel(1.0f))
        assertEquals("0.5x", playerSpeedOptionLabel(0.5f))
        assertEquals("1.25x", playerSpeedOptionLabel(1.25f))
        assertNull(playerSpeedPillLabel(1.0f))
        assertEquals("2.0x", playerSpeedPillLabel(2.0f))
    }

    @Test
    fun decoderRunningSoftwareAndCollapsedLabel() {
        assertTrue(playerDecoderIsRunningSoftware(VideoDecoderMode.SOFTWARE, null))
        assertTrue(playerDecoderIsRunningSoftware(VideoDecoderMode.AUTO, "c2.android.avc.decoder"))
        assertFalse(playerDecoderIsRunningSoftware(VideoDecoderMode.AUTO, "c2.qti.avc.decoder"))
        assertFalse(playerDecoderIsRunningSoftware(VideoDecoderMode.HARDWARE, null))

        assertEquals("SW", playerDecoderCollapsedLabel(VideoDecoderMode.SOFTWARE, false))
        assertEquals("HW", playerDecoderCollapsedLabel(VideoDecoderMode.HARDWARE, true))
        assertEquals("SW", playerDecoderCollapsedLabel(VideoDecoderMode.AUTO, true))
        assertEquals("HW", playerDecoderCollapsedLabel(VideoDecoderMode.AUTO, false))
    }
}
