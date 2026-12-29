package com.tavro.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

class UrlCodecTest {

    @Test
    fun encodeMatchesUrlEncoderSemantics() {
        assertEquals("Dune+Part+Two", urlEncodeUtf8("Dune Part Two"))
        assertEquals("a.b-c*d_e", urlEncodeUtf8("a.b-c*d_e"))
        assertEquals("%7E%21%40%23", urlEncodeUtf8("~!@#"))
        // UTF-8 bytes, uppercase hex — same as URLEncoder.encode(..., "UTF-8").
        assertEquals("Am%C3%A9lie", urlEncodeUtf8("Amélie"))
    }

    @Test
    fun decodeMatchesUrlDecoderSemantics() {
        assertEquals("Dune Part Two", urlDecodeUtf8("Dune+Part+Two"))
        assertEquals("Amélie", urlDecodeUtf8("Am%C3%A9lie"))
        assertFails { urlDecodeUtf8("%zz") }
    }

    @Test
    fun uriPathExtractsDecodedPath() {
        assertEquals("/movies/Dune Part Two.mkv", uriPathOrNull("https://cdn.example/movies/Dune%20Part%20Two.mkv?x=1"))
        assertNull(uriPathOrNull("magnet:?xt=urn:btih:abc"))
    }
}
