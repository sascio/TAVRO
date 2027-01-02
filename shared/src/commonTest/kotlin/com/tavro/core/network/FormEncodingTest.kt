// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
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
    fun spaceAndPlusAndPercentAreEncoded() {
        // FormBody encodes space as %20, unlike URLEncoder's '+'.
        assertEquals("a%20b%2Bc%25d", encodeFormComponent("a b+c%d"))
        assertEquals("%2520", encodeFormComponent("%20"))
    }

    @Test
    fun reservedSetIsPercentEncoded() {
        assertEquals(
            "%21%22%23%24%26%27%28%29%2C%2F%3A%3B%3C%3D%3E%3F%40" +
                "%5B%5C%5D%5E%60%7B%7C%7D%7E%2B%25",
            encodeFormComponent("!\"#\$&'(),/:;<=>?@[\\]^`{|}~+%"),
        )
    }

    @Test
    fun unreservedPunctuationStaysLiteral() {
        // Only these four punctuation marks survive, as in FormBody.
        assertEquals("-._*", encodeFormComponent("-._*"))
        assertEquals("abcXYZ019", encodeFormComponent("abcXYZ019"))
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
            "magnet=magnet%3A%3Fxt%3Durn%3Abtih%3AABC%26dn%3DMy%20Movie%2BPlus%2520Encoded",
            encodeFormBody(listOf("magnet" to magnet)).decodeToString(),
        )
    }

    @Test
    fun hosterLinkMatchesFormBodyBytes() {
        val link = "https://host.example/file name.mkv?token=a+b&x=1"
        assertEquals(
            "link=https%3A%2F%2Fhost.example%2Ffile%20name.mkv%3Ftoken%3Da%2Bb%26x%3D1",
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
