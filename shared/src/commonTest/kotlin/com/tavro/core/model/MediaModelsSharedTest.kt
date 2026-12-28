package com.tavro.core.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The shared models claim cached-snapshot compatibility with the Android
 * originals; nothing pinned that. Enrichment cases mirror the Android
 * MediaEnrichmentTest, plus serialization round-trip and decoding an old
 * snapshot that predates altTitles/episodeCount.
 */
class MediaModelsSharedTest {

    @Test
    fun withEnrichmentUpdatesAndPreserves() {
        val original = MediaItem(
            id = "100",
            title = "Dune",
            url = "",
            posterUrl = "https://image.tmdb.org/t/p/w500/old_poster.jpg",
            backdropUrl = null,
            type = MediaType.MOVIE,
        )
        val enriched = original.withEnrichment(
            posterUrl = "https://image.tmdb.org/t/p/w780/old_poster.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/new_backdrop.jpg",
            rating = "8.2",
            year = 2024,
        )
        assertEquals("https://image.tmdb.org/t/p/w780/old_poster.jpg", enriched.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w1280/new_backdrop.jpg", enriched.backdropUrl)
        assertEquals("8.2", enriched.rating)
        assertEquals(2024, enriched.year)
        // Untouched fields and identity carry over; original is unchanged.
        assertEquals("100", enriched.id)
        assertNull(original.backdropUrl)
    }

    @Test
    fun withEnrichmentNullsAndEmptyGenresNeverClearExisting() {
        val original = MediaItem(
            id = "200",
            title = "Breaking Bad",
            url = "",
            posterUrl = "https://image.tmdb.org/t/p/w780/bb_poster.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/bb_backdrop.jpg",
            type = MediaType.TV_SERIES,
            year = 2008,
            genres = listOf("Drama"),
        )
        val enriched = original.withEnrichment(rating = "9.5")
        assertEquals(original.posterUrl, enriched.posterUrl)
        assertEquals(original.backdropUrl, enriched.backdropUrl)
        assertEquals(2008, enriched.year)
        assertEquals("9.5", enriched.rating)

        // Explicit null / empty means "no new data", not "clear it".
        val cleared = original.withEnrichment(posterUrl = null, year = null, genres = emptyList())
        assertEquals(original.posterUrl, cleared.posterUrl)
        assertEquals(2008, cleared.year)
        assertEquals(listOf("Drama"), cleared.genres)
        val regenred = original.withEnrichment(genres = listOf("Crime", "Drama"))
        assertEquals(listOf("Crime", "Drama"), regenred.genres)
    }

    @Test
    fun mediaItemSerializationRoundTrip() {
        val item = MediaItem(
            id = "tt0903747",
            title = "Breaking Bad",
            url = "tmdb://1396",
            posterUrl = "https://image.tmdb.org/t/p/w780/bb.jpg",
            type = MediaType.TV_SERIES,
            year = 2008,
            rating = "9.5",
            genres = listOf("Drama", "Crime"),
            releaseStatus = ReleaseStatus.RELEASED,
            altTitles = listOf("BrBa"),
            episodeCount = 62,
        )
        val decoded = Json.decodeFromString<MediaItem>(Json.encodeToString(item))
        assertEquals(item, decoded)
    }

    @Test
    fun oldSnapshotWithoutNewerFieldsStillDecodes() {
        // Snapshot shape from before altTitles/episodeCount existed.
        val oldJson = """
            {
              "id": "100",
              "title": "Dune",
              "url": "",
              "posterUrl": null,
              "type": "MOVIE",
              "year": 2021,
              "genres": ["Science Fiction"]
            }
        """.trimIndent()
        val decoded = Json.decodeFromString<MediaItem>(oldJson)
        assertEquals("Dune", decoded.title)
        assertEquals(MediaType.MOVIE, decoded.type)
        assertEquals(emptyList(), decoded.altTitles)
        assertNull(decoded.episodeCount)
        assertNull(decoded.releaseStatus)
    }

    @Test
    fun mediaTrailerDefaultsAndRoundTrip() {
        val trailer = MediaTrailer(id = "1", url = "https://youtu.be/dQw4w9WgXcQ", title = "Trailer")
        assertNull(trailer.type)
        assertNull(trailer.thumbnailUrl)
        assertNull(trailer.youtubeKey)
        val decoded = Json.decodeFromString<MediaTrailer>(Json.encodeToString(trailer))
        assertEquals(trailer, decoded)
        assertEquals(
            listOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME, MediaType.LIVE_TV),
            MediaType.entries,
        )
    }
}
