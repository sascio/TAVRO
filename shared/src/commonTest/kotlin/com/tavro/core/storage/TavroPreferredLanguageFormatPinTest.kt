// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the preferred audio/subtitle language preference keys and
 * code vocabularies exactly as playback settings writes them and
 * the player lists carry them. Language matching, alias handling,
 * labels and track selection stay with their owners and are
 * deliberately not repeated here, so the two cannot drift.
 */
class TavroPreferredLanguageFormatPinTest {

    @Test
    fun keyNamesAndSentinelsArePinnedExactly() {
        assertEquals(
            "preferred_audio_language",
            TavroPreferredLanguageFormatPin.AUDIO_KEY_NAME,
        )
        assertEquals(
            "preferred_subtitle_language",
            TavroPreferredLanguageFormatPin.SUBTITLE_KEY_NAME,
        )
        assertEquals("", TavroPreferredLanguageFormatPin.AUTO_STORED)
        assertEquals("auto", TavroPreferredLanguageFormatPin.PLAYER_AUTO)
        assertEquals("off", TavroPreferredLanguageFormatPin.PLAYER_OFF)
        assertEquals("pt-BR", TavroPreferredLanguageFormatPin.PORTUGUESE_BRAZIL)
        assertEquals("zh-CN", TavroPreferredLanguageFormatPin.CHINESE_SIMPLIFIED)
    }

    @Test
    fun settingsOptionsArePinnedInOrder() {
        assertEquals(
            listOf(
                "", "en", "hi", "ja", "ko", "es", "fr", "de", "pt-BR",
                "it", "ru", "ar", "zh-CN", "ta", "ml", "te", "kn", "bn",
                "mr", "ur", "nl", "tr",
            ),
            TavroPreferredLanguageFormatPin.SETTINGS_OPTIONS,
        )
    }

    @Test
    fun playerAudioOptionsHaveAutoButNoOffOrBlank() {
        assertEquals(
            listOf(
                "en", "auto", "hi", "es", "fr", "de", "ja", "ko", "zh",
                "pt", "it", "ru", "ar", "tr", "id",
            ),
            TavroPreferredLanguageFormatPin.PLAYER_AUDIO_OPTIONS,
        )
        assertFalse(TavroPreferredLanguageFormatPin.isPlayerAudioOption("off"))
        assertFalse(TavroPreferredLanguageFormatPin.isPlayerAudioOption(""))
    }

    @Test
    fun playerSubtitleOptionsHaveOffAndAutoButNoBlank() {
        assertEquals(
            listOf(
                "en", "off", "auto", "hi", "es", "fr", "de", "ja", "ko",
                "zh", "pt", "it", "ru", "ar", "tr", "id",
            ),
            TavroPreferredLanguageFormatPin.PLAYER_SUBTITLE_OPTIONS,
        )
        assertFalse(TavroPreferredLanguageFormatPin.isPlayerSubtitleOption(""))
    }

    @Test
    fun settingsCannotWritePlayerSentinelsOrPlayerOnlyCodes() {
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("auto"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("off"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("id"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("pt"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("zh"))
        assertEquals(
            listOf("auto", "off", "zh", "pt", "id"),
            TavroPreferredLanguageFormatPin.PLAYER_ONLY_CODES,
        )
    }

    @Test
    fun settingsOnlyCodesAreAbsentFromBothPlayerLists() {
        assertEquals(
            listOf("ta", "ml", "te", "kn", "bn", "mr", "ur", "nl"),
            TavroPreferredLanguageFormatPin.SETTINGS_ONLY_CODES,
        )
        for (code in TavroPreferredLanguageFormatPin.SETTINGS_ONLY_CODES) {
            assertTrue(TavroPreferredLanguageFormatPin.isSettingsOption(code))
            assertFalse(TavroPreferredLanguageFormatPin.isPlayerAudioOption(code))
            assertFalse(TavroPreferredLanguageFormatPin.isPlayerSubtitleOption(code))
        }
    }

    @Test
    fun regionalCodesAreSettingsOnlyAndExact() {
        assertTrue(TavroPreferredLanguageFormatPin.isSettingsOption("pt-BR"))
        assertTrue(TavroPreferredLanguageFormatPin.isSettingsOption("zh-CN"))
        assertFalse(TavroPreferredLanguageFormatPin.isPlayerAudioOption("pt-BR"))
        assertFalse(TavroPreferredLanguageFormatPin.isPlayerSubtitleOption("zh-CN"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("pt-br"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption("EN"))
        assertFalse(TavroPreferredLanguageFormatPin.isSettingsOption(" en"))
    }

    @Test
    fun requireSettingsOptionReturnsKnownAndRefusesUnknown() {
        assertEquals("", TavroPreferredLanguageFormatPin.requireSettingsOption(""))
        assertEquals("hi", TavroPreferredLanguageFormatPin.requireSettingsOption("hi"))
        assertEquals(
            "pt-BR",
            TavroPreferredLanguageFormatPin.requireSettingsOption("pt-BR"),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroPreferredLanguageFormatPin.requireSettingsOption("auto")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroPreferredLanguageFormatPin.requireSettingsOption("xx")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(
            TavroPreferredLanguageFormatPin.BLANK_VS_AUTO_OFF_SENTINELS_DIFFER,
        )
        assertTrue(
            TavroPreferredLanguageFormatPin.SETTINGS_AND_PLAYER_VOCABULARIES_DIFFER,
        )
        assertTrue(
            TavroPreferredLanguageFormatPin.REGIONAL_CODES_ONLY_IN_SETTINGS,
        )
    }
}
