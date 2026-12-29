package com.tavro.core.sync.supabase

import com.tavro.core.platform.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SupabaseModelsCommonTest {

    @Test
    fun authTokenResponseDecodesSnakeCaseWithDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val token = json.decodeFromString<SupabaseAuthTokenResponse>(
            """{"access_token":"a","refresh_token":"r","user":{"id":"u1","email":"e@example.com"}}""",
        )
        assertEquals("a", token.accessToken)
        assertEquals("bearer", token.tokenType)
        assertEquals(3600L, token.expiresIn)
        assertEquals("u1", token.user?.id)
    }

    @Test
    fun timestampDefaultsComeFromTheWallClockSeam() {
        val before = currentTimeMillis()
        val playback = CloudPlaybackItem(userId = "u", mediaId = "m", title = "T")
        val watchlist = CloudWatchlistItem(userId = "u", mediaId = "m", title = "T")
        val after = currentTimeMillis()
        assertTrue(playback.lastWatchedTimestamp in before..after)
        assertTrue(watchlist.addedTimestamp in before..after)
        assertTrue(watchlist.clientUpdatedAtMs in before..after)
    }

    @Test
    fun flexibleJsonStringAcceptsArrayAndStringEncodedJson() {
        val json = Json { ignoreUnknownKeys = true }
        val arrayForm = json.decodeFromString<CloudPlaylist>(
            """{"user_id":"u","playlist_id":"p","title":"T","items_json":[{"media_id":"m"}]}""",
        )
        assertEquals("""[{"media_id":"m"}]""", arrayForm.itemsJson)

        val stringForm = json.decodeFromString<CloudPlaylist>(
            """{"user_id":"u","playlist_id":"p","title":"T","items_json":"[]"}""",
        )
        assertEquals("[]", stringForm.itemsJson)
        assertEquals("default_user", stringForm.profileId)
    }

    @Test
    fun syncBundleDecodesNestedCloudModels() {
        val json = Json { ignoreUnknownKeys = true }
        val bundle = json.decodeFromString<CloudSyncBundle>(
            """{"profiles":[{"profile_id":"p1","user_id":"u","name":"Main"}],
                "settings":{"user_id":"u","settings_json":{"theme":{"val":"dark","ts":5}}}}""",
        )
        assertEquals("Main", bundle.profiles.single().name)
        assertEquals("default1", bundle.profiles.single().avatarId)
        assertEquals("dark", bundle.settings?.settingsJson?.get("theme")?.value)
        assertEquals(5L, bundle.settings?.settingsJson?.get("theme")?.ts)
        assertTrue(bundle.playback.isEmpty())
    }
}
