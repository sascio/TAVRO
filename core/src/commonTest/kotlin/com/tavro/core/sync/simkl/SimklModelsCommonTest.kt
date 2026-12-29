package com.tavro.core.sync.simkl

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SimklModelsCommonTest {

    @Test
    fun tokenResponseDecodesSnakeCaseWithDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val token = json.decodeFromString<SimklTokenResponse>(
            """{"access_token":"a","token_type":"bearer","expires_in":3600}""",
        )
        assertEquals("a", token.accessToken)
        assertEquals(3600L, token.expiresIn)
        assertEquals("", token.refreshToken)
    }

    @Test
    fun allItemsResponseDecodesNestedItems() {
        val json = Json { ignoreUnknownKeys = true }
        val all = json.decodeFromString<SimklAllItemsResponse>(
            """{"movies":[{"status":"completed","movie":{"title":"M","year":2020,"ids":{"tmdb":5}}}]}""",
        )
        assertEquals(1, all.movies.size)
        assertEquals("M", all.movies.single().movie?.title)
        assertEquals(5L, all.movies.single().movie?.ids?.tmdb)
        assertTrue(all.shows.isEmpty())
        assertTrue(all.anime.isEmpty())
    }

    @Test
    fun scrobblePayloadEncodesIdsAndProgress() {
        val payload = SimklScrobblePayload(
            show = SimklScrobbleItem(title = "S", ids = SimklIds(imdb = "tt1")),
            episode = SimklEpisodeItem(season = 2, number = 3),
            progress = 42.5f,
        )
        val encoded = Json.encodeToString(payload)
        assertTrue(encoded.contains("\"imdb\":\"tt1\""))
        assertTrue(encoded.contains("\"season\":2"))
        val roundTripped = Json.decodeFromString<SimklScrobblePayload>(encoded)
        assertEquals(payload, roundTripped)
        assertNull(roundTripped.movie)
    }

    @Test
    fun historyPayloadDefaultsToEmptyLists() {
        val history = SimklHistoryPayload(
            shows = listOf(
                SimklHistoryShow(
                    title = "S",
                    seasons = listOf(SimklHistorySeason(1, listOf(SimklHistoryEpisode(1)))),
                ),
            ),
        )
        assertTrue(history.movies.isEmpty())
        assertEquals(1, history.shows.single().seasons?.single()?.episodes?.single()?.number)
    }
}
