package com.tavro.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Batch-2 commonTest for the MediaModels keystone: the models moved to
 * commonMain without `@Immutable`, so pin the behaviour that must not
 * change — defaults, enrichment merge, and the serialized shape cached
 * snapshots depend on.
 */
class MediaModelsCommonTest {

    @Test
    fun mediaItemDefaultsStayStable() {
        val item = MediaItem(
            id = "tt1",
            title = "Dune",
            url = "stremio_type:movie",
            posterUrl = null,
            type = MediaType.MOVIE,
        )
        assertNull(item.backdropUrl)
        assertNull(item.year)
        assertEquals(emptyList(), item.genres)
        assertEquals(emptyList(), item.altTitles)
        assertNull(item.episodeCount)
    }

    @Test
    fun withEnrichmentKeepsExistingValuesWhenUpdateIsBlank() {
        val base = MediaItem(
            id = "tt2",
            title = "Dune: Part Two",
            url = "",
            posterUrl = "https://img/poster.jpg",
            type = MediaType.MOVIE,
            rating = "8.6",
            genres = listOf("Sci-Fi"),
        )
        val enriched = base.withEnrichment(rating = null, genres = emptyList(), year = 2024)
        assertEquals("8.6", enriched.rating)
        assertEquals(listOf("Sci-Fi"), enriched.genres)
        assertEquals(2024, enriched.year)
    }

    @Test
    fun mediaItemSerializationRoundTrips() {
        val json = Json { ignoreUnknownKeys = true }
        val item = MediaItem(
            id = "tt3",
            title = "Amélie",
            url = "stremio_type:movie",
            posterUrl = "https://img/p.jpg",
            type = MediaType.MOVIE,
            year = 2001,
            genres = listOf("Romance", "Comedy"),
            altTitles = listOf("Le fabuleux destin d'Amélie Poulain"),
            episodeCount = null,
        )
        val decoded = json.decodeFromString<MediaItem>(json.encodeToString(item))
        assertEquals(item, decoded)
    }

    @Test
    fun streamResultDefaultsAreEmpty() {
        val result = StreamResult(streams = emptyList())
        assertEquals(emptyList(), result.streams)
        assertEquals(emptyList(), result.subtitles)
    }
}
