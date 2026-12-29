package com.tavro.core.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioLanguageMetadataParserCommonTest {

    @Test
    fun flagsAndTokens() {
        val flags = AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("Anime Episode 01 🇯🇵 🇬🇧")
        assertTrue(flags.contains("JPN"))
        assertTrue(flags.contains("ENG"))
        val tokens = AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("Movie 2024 1080p MULTI LAT HIN")
        assertEquals(listOf("MULTI", "LAT", "HIN"), tokens)
    }

    @Test
    fun dualExpansion() {
        val dual = AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata(
            "Attack on Titan S04 DUAL 1080p", originalLanguage = "ja"
        )
        assertEquals(listOf("JPN", "ENG"), dual)
        // No original language: DUAL stays as its own marker.
        assertEquals(
            listOf("DUAL"),
            AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("Movie DUAL 720p")
        )
        // English original does not expand.
        assertEquals(
            listOf("DUAL"),
            AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("Movie DUAL", originalLanguage = "en")
        )
    }

    @Test
    fun blankAndNoCues() {
        assertEquals(emptyList(), AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("   "))
        assertEquals(emptyList(), AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata("Movie 2024 1080p WEB-DL"))
    }
}
