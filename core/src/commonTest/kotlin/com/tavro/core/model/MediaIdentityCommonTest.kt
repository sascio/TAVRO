package com.tavro.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaIdentityCommonTest {

    @Test
    fun tvAndAnimeDetection() {
        assertFalse(MediaIdentity(tmdbId = "1", mediaType = "movie").isTv)
        assertTrue(MediaIdentity(tmdbId = "1", mediaType = "TV").isTv)
        assertTrue(MediaIdentity(tmdbId = "1", mediaType = "anime").isAnime)
        assertTrue(
            MediaIdentity(
                tmdbId = "1",
                mediaType = "tv",
                genres = listOf("Animation"),
                originalLanguage = "ja",
            ).isAnime,
        )
        assertFalse(
            MediaIdentity(
                tmdbId = "1",
                mediaType = "tv",
                genres = listOf("Animation"),
                originalLanguage = "en",
                originCountry = listOf("US"),
            ).isAnime,
        )
    }

    @Test
    fun callArgsJsonCarriesIdentityNullsAndExtras() {
        val identity = MediaIdentity(
            tmdbId = "42",
            imdbId = "tt42",
            mediaType = "tv",
            season = 1,
            episode = 2,
            title = "Show",
            year = 2024,
        )
        val args = Json.parseToJsonElement(
            identity.toCallArgsJson(mapOf("extra" to "value")),
        ).jsonObject
        assertEquals("42", args.getValue("tmdbId").jsonPrimitive.content)
        assertEquals("42", args.getValue("id").jsonPrimitive.content)
        assertEquals("tt42", args.getValue("imdbId").jsonPrimitive.content)
        assertEquals("1", args.getValue("season").jsonPrimitive.content)
        assertEquals("value", args.getValue("extra").jsonPrimitive.content)

        val sparse = Json.parseToJsonElement(
            MediaIdentity(tmdbId = "7").toCallArgsJson(),
        ).jsonObject
        assertEquals("null", sparse.getValue("season").toString())
        assertEquals("movie", sparse.getValue("mediaType").jsonPrimitive.content)
    }
}
