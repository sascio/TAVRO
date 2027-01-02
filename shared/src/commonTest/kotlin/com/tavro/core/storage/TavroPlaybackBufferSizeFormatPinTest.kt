// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the playback-buffer-size preference key and every
 * vocabulary that spells it today — settings options, the
 * settings memory cap, the player clamp and byte caps, and
 * the preview progress range — exactly as shipped.
 * Load-control behaviour and memory probing stay with their
 * owners and are deliberately not repeated here, so the two
 * cannot drift.
 */
class TavroPlaybackBufferSizeFormatPinTest {

    @Test
    fun keyNameAndSettingsOptionsArePinnedExactly() {
        assertEquals(
            "playback_buffer_size_mb",
            TavroPlaybackBufferSizeFormatPin.KEY_NAME,
        )
        assertEquals(
            listOf(25, 50, 75, 100),
            TavroPlaybackBufferSizeFormatPin.SETTINGS_OPTIONS_MB,
        )
    }

    @Test
    fun defaultIsTheOneConsistentNumber() {
        assertEquals(50, TavroPlaybackBufferSizeFormatPin.DEFAULT_MB)
        assertEquals(
            TavroPlaybackBufferSizeFormatPin.DEFAULT_MB,
            TavroPlaybackBufferSizeFormatPin.SETTINGS_INITIAL_MB,
        )
        assertEquals(
            TavroPlaybackBufferSizeFormatPin.DEFAULT_MB,
            TavroPlaybackBufferSizeFormatPin.RESET_MB,
        )
        assertEquals(
            TavroPlaybackBufferSizeFormatPin.DEFAULT_MB,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_READ_FAILURE_FALLBACK_MB,
        )
    }

    @Test
    fun option75IsNeverARamCap() {
        assertEquals(
            listOf(25, 50, 100),
            TavroPlaybackBufferSizeFormatPin.RAM_CAPS_MB,
        )
        assertTrue(
            TavroPlaybackBufferSizeFormatPin.isSettingsOption(75),
        )
        assertFalse(TavroPlaybackBufferSizeFormatPin.isRamCap(75))
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .OPTION_75_IS_NEVER_A_RAM_CAP,
        )
    }

    @Test
    fun ramCapThresholdsArePinnedExactly() {
        assertEquals(
            2,
            TavroPlaybackBufferSizeFormatPin.RAM_CAP_LOW_MAX_GB,
        )
        assertEquals(
            4,
            TavroPlaybackBufferSizeFormatPin.RAM_CAP_MID_MAX_GB,
        )
        assertEquals(
            25,
            TavroPlaybackBufferSizeFormatPin.RAM_CAP_LOW_MB,
        )
        assertEquals(
            50,
            TavroPlaybackBufferSizeFormatPin.RAM_CAP_MID_MB,
        )
        assertEquals(
            100,
            TavroPlaybackBufferSizeFormatPin.RAM_CAP_HIGH_MB,
        )
    }

    @Test
    fun playerClampAndByteCapsArePinnedExactly() {
        assertEquals(
            25,
            TavroPlaybackBufferSizeFormatPin.PLAYER_CLAMP_MIN_MB,
        )
        assertEquals(
            100,
            TavroPlaybackBufferSizeFormatPin.PLAYER_CLAMP_MAX_MB,
        )
        assertEquals(
            64,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_LOW_RAM_BYTE_CAP_MB,
        )
        assertEquals(
            128,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_HIGH_RAM_BYTE_CAP_MB,
        )
        assertEquals(
            384,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_HIGH_RAM_MEMORY_CLASS_MIN,
        )
        assertEquals(
            4500,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_HIGH_RAM_TOTAL_MB_OVER,
        )
        assertEquals(
            50,
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_SCALE_REFERENCE_MB,
        )
    }

    @Test
    fun previewProgressRangeDiffersFromPlayerClamp() {
        assertEquals(
            0,
            TavroPlaybackBufferSizeFormatPin
                .PREVIEW_PROGRESS_MIN_MB,
        )
        assertEquals(
            100,
            TavroPlaybackBufferSizeFormatPin
                .PREVIEW_PROGRESS_MAX_MB,
        )
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .PREVIEW_PROGRESS_MIN_MB <
                TavroPlaybackBufferSizeFormatPin.PLAYER_CLAMP_MIN_MB,
        )
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .PREVIEW_PROGRESS_RANGE_DIFFERS_FROM_PLAYER_CLAMP,
        )
    }

    @Test
    fun membershipChecksAreExact() {
        for (option in listOf(25, 50, 75, 100)) {
            assertTrue(
                TavroPlaybackBufferSizeFormatPin
                    .isSettingsOption(option),
            )
        }
        for (nonOption in listOf(0, 24, 26, 60, 101, -25)) {
            assertFalse(
                TavroPlaybackBufferSizeFormatPin
                    .isSettingsOption(nonOption),
            )
        }
        for (cap in listOf(25, 50, 100)) {
            assertTrue(
                TavroPlaybackBufferSizeFormatPin.isRamCap(cap),
            )
        }
        assertFalse(TavroPlaybackBufferSizeFormatPin.isRamCap(0))
    }

    @Test
    fun requireSettingsOptionRefusesAnythingElse() {
        assertEquals(
            75,
            TavroPlaybackBufferSizeFormatPin
                .requireSettingsOption(75),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroPlaybackBufferSizeFormatPin
                .requireSettingsOption(60)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroPlaybackBufferSizeFormatPin
                .requireSettingsOption(0)
        }
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .SETTER_AND_BACKUP_ACCEPT_ANY_INT_SYNC_OMITS_KEY,
        )
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .PLAYER_SILENTLY_CLAMPS_STORED_VALUE,
        )
        assertTrue(
            TavroPlaybackBufferSizeFormatPin
                .RAM_CAPS_DIFFER_BETWEEN_SETTINGS_AND_PLAYER,
        )
    }
}
