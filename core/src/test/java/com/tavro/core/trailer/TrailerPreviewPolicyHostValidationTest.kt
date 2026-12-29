package com.tavro.core.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Backported PR #32 host-validation cases, run against the shipped
 * Android :core parser so localhost./0x7f000001/.lan bypasses stay
 * closed in the actual app, in parity with the :shared copy.
 *
 * Host validation for the hand-rolled URL parser. This check is what
 * keeps catalog-supplied trailer URLs off local/private hosts, so it must be
 * at least as strict as the Android java.net.URI original — which rejected
 * underscore/unicode hosts via a null URI.getHost() — and stricter where the
 * original was weak (trailing-dot blocklist bypass, numeric IP forms).
 */
class TrailerPreviewPolicyHostValidationTest {

    private fun direct(host: String) = "https://$host/trailer.mp4"

    @Test
    fun legitimatePublicHostsStillAccepted() {
        listOf(
            "cdn.example.com",
            "media-1.example.org",
            "a.b.example.co.uk",
            "123.example.com", // numeric subdomain label is fine
            "0x7f000001.example.com", // hex-looking label under a real domain is DNS, not an IP
            "xn--mnchen-3ya.de", // punycode IDN
            "cdn.example.xn--p1ai", // punycode TLD
            "CDN.Example.COM", // host case does not matter
        ).forEach { assertEquals("expected accept for $it", direct(it), TrailerPreviewPolicy.directMediaUrl(direct(it))) }
        val withPort = "https://cdn.example.com:443/trailer.mp4"
        assertEquals(withPort, TrailerPreviewPolicy.directMediaUrl(withPort))
    }

    @Test
    fun malformedHostShapesRejected() {
        listOf(
            "my_host.example.com", // underscore: URI.getHost() was null
            "_cdn.example.com",
            "münchen.example", // raw unicode/IDN: punycode only
            "cdn.münchen.example",
            "youtube。com", // ideographic full stop is not a label separator
            ".cdn.example.com", // leading dot
            "cdn..example.com", // double dot / empty label
            "cdn.example.com.", // trailing dot
            "-cdn.example.com", // label starting with hyphen
            "cdn-.example.com", // label ending with hyphen
            "cdn.example.c", // one-letter TLD does not exist
            "cdn.example.c0m", // digit in TLD
            "cdn", // single-label intranet name
            "nas",
            "a".repeat(64) + ".example.com", // label over 63 chars
        ).forEach { assertNull("expected reject for $it", TrailerPreviewPolicy.directMediaUrl(direct(it))) }
    }

    @Test
    fun localhostAndLocalSuffixVariantsRejected() {
        listOf(
            "localhost",
            "localhost.", // trailing dot used to bypass the exact-match check
            "foo.localhost",
            "foo.localhost.",
            "printer.local",
            "printer.local.",
            "host.internal",
            "host.home.arpa",
            "router.lan",
            "nas.home",
            "server.corp",
            "server.intranet",
            "server.localdomain",
            // Reserved/local suffixes PrivateHostPolicy also blocks at
            // every other seam; trailer must not be the one gap.
            "nas.private",
            "gateway.router",
            "host.gateway",
            "host.invalid",
            "hidden.onion",
            "host.alt",
            "host.broadcasthost",
            "cdn.example", // RFC 2606 reserved TLD, never a real CDN
            "cdn.test",
            // Blocked platform hosts must not slip past with a trailing dot.
            "youtube.com.",
            "www.youtube.com.",
            "r1.googlevideo.com.",
        ).forEach { assertNull("expected reject for $it", TrailerPreviewPolicy.directMediaUrl(direct(it))) }
    }

    @Test
    fun privateAndLoopbackIpFormsRejected() {
        listOf(
            "127.0.0.1",
            "127.1", // short form
            "0177.0.0.1", // octal
            "2130706433", // single decimal integer
            "0x7f000001", // single hex integer
            "0X7F000001",
            "0x7f.1", // mixed hex/short form
            "0x7f.0.0.1",
            "192.168.1.5",
            "10.0.0.5",
            "172.16.0.5",
            "0.0.0.0",
            "3232235521", // 192.168.0.1 as one integer
            "8.8.8.8", // public IP literals were already rejected by the original
            "1.2.3.4.5", // numeric TLD
        ).forEach { assertNull("expected reject for $it", TrailerPreviewPolicy.directMediaUrl(direct(it))) }
    }

    @Test
    fun bracketedIpLiteralsRejected() {
        listOf(
            "[::1]",
            "[::ffff:127.0.0.1]",
            "[fe80::1]",
            "[v1.fe80::a+en1]", // IPvFuture
            "[localhost]", // brackets around a name are not a host
            "[cdn.example.com]",
        ).forEach { assertNull("expected reject for $it", TrailerPreviewPolicy.directMediaUrl(direct(it))) }
    }

    @Test
    fun authorityConfusionRejected() {
        val id = "dQw4w9WgXcQ"
        listOf(
            // Backslash: URI rejected it; some players read it as '/'.
            "https://cdn.example.com/a\\b.mp4",
            "https://cdn.example.com\\@evil.example/trailer.mp4",
            "https://www.youtube.com\\@evil.example/watch?v=$id",
            // Extra colon smuggled into the host part.
            "https://cdn.example.com:443:443/trailer.mp4",
            "https://a:b:443/trailer.mp4",
            // Percent-encoded host characters.
            "https://cdn%2eexample.com/trailer.mp4",
            "https://%6cocalhost/trailer.mp4",
            // Non-ASCII letter that case-folds onto an ASCII one (long s).
            "httpſ://cdn.example.com/trailer.mp4",
        ).forEach {
            assertNull("expected direct reject for $it", TrailerPreviewPolicy.directMediaUrl(it))
            assertNull("expected youtube reject for $it", TrailerPreviewPolicy.youtubeId(it))
        }
        // The same strictness must not break ordinary YouTube URLs.
        assertEquals(id, TrailerPreviewPolicy.youtubeId("https://www.youtube.com:443/watch?v=$id"))
        assertEquals(id, TrailerPreviewPolicy.youtubeId("HTTPS://WWW.YOUTUBE.COM/watch?v=$id"))
        assertNull(TrailerPreviewPolicy.youtubeId("https://www.youtube.com./watch?v=$id"))
        assertNull(TrailerPreviewPolicy.youtubeId("https://münchen.youtube.com/watch?v=$id"))
    }

    @Test
    fun overlongUrlsRejected() {
        val base = "https://cdn.example.com/trailer.mp4?sig="
        val atCap = base + "a".repeat(8192 - base.length)
        assertEquals(8192, atCap.length)
        assertEquals(atCap, TrailerPreviewPolicy.directMediaUrl(atCap))
        assertNull(TrailerPreviewPolicy.directMediaUrl(atCap + "a"))
        // The cap covers the YouTube form too, not only direct media.
        val id = "dQw4w9WgXcQ"
        val ytBase = "https://www.youtube.com/watch?v=$id&pad="
        val ytAtCap = ytBase + "a".repeat(8192 - ytBase.length)
        assertEquals(id, TrailerPreviewPolicy.youtubeId(ytAtCap))
        assertNull(TrailerPreviewPolicy.youtubeId(ytAtCap + "a"))
    }
}
