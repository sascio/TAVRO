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
        // Owner opt-in allows the LAN hop (same scheme both ways).
        assertNull(
            PrivateHostPolicy.redirectBlockReason(
                "http://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = true,
            )
        )
        assertNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://cdn.example.com/a", "https://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = true,
            )
        )
    }

    @Test
    fun redirectPolicyHoldsWithLocalNetworkOptInOn() {
        // The opt-in lifts ONLY the private-host block: public ->
        // private proceeds with it, is refused without it.
        assertNull(
            PrivateHostPolicy.redirectBlockReason(
                "http://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = true,
            )
        )
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "http://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = false,
            )
        )
        // HTTPS -> HTTP downgrade is refused in BOTH opt-in states,
        // to a public host, to the LAN, and without httpsOnly.
        for (allow in listOf(false, true)) {
            assertNotNull(
                "downgrade public allow=$allow",
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://cdn.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ),
            )
            assertNotNull(
                "downgrade LAN allow=$allow",
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://192.168.1.1/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ),
            )
            assertNotNull(
                "downgrade httpsOnly allow=$allow",
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://other.example.com/b",
                    httpsOnly = true, allowLocalNetwork = allow,
                ),
            )
            // Non-HTTP(S) hop refused in both states.
            assertNotNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "ftp://cdn.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ),
            )
        }
        // Same-scheme public hop and relative hop proceed in both.
        for (allow in listOf(false, true)) {
            assertNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "https://other.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ),
            )
            assertNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ),
            )
        }
    }

    @Test
    fun redirectChainChecksEveryHopWithOptInOn() {
        // Chain: public -> public -> LAN -> LAN-relative. Every hop
        // goes through the hook; only the private block is lifted.
        val chain = listOf(
            "https://cdn.example.com/a" to "https://mirror.example.com/b",
            "https://mirror.example.com/b" to "https://192.168.1.1/c",
            "https://192.168.1.1/c" to "/d",
        )
        chain.forEach { (current, location) ->
            assertNull(
                "$current -> $location (opt-in)",
                PrivateHostPolicy.redirectBlockReason(
                    current, location, httpsOnly = false, allowLocalNetwork = true,
                ),
            )
        }
        // Without the opt-in the LAN hop in the same chain is refused.
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                chain[1].first, chain[1].second,
                httpsOnly = false, allowLocalNetwork = false,
            ),
        )
        // A downgrade anywhere in the chain is refused even opt-in on.
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://192.168.1.1/c", "http://192.168.1.1/d",
                httpsOnly = false, allowLocalNetwork = true,
            ),
        )
    }

    @Test
    fun crossHostRedirectStripsCredentials() {
        // Cross-host (incl. subdomain and protocol-relative): strip.
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "https://other.example.com/b",
            ),
        )
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://example.com/a", "https://sub.example.com/b",
            ),
        )
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "http://cdn.example.com/a", "//192.168.1.1/b",
            ),
        )
        // Same host, relative hop, and case-only difference: keep.
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "https://cdn.example.com/b",
            ),
        )
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "/b",
            ),
        )
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://CDN.Example.COM/a", "https://cdn.example.com./b",
            ),
        )
        // Unparseable location fails closed (strip).
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "http://exa mple.com/b",
            ),
        )
    }

    @Test
    fun redirectHopLimitIsBounded() {
        assertEquals(10, PrivateHostPolicy.MAX_REDIRECTS)
        assertFalse(PrivateHostPolicy.exceedsRedirectLimit(10))
        assertTrue(PrivateHostPolicy.exceedsRedirectLimit(11))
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
    fun privateResolvedAddressesAreRecognised() {
        fun v4(a: Int, b: Int, c: Int, d: Int) =
            byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte())
        listOf(
            v4(127, 0, 0, 1), v4(10, 1, 2, 3), v4(172, 16, 0, 1),
            v4(192, 168, 1, 1), v4(169, 254, 1, 1), v4(100, 64, 0, 1),
            v4(0, 0, 0, 0), v4(224, 0, 0, 1), v4(198, 18, 0, 1),
        ).forEach {
            assertTrue(PrivateHostPolicy.isPrivateAddress(it))
        }
        listOf(
            v4(8, 8, 8, 8), v4(1, 1, 1, 1), v4(172, 32, 0, 1),
            v4(100, 128, 0, 1), v4(93, 184, 216, 34),
        ).forEach {
            assertFalse(PrivateHostPolicy.isPrivateAddress(it))
        }
        // IPv6: loopback, ULA, link-local, v4-mapped private.
        assertTrue(PrivateHostPolicy.isPrivateAddress(ByteArray(16) { if (it == 15) 1 else 0 }))
        assertTrue(
            PrivateHostPolicy.isPrivateAddress(
                byteArrayOf(0xFD.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)
            )
        )
        assertTrue(
            PrivateHostPolicy.isPrivateAddress(
                byteArrayOf(0xFE.toByte(), 0x80.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)
            )
        )
        assertTrue(
            PrivateHostPolicy.isPrivateAddress(
                byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 192.toByte(), 168.toByte(), 0, 1)
            )
        )
        assertFalse(
            PrivateHostPolicy.isPrivateAddress(
                byteArrayOf(0x26, 0x06, 0x47, 0x00, 0x47, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0x11, 0x11)
            )
        )
        // Unrecognised length fails closed.
        assertTrue(PrivateHostPolicy.isPrivateAddress(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun ipLiteralHostsAreRecognised() {
        listOf("192.168.1.1", "8.8.8.8", "0x7f000001", "2130706433", "[::1]", "fe80::1")
            .forEach { assertTrue(it, PrivateHostPolicy.isIpLiteralHost(it)) }
        listOf("api.themoviedb.org", "nas.local", "localhost", "", null)
            .forEach { assertFalse(it.toString(), PrivateHostPolicy.isIpLiteralHost(it)) }
    }

    @Test
    fun webViewSubresourcePrivateHostBlock() {
        // A public page pulling LAN subresources: refused while the
        // local-network opt-in is OFF, allowed when the owner turned
        // it ON (deliberate LAN plugin page + its subresources).
        listOf(
            "http://192.168.1.1/admin",
            "http://192.168.1.50:8096/Items",
            "https://10.0.0.5/script.js",
            "http://172.16.0.9/img.png",
            "http://nas.local:32400/library",
            "http://router.lan/",
            "ws://192.168.1.1/socket",
            "wss://[fd00::1]/socket",
        ).forEach {
            assertTrue("opt-in OFF blocks: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, false))
            assertFalse("opt-in ON allows: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, true))
        }
    }

    @Test
    fun webViewSubresourceLoopbackBlock() {
        listOf(
            "http://127.0.0.1:8080/",
            "http://localhost:3000/app.js",
            "http://foo.localhost/",
            "https://[::1]/x",
            "http://0x7f000001/",
            "http://2130706433/",
            "http://user@127.0.0.1/",
        ).forEach {
            assertTrue("opt-in OFF blocks loopback: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, false))
            assertFalse("opt-in ON allows loopback: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, true))
        }
    }

    @Test
    fun webViewSubresourcePublicAllowedBothStates() {
        listOf(
            "https://cdn.example.com/video.mp4",
            "http://cdn.example.com/script.js",
            "https://api.themoviedb.org/3/movie/1",
            "https://8.8.8.8/x",
            "wss://socket.example.com/ws",
        ).forEach {
            assertFalse("public OFF: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, false))
            assertFalse("public ON: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, true))
        }
        // Page-internal schemes never leave the page.
        listOf("data:text/plain;base64,SGVsbG8=", "blob:https://example.com/id", "about:blank", null, "")
            .forEach {
                assertFalse("internal OFF: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, false))
                assertFalse("internal ON: $it", PrivateHostPolicy.shouldBlockWebViewRequest(it, true))
            }
        // Unparseable network URL fails closed while the opt-in is OFF.
        assertTrue(PrivateHostPolicy.shouldBlockWebViewRequest("http://exa mple.com/", false))
        assertFalse(PrivateHostPolicy.shouldBlockWebViewRequest("http://exa mple.com/", true))
    }

    @Test
    fun playbackPrivateHostBlock() {
        // A plugin/addon stream or manifest segment pointing into the
        // LAN: refused while the opt-in is OFF, allowed when the
        // owner turned it ON for a local media server.
        listOf(
            "http://192.168.1.50:8096/Videos/1/stream.mkv",
            "https://10.0.0.5/movie.m3u8",
            "http://172.16.0.9/segment.ts",
            "http://nas.local:32400/library/parts/1/file.mkv",
            "http://router.lan/video.mp4",
            "https://[fd00::1]/movie.mp4",
            "http://100.64.0.1/stream",
            "http://127.0.0.2:8080/stream",
            "http://foo.localhost/stream",
            "http://0x7f000001/stream",
        ).forEach {
            assertTrue("opt-in OFF blocks playback: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, false))
            assertFalse("opt-in ON allows playback: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, true))
        }
    }

    @Test
    fun playbackAppLoopbackAlwaysAllowed() {
        // The app's own P2P daemon serves playback from loopback;
        // it must keep working with the opt-in OFF.
        listOf(
            "http://127.0.0.1:8080/stream/test",
            "http://localhost:8080/stream/test",
            "http://localhost.:8080/stream/test",
            "http://[::1]:8080/stream/test",
        ).forEach {
            assertFalse("app loopback OFF: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, false))
            assertFalse("app loopback ON: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, true))
        }
        assertTrue(PrivateHostPolicy.isAppLoopbackHost("127.0.0.1"))
        assertTrue(PrivateHostPolicy.isAppLoopbackHost("[::1]"))
        assertFalse(PrivateHostPolicy.isAppLoopbackHost("127.0.0.2"))
        assertFalse(PrivateHostPolicy.isAppLoopbackHost("foo.localhost"))
        assertFalse(PrivateHostPolicy.isAppLoopbackHost("192.168.1.1"))
        assertFalse(PrivateHostPolicy.isAppLoopbackHost(null))
    }

    @Test
    fun playbackPublicAllowedBothStates() {
        listOf(
            "https://cdn.example.com/video.mp4",
            // Public cleartext is the owner's pending base-cleartext
            // decision; this hook judges only the host.
            "http://cdn.example.com/video.mp4",
            "https://8.8.8.8/stream.m3u8",
        ).forEach {
            assertFalse("public OFF: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, false))
            assertFalse("public ON: $it", PrivateHostPolicy.shouldBlockPlaybackRequest(it, true))
        }
        // Non-HTTP schemes are not judged here; unparseable HTTP(S)
        // fails closed while the opt-in is OFF.
        assertFalse(PrivateHostPolicy.shouldBlockPlaybackRequest("file:///data/movie.mkv", false))
        assertTrue(PrivateHostPolicy.shouldBlockPlaybackRequest("http://exa mple.com/", false))
        assertFalse(PrivateHostPolicy.shouldBlockPlaybackRequest("http://exa mple.com/", true))
    }

    @Test
    fun localNetworkSettingDefaultsOff() {
        // No initialize() in unit tests: the safe default must hold.
        assertFalse(LocalNetworkAccessSettings.isAllowed())
    }
}
