package com.tavro.core.js

import com.tavro.core.platform.sha256Digest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pins the JS bundle exactly as it was before the commonMain move (batch 6).
 * The hash pins are deliberate: any edit to the bundle — including the
 * security slice that removes the key host-function globals from the
 * polyfill header — must update them in the same change, so a silent
 * bundle change can never ride along with an unrelated move.
 * The node-harness behaviour tests stay in androidUnitTest
 * (JsBindingsPolyfillTest); they exercise this same string.
 */
class JsBindingsCommonTest {

    private fun sha256Hex(text: String): String =
        sha256Digest(text.encodeToByteArray())
            .joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }

    @Test
    fun bundleHashesMatchPreMoveBehaviour() {
        assertEquals(130806, JsBindings.staticPolyfillCode.length)
        assertEquals(
            "a41a0d72be04a9616632004e6cfe687cec72bdc65e7c0c353f86f60b21c675a3",
            sha256Hex(JsBindings.staticPolyfillCode)
        )
        assertEquals(4529, JsBindings.staticCallCode.length)
        assertEquals(
            "b1378940fda31b5706696dd06c0d09ebae3866b1065b493c956200977e5995b6",
            sha256Hex(JsBindings.staticCallCode)
        )
        assertEquals(484, JsBindings.staticSettingsCallCode.length)
        assertEquals(
            "7ca4d2d624de169e766367f5ea0d6f1cea00c01e1f3c002faad66ba8c89fa558",
            sha256Hex(JsBindings.staticSettingsCallCode)
        )
    }

    @Test
    fun polyfillSectionsStayInOrder() {
        val code = JsBindings.staticPolyfillCode
        // First-occurrence order as pinned from the pre-move bundle. Some
        // names are referenced by an earlier section before their own
        // section defines them (TextEncoder, EmbedExtractor), so this is
        // the bundle's real order, not the polyfill function order.
        val markers = listOf(
            "globalThis.SCRAPER_ID",
            "createStorage",
            "__plugin_timers",
            "__native_fetch",
            "AbortController",
            "TextEncoder",
            "URLSearchParams",
            "CryptoJS",
            "__cheerio_attr",
            "EmbedExtractor",
            "__host_browser_resolve"
        )
        var previous = -1
        for (marker in markers) {
            val index = code.indexOf(marker)
            assertTrue(index > previous, "marker $marker out of order at $index after $previous")
            previous = index
        }
    }

    @Test
    fun callCodeShapeAndEscapingPinned() {
        val call = JsBindings.staticCallCode
        assertTrue(call.contains("module.exports.getStreams"))
        assertTrue(call.contains("__capture_result(JSON.stringify(result || []))"))
        // The Kotlin-escaped dollar in the tmdb-id regex must render as a
        // literal end-anchor in the JS, not leak the escape into the bundle.
        assertTrue(call.contains("\\d+$"), "tmdb id regex anchor missing")
        assertTrue(!call.contains("\${'$'}"), "template escape leaked into JS bundle")
        val settings = JsBindings.staticSettingsCallCode
        assertTrue(settings.contains("module.exports.onSettings"))
        assertTrue(settings.contains("__capture_result(JSON.stringify(layout || []))"))
    }
}
