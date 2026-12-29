package com.tavro.core.debrid

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DebridModelsCommonTest {

    @Test
    fun providerFromIdIsCaseInsensitiveWithNoneFallback() {
        assertEquals(DebridProviderType.REAL_DEBRID, DebridProviderType.fromId("real_debrid"))
        assertEquals(DebridProviderType.TORBOX, DebridProviderType.fromId("TorBox"))
        assertEquals(DebridProviderType.NONE, DebridProviderType.fromId(null))
        assertEquals(DebridProviderType.NONE, DebridProviderType.fromId("unknown"))
    }

    @Test
    fun realDebridUserPremiumCheckIgnoresCase() {
        assertTrue(RealDebridUser(type = "Premium").isPremium)
        assertFalse(RealDebridUser(type = "free").isPremium)
        assertFalse(RealDebridUser().isPremium)
    }

    @Test
    fun decodingToleratesMissingFieldsAndUnknownKeys() {
        val json = Json { ignoreUnknownKeys = true }
        val user = json.decodeFromString<RealDebridUser>(
            """{"id":7,"username":"u","type":"premium","futureField":1}""",
        )
        assertEquals(7L, user.id)
        assertEquals("", user.email)
        assertNull(user.expiration)
        assertTrue(user.isPremium)
    }

    @Test
    fun nestedProviderResponsesDecode() {
        val json = Json { ignoreUnknownKeys = true }
        val allDebrid = json.decodeFromString<AllDebridUserResponse>(
            """{"status":"success","data":{"user":{"username":"u","isPremium":true,"premiumUntil":99}}}""",
        )
        assertEquals("u", allDebrid.data?.user?.username)
        assertEquals(99L, allDebrid.data?.user?.premiumUntil)

        val torBox = json.decodeFromString<TorBoxUserResponse>(
            """{"success":true,"data":{"email":"e@example.com","plan":2}}""",
        )
        assertTrue(torBox.success)
        assertEquals(2, torBox.data?.plan)
        assertNull(torBox.data?.customer)

        val torrent = json.decodeFromString<RealDebridTorrentInfo>(
            """{"id":"t1","files":[{"id":1,"path":"a.mkv","bytes":10,"selected":1}],"links":["l"]}""",
        )
        assertEquals("a.mkv", torrent.files.single().path)
        assertEquals(listOf("l"), torrent.links)
    }
}
