// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins the Security redirect policy (`2f4ee57`) in its commonMain
 * home (Wave 6): the opt-in lifts ONLY the private-host block, in
 * both states, on every hop. Hosts use example.com — `.invalid` /
 * `.example` suffixes are themselves blocked by the policy.
 */
class PrivateHostPolicyTest {

    @Test
    fun privateHostMatrix() {
        for (host in listOf(
            "localhost", "localhost.", "127.0.0.1", "0x7f000001", "10.0.0.5",
            "192.168.1.1", "172.16.0.9", "169.254.1.1", "[::1]",
            "[fe80::1]", "nas.local", "router.lan", "intranet",
            "host.example", "host.test", "host.invalid", "",
        )) {
            assertTrue(PrivateHostPolicy.isPrivateOrLocalHost(host), host)
        }
        for (host in listOf(
            "example.com", "cdn.example.com", "8.8.8.8", "1.1.1.1",
            "[2606:4700:4700::1111]",
        )) {
            assertFalse(PrivateHostPolicy.isPrivateOrLocalHost(host), host)
        }
    }

    @Test
    fun blockedUrlHonoursOptInOnly() {
        assertTrue(PrivateHostPolicy.isBlockedUrl("http://192.168.1.1/x", false))
        assertFalse(PrivateHostPolicy.isBlockedUrl("http://192.168.1.1/x", true))
        assertFalse(PrivateHostPolicy.isBlockedUrl("https://example.com/x", false))
        // Schemeless private form cannot slip past.
        assertTrue(PrivateHostPolicy.isBlockedUrl("192.168.1.1/x", false))
        // Unparseable fails closed without the opt-in.
        assertTrue(PrivateHostPolicy.isBlockedUrl("http://exa mple.com/x", false))
    }

    @Test
    fun redirectPolicyHoldsWithLocalNetworkOptInOn() {
        // Public -> private: proceeds with the opt-in (same scheme),
        // refused without it.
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
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "http://cdn.example.com/a", "http://192.168.1.1/b",
                httpsOnly = false, allowLocalNetwork = false,
            )
        )
        // HTTPS -> HTTP downgrade refused in BOTH opt-in states, to a
        // public host, to the LAN, and without httpsOnly.
        for (allow in listOf(false, true)) {
            assertNotNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://cdn.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ), "downgrade public allow=$allow",
            )
            assertNotNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://192.168.1.1/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ), "downgrade LAN allow=$allow",
            )
            assertNotNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "http://other.example.com/b",
                    httpsOnly = true, allowLocalNetwork = allow,
                ), "downgrade httpsOnly allow=$allow",
            )
            assertNotNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "ftp://cdn.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                ), "non-HTTP allow=$allow",
            )
            // Same-scheme public hop and relative hop proceed in both.
            assertNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "https://other.example.com/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                )
            )
            assertNull(
                PrivateHostPolicy.redirectBlockReason(
                    "https://cdn.example.com/a", "/b",
                    httpsOnly = false, allowLocalNetwork = allow,
                )
            )
        }
        // httpsOnly: an http -> http hop is refused even though it is
        // not a downgrade.
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "http://cdn.example.com/a", "http://cdn.example.com/b",
                httpsOnly = true, allowLocalNetwork = true,
            )
        )
    }

    @Test
    fun redirectChainChecksEveryHopWithOptInOn() {
        val chain = listOf(
            "https://cdn.example.com/a" to "https://mirror.example.com/b",
            "https://mirror.example.com/b" to "https://192.168.1.1/c",
            "https://192.168.1.1/c" to "/d",
        )
        chain.forEach { (current, location) ->
            assertNull(
                PrivateHostPolicy.redirectBlockReason(
                    current, location, httpsOnly = false, allowLocalNetwork = true,
                ), "$current -> $location (opt-in)",
            )
        }
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                chain[1].first, chain[1].second,
                httpsOnly = false, allowLocalNetwork = false,
            )
        )
        assertNotNull(
            PrivateHostPolicy.redirectBlockReason(
                "https://192.168.1.1/c", "http://192.168.1.1/d",
                httpsOnly = false, allowLocalNetwork = true,
            )
        )
    }

    @Test
    fun crossHostRedirectStripsCredentials() {
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "https://other.example.com/b",
            )
        )
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://example.com/a", "https://sub.example.com/b",
            )
        )
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "http://cdn.example.com/a", "//192.168.1.1/b",
            )
        )
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "https://cdn.example.com/b",
            )
        )
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "/b",
            )
        )
        assertFalse(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://CDN.Example.COM/a", "https://cdn.example.com./b",
            )
        )
        // Unparseable location fails closed (strip).
        assertTrue(
            PrivateHostPolicy.shouldStripCredentialsOnRedirect(
                "https://cdn.example.com/a", "http://exa mple.com/b",
            )
        )
    }

    @Test
    fun redirectHopLimitIsBounded() {
        assertEquals(10, PrivateHostPolicy.MAX_REDIRECTS)
        assertFalse(PrivateHostPolicy.exceedsRedirectLimit(10))
        assertTrue(PrivateHostPolicy.exceedsRedirectLimit(11))
    }

    @Test
    fun resolveRedirectLocationShapes() {
        fun resolve(current: String, location: String) =
            PrivateHostPolicy.resolveRedirectLocation(current, location)
        assertEquals(
            "https://other.example.com/b?x=1",
            resolve("https://cdn.example.com/a", "https://other.example.com/b?x=1"),
        )
        assertEquals(
            "https://other.example.com/b",
            resolve("https://cdn.example.com/a", "//other.example.com/b"),
        )
        assertEquals(
            "https://cdn.example.com/b",
            resolve("https://cdn.example.com/a/c?old=1", "/b"),
        )
        assertEquals(
            "https://cdn.example.com/a/d",
            resolve("https://cdn.example.com/a/c", "d"),
        )
        assertEquals(
            "https://cdn.example.com/d",
            resolve("https://cdn.example.com/a/c", "../d"),
        )
        assertEquals(
            "https://cdn.example.com/a/c?new=2",
            resolve("https://cdn.example.com/a/c?old=1", "?new=2"),
        )
        assertEquals(
            "https://cdn.example.com/a/c?old=1#frag",
            resolve("https://cdn.example.com/a/c?old=1", "#frag"),
        )
        assertEquals(
            "ftp://cdn.example.com/b",
            resolve("https://cdn.example.com/a", "ftp://cdn.example.com/b"),
        )
        assertNull(resolve("https://cdn.example.com/a", "http://exa mple.com/b"))
        assertNull(resolve("not a url", "/b"))
        assertNull(resolve("https://cdn.example.com/a", ""))
    }
}
