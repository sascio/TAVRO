package com.tavro.core.sync.trakt

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TraktModelsCommonTest {

    @Test
    fun deviceCodeResponseDecodesSnakeCase() {
        val json = Json { ignoreUnknownKeys = true }
        val device = json.decodeFromString<TraktDeviceCodeResponse>(
            """{"device_code":"d","user_code":"u","verification_url":"https://example.com","expires_in":600,"interval":5}""",
        )
        assertEquals("d", device.deviceCode)
        assertEquals(600, device.expiresIn)
        assertEquals(5, device.interval)
    }

    @Test
    fun tokenAndUserDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val token = json.decodeFromString<TraktTokenResponse>("""{"access_token":"a"}""")
        assertEquals("a", token.accessToken)
        assertEquals(0L, token.createdAt)
        assertEquals("", token.scope)

        val user = json.decodeFromString<TraktUser>("""{"username":"u"}""")
        assertEquals("u", user.username)
        assertEquals(false, user.vip)
    }

    @Test
    fun scrobbleBodyRoundTripsWithDefaults() {
        val body = TraktScrobbleBody(
            movie = TraktMovie(title = "M", year = 2021, ids = TraktIds(tmdb = 9L)),
            progress = 10f,
        )
        val encoded = Json { encodeDefaults = true }.encodeToString(body)
        assertTrue(encoded.contains("\"app_version\":\"1.0.0\""))
        assertEquals(body, Json.decodeFromString<TraktScrobbleBody>(encoded))
        assertNull(body.show)
        assertNull(body.episode)
    }

    @Test
    fun syncResponseDecodesCountsAndNotFound() {
        val json = Json { ignoreUnknownKeys = true }
        val response = json.decodeFromString<TraktSyncResponse>(
            """{"added":{"movies":2,"shows":1,"episodes":3},"not_found":{"movies":[{"title":"X"}]}}""",
        )
        assertEquals(2, response.added?.movies)
        assertEquals(3, response.added?.episodes)
        assertEquals("X", response.not_found?.movies?.single()?.title)
        assertNull(response.deleted)
    }

    @Test
    fun watchlistAndHistoryItemsDecodeNestedMedia() {
        val json = Json { ignoreUnknownKeys = true }
        val watchlist = json.decodeFromString<List<TraktWatchlistItem>>(
            """[{"id":1,"rank":1,"type":"show","show":{"title":"S","ids":{"imdb":"tt2"}}}]""",
        )
        assertEquals("S", watchlist.single().show?.title)
        assertEquals("tt2", watchlist.single().show?.ids?.imdb)
        assertNull(watchlist.single().movie)
    }
}
