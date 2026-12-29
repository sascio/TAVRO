package com.tavro.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class DohDnsTest {

    @Test
    fun parseDnsJson_extractsIpv4ARecordsWithoutReflection() {
        val payload = """
            {
              "Status": 0,
              "Answer": [
                { "name": "image.tmdb.org.", "type": 5, "TTL": 300, "data": "tmdb.cdn.net." },
                { "name": "tmdb.cdn.net.", "type": 1, "TTL": 300, "data": "104.16.61.155" },
                { "name": "tmdb.cdn.net.", "type": 1, "TTL": 300, "data": "104.16.62.155" }
              ]
            }
        """.trimIndent()

        val addresses = DohDns().parseDnsJson(payload, "image.tmdb.org")
        assertEquals(2, addresses.size)
        assertEquals("image.tmdb.org", addresses[0].hostName)
        assertEquals("104.16.61.155", addresses[0].hostAddress)
        assertEquals("104.16.62.155", addresses[1].hostAddress)
    }

    private fun addr(host: String, ip: String): InetAddress =
        InetAddress.getByAddress(host, InetAddress.getByName(ip).address)

    @Test
    fun parseDnsJson_dropsPrivateAnswersForPublicName() {
        // DNS rebinding shape: public name, private + public answers.
        val payload = """
            {
              "Status": 0,
              "Answer": [
                { "name": "evil.example.com.", "type": 1, "TTL": 60, "data": "192.168.1.1" },
                { "name": "evil.example.com.", "type": 1, "TTL": 60, "data": "127.0.0.1" },
                { "name": "evil.example.com.", "type": 1, "TTL": 60, "data": "93.184.216.34" }
              ]
            }
        """.trimIndent()

        val addresses = DohDns().parseDnsJson(payload, "evil.example.com")
        assertEquals(1, addresses.size)
        assertEquals("93.184.216.34", addresses[0].hostAddress)
    }

    @Test
    fun parseDnsJson_allPrivateAnswersYieldEmptySoRaceContinues() {
        val payload = """{"Status":0,"Answer":[{"name":"evil.example.com.","type":1,"TTL":60,"data":"10.0.0.5"}]}"""
        assertTrue(DohDns().parseDnsJson(payload, "evil.example.com").isEmpty())
        // Owner opt-in to local-network access lifts the filter.
        val optedIn = DohDns(allowLocalNetwork = { true }).parseDnsJson(payload, "evil.example.com")
        assertEquals(1, optedIn.size)
        assertEquals("10.0.0.5", optedIn[0].hostAddress)
    }

    @Test
    fun filterAnswers_mixedAnswersKeepOnlyPublic() {
        val dns = DohDns()
        val filtered = dns.filterAnswers(
            "cdn.example.com",
            listOf(addr("cdn.example.com", "192.168.0.9"), addr("cdn.example.com", "8.8.8.8")),
        )
        assertEquals(1, filtered.size)
        assertEquals("8.8.8.8", filtered[0].hostAddress)
    }

    @Test
    fun filterAnswers_allPrivateFailsClosed() {
        val dns = DohDns()
        try {
            dns.filterAnswers("evil.example.com", listOf(addr("evil.example.com", "169.254.1.1")))
            fail("expected UnknownHostException")
        } catch (e: UnknownHostException) {
            assertTrue(e.message!!.contains("Blocked DNS answer"))
        }
        // Local name resolving into the LAN is blocked too, until opt-in.
        try {
            dns.filterAnswers("nas.local", listOf(addr("nas.local", "192.168.1.50")))
            fail("expected UnknownHostException")
        } catch (e: UnknownHostException) {
            assertTrue(e.message!!.contains("Blocked DNS answer"))
        }
    }

    @Test
    fun filterAnswers_ipv6PrivateAnswerDropped() {
        val dns = DohDns()
        val ula = InetAddress.getByAddress(
            "evil.example.com",
            byteArrayOf(0xFD.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1),
        )
        val filtered = dns.filterAnswers(
            "evil.example.com",
            listOf(ula, addr("evil.example.com", "1.1.1.1")),
        )
        assertEquals(1, filtered.size)
        assertEquals("1.1.1.1", filtered[0].hostAddress)
    }

    @Test
    fun filterAnswers_literalsLocalhostAndOptInPassThrough() {
        val dns = DohDns()
        // Explicit literals are judged as written at each seam, not here.
        val literal = listOf(addr("192.168.1.1", "192.168.1.1"))
        assertEquals(literal, dns.filterAnswers("192.168.1.1", literal))
        val loopback = listOf(addr("localhost", "127.0.0.1"))
        assertEquals(loopback, dns.filterAnswers("localhost", loopback))
        // Owner opt-in lifts the answer filter entirely.
        val optedIn = DohDns(allowLocalNetwork = { true })
        val lan = listOf(addr("nas.local", "192.168.1.50"))
        assertEquals(lan, optedIn.filterAnswers("nas.local", lan))
    }

    @Test
    fun parseDnsJson_returnsEmptyOnNonZeroStatusOrMalformedPayload() {
        val nxdomain = """{"Status":3,"Answer":[]}"""
        assertTrue(DohDns().parseDnsJson(nxdomain, "missing.invalid").isEmpty())
        assertTrue(DohDns().parseDnsJson("not-json", "missing.invalid").isEmpty())
    }

    @Test
    fun resolveMetadataCacheMaxAgeSeconds_assignsSmartPerEndpointTtls() {
        val vaultHost = "euthopiar-vault.sehgalvansh716.workers.dev"
        val tmdbHost = "api.themoviedb.org"

        // 30 days: external_ids & find
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/550/external_ids"))
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399/external_ids"))
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/find/tt0137523"))

        // 14 days: images & person profiles
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/550/images"))
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399/images"))
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/person/1892"))

        // 3 days: season; 7 days: movie/tv detail paths
        assertEquals(259_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/tv/1399/season/1"))
        assertEquals(604_800, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/550"))
        assertEquals(604_800, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399"))

        // 12 hours: discover, popular, top_rated, now_playing, upcoming
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/discover/movie"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/popular"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/top_rated"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/now_playing"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/movie/upcoming"))

        // 6 hours: trending, default TMDB fallback, Nuvio catalogs, Cinemeta & static CDN; 24 hours: Nuvio meta & IMDb suggestions
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/trending/all/day"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/genre/movie/list"))
        assertEquals(86_400, resolveMetadataCacheMaxAgeSeconds("catalog.nuvio.tv", "/meta/movie/tt0137523.json"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("catalog.nuvio.tv", "/catalog/movie/popular-movies/search=dune.json"))
        assertEquals(86_400, resolveMetadataCacheMaxAgeSeconds("v3.sg.media-imdb.com", "/suggestion/b/breaking%20bad.json"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("v3-cinemeta.strem.io", "/meta/series/tt0944947.json"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("thearcreactorguy.github.io", "/Euthopiar-Catalogs/home_global.json"))

        // 12 hours: search
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(vaultHost, "/3/search/multi"))

        // Non-metadata hosts return null
        assertNull(resolveMetadataCacheMaxAgeSeconds("example.com", "/3/movie/550"))
    }
}
