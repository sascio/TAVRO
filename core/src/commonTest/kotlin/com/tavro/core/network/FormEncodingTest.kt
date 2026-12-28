package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Golden vectors for the common form encoder. These are the exact bytes
 * OkHttp's FormBody produced for the RealDebrid client before Wave 2;
 * the androidUnitTest suite additionally compares the encoder against
 * the real FormBody implementation character by character.
 */
class FormEncodingTest {

    @Test
    fun spaceBecomesPlusAndPlusAndPercentAreEncoded() {
        assertEquals("a+b%2Bc%25d", encodeFormComponent("a b+c%d"))
        assertEquals("%2520", encodeFormComponent("%20"))
    }

    @Test
    fun reservedSetIsPercentEncoded() {
        assertEquals(
            "%22%27%3C%3E%23%26%3D%2B%25",
            encodeFormComponent("\"'<>#&=+%"),
        )
    }

    @Test
    fun unreservedPunctuationStaysLiteral() {
        // Notably '/', ':' and '?' — magnet links and hoster URLs keep
        // their shape, exactly as FormBody sent them.
        val literal = "!\$()*,-./:;?@[\\]^_`{|}~"
        assertEquals(literal, encodeFormComponent(literal))
    }

    @Test
    fun controlAndNonAsciiEncodeAsUtf8Bytes() {
        assertEquals("%0A%09%00%7F", encodeFormComponent("\n\t\u0000\u007F"))
        assertEquals("%C3%A9", encodeFormComponent("é"))
        assertEquals("%E2%82%B9", encodeFormComponent("₹"))
        assertEquals("%F0%9F%98%80", encodeFormComponent("😀"))
    }

    @Test
    fun magnetLinkMatchesFormBodyBytes() {
        val magnet = "magnet:?xt=urn:btih:ABC&dn=My Movie+Plus%20Encoded"
        assertEquals(
            "magnet=magnet:?xt%3Durn:btih:ABC%26dn%3DMy+Movie%2BPlus%2520Encoded",
            encodeFormBody(listOf("magnet" to magnet)).decodeToString(),
        )
    }

    @Test
    fun hosterLinkMatchesFormBodyBytes() {
        val link = "https://host.example/file name.mkv?token=a+b&x=1"
        assertEquals(
            "link=https://host.example/file+name.mkv?token%3Da%2Bb%26x%3D1",
            encodeFormBody(listOf("link" to link)).decodeToString(),
        )
    }

    @Test
    fun multipleFieldsJoinInOrderAndEmptyStaysEmpty() {
        assertEquals(
            "files=all&empty=",
            encodeFormBody(listOf("files" to "all", "empty" to "")).decodeToString(),
        )
        assertEquals("", encodeFormBody(emptyList()).decodeToString())
        assertEquals("application/x-www-form-urlencoded", FORM_CONTENT_TYPE)
    }
}
