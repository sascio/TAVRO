package com.tavro.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PureModelsCommonTest {

    private fun manifest(
        isAdult: Boolean = false,
        isVault: Boolean = false,
        supportedTypes: List<String> = listOf("MOVIE"),
    ) = PluginManifest(
        id = "sample",
        name = "Sample",
        version = 1,
        versionName = "1.0.0",
        author = "TAVRO",
        siteUrl = "https://example.com",
        description = "Sample plugin",
        className = "com.example.SamplePlugin",
        isAdult = isAdult,
        isVault = isVault,
        supportedTypes = supportedTypes,
    )

    @Test
    fun pluginManifestAdultDetection() {
        assertFalse(manifest().isAdultPlugin)
        assertTrue(manifest(isAdult = true).isAdultPlugin)
        assertTrue(manifest(isVault = true).isAdultPlugin)
        assertTrue(manifest(supportedTypes = listOf("adult")).isAdultPlugin)
    }

    @Test
    fun pluginManifestSerializationRoundTrip() {
        val original = manifest()
        val decoded = Json.decodeFromString<PluginManifest>(Json.encodeToString(original))
        assertEquals(original, decoded)
    }

    @Test
    fun matchHintsSerializationRoundTrip() {
        val original = MatchHints(
            tmdbId = 42,
            imdbId = "tt0000042",
            type = ContentType.TV_SERIES,
            titles = setOf("Sample Show"),
            year = 2024,
            season = 1,
            episode = 2,
            seasonYears = mapOf(1 to 2024),
        )
        val decoded = Json.decodeFromString<MatchHints>(Json.encodeToString(original))
        assertEquals(original, decoded)
    }
}
