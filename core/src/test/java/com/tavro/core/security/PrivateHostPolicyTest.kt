package com.tavro.core.security

import com.tavro.core.js.network.httpRequestRaw
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateHostPolicyTest {

    @Test
    fun privateAndLocalHostsAreBlocked() {
        listOf(
            "localhost", "localhost.", "foo.localhost", "router", "nas",
            "printer.local", "server.lan", "db.internal", "host.home",
            "pc.corp", "wiki.intranet", "x.arpa", "y.private", "z.onion",
            "a.example", "b.test",
            "127.0.0.1", "127.1", "2130706433", "0x7f000001", "0x7f.1",
            "0177.0.0.1", "10.0.0.5", "172.16.0.1", "172.31.255.255",
            "192.168.1.1", "169.254.1.1", "100.64.0.1", "0.0.0.0",
            "224.0.0.1", "255.255.255.255", "192.0.2.1", "198.18.0.1",
            "[::1]", "[::]", "[fe80::1]", "[fd00::1]", "[ff02::1]",
            "[::ffff:127.0.0.1]", "[::ffff:192.168.0.1]", "[64:ff9b::a9fe:101]",
            "", "  ",
        ).forEach {
            assertTrue("expected private: $it", PrivateHostPolicy.isPrivateOrLocalHost(it))
        }
    }

    @Test
    fun publicHostsAreAllowed() {
        listOf(
            "api.themoviedb.org", "example.com", "cdn.example.org",
            "8.8.8.8", "1.1.1.1", "172.32.0.1", "192.169.0.1",
            "100.128.0.1", "[2606:4700:4700::1111]", "[::ffff:8.8.8.8]",
            "xn--mnchen-3ya.de",
        ).forEach {
            assertFalse("expected public: $it", PrivateHostPolicy.isPrivateOrLocalHost(it))
        }
    }

    @Test
    fun blockedUrlShapes() {
        listOf(
            "http://192.168.1.1/admin",
            "https://localhost:8443/x",
            "http://user@10.0.0.1/",
            "//172.16.5.4/feed",
            "192.168.0.1/feed",
            "https://[::1]/x",
            "http://0x7f000001/",
        ).forEach {
            assertTrue("expected blocked: $it", PrivateHostPolicy.isBlockedUrl(it, allowLocalNetwork = false))
            assertFalse("opt-in lifts: $it", PrivateHostPolicy.isBlockedUrl(it, allowLocalNetwork = true))
        }
        assertFalse(PrivateHostPolicy.isBlockedUrl("https://api.themoviedb.org/3/movie/1", false))
        assertFalse(PrivateHostPolicy.isBlockedUrl("http://cdn.example.com/video.mp4", false))
    }

    @Test
    fun redirectHopChecks() {
        // Public -> private hop blocked, absolute and protocol-relative.
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = false,
            )
        )
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "//10.0.0.9/b",
                httpsOnly = false, allowLocalNetwork = false,
            )
        )
        // Relative hop keeps the checked public host.
        assertNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "/b",
                httpsOnly = true, allowLocalNetwork = false,
            )
        )
        // httpsOnly still blocks downgrade to a public host.
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "http://cdn.example.com/b",
                httpsOnly = true, allowLocalNetwork = false,
            )
        )
        // Owner opt-in allows the LAN hop.
        assertNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = true,
            )
        )
    }

    @Test
    fun pluginFetchBlocksPrivateHostWithoutNetwork() = runBlocking {
        val response = httpRequestRaw(
            method = "GET",
            url = "http://192.168.1.1:9/admin",
            headers = emptyMap(),
            body = "",
            followRedirects = true,
            allowPrivateHosts = false,
        )
        assertEquals(0, response.status)
        assertTrue(response.statusText.contains("Blocked"))
    }

    @Test
    fun localNetworkSettingDefaultsOff() {
        // No initialize() in unit tests: the safe default must hold.
        assertFalse(LocalNetworkAccessSettings.isAllowed())
    }
}
