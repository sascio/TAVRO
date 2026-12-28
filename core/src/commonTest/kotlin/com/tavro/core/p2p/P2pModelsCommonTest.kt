package com.tavro.core.p2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class P2pModelsCommonTest {

    private val hash = "0123456789abcdef0123456789abcdef01234567"

    @Test
    fun magnetUriRoundTripsThroughExtractor() {
        val magnet = buildP2pMagnetUri(hash, listOf("udp://tracker.example:1337/announce"))
        val request = extractP2pStreamRequest(magnet, fallbackInfoHash = null)
        assertEquals(hash, request?.infoHash)
        assertEquals(listOf("udp://tracker.example:1337/announce"), request?.trackers)
    }

    @Test
    fun extractorDecodesDisplayNameAndTrackers() {
        val magnet = "magnet:?xt=urn:btih:$hash&dn=Dune+Part+Two&tr=udp%3A%2F%2Ftracker.example%3A1337"
        val request = extractP2pStreamRequest(magnet, fallbackInfoHash = null)
        assertEquals("Dune Part Two", request?.filename)
        assertEquals(listOf("udp://tracker.example:1337"), request?.trackers)
    }

    @Test
    fun canonicalHashLowercasesAndRejectsGarbage() {
        assertEquals(hash, canonicalP2pInfoHash(hash.uppercase()))
        assertNull(extractP2pStreamRequest("https://example.com/movie.mkv", fallbackInfoHash = null))
        assertNull(extractP2pStreamRequest(null, fallbackInfoHash = null))
    }

    @Test
    fun base32HashDecodesToLowercaseHex() {
        // 32-char Base32 of 20 zero bytes is all 'A's.
        assertEquals("00".repeat(20), decodeBase32ToHex("A".repeat(32)))
        assertNull(decodeBase32ToHex("not-base32"))
    }
}
