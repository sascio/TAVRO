package com.tavro.core.js.host

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Wave 11 pin tests for [PluginHostContract]. These freeze the JS host
 * surface the plugin-runtime wave must preserve (and the credential
 * surface it must not resurrect). If a future change intentionally
 * alters the contract, it updates the pin and this test in the same
 * change, with the reason recorded — never silently.
 */
class PluginHostContractTest {

    @Test
    fun survivingHostFunctionsAreExactlyTheSixPluginFacingNames() {
        assertEquals(
            listOf(
                "__plugin_sleep",
                "__get_scraper_id",
                "__get_scraper_settings",
                "__get_call_args",
                "__capture_result",
                "__host_browser_resolve",
            ),
            PluginHostContract.survivingHostFunctions,
        )
        assertEquals(
            listOf("log", "error", "warn", "info", "debug"),
            PluginHostContract.consoleMethods,
        )
        assertEquals(
            listOf("SCRAPER_ID", "SCRAPER_SETTINGS", "__CALL_ARGS__"),
            PluginHostContract.survivingJsGlobals,
        )
    }

    @Test
    fun securityRemovedSurfaceNeverOverlapsTheSurvivingSurface() {
        assertEquals(
            listOf("__get_tmdb_api_key", "__get_freekz_key_token"),
            PluginHostContract.hostFunctionsRemovedBySecurity,
        )
        assertEquals(
            listOf("TMDB_API_KEY", "FREEKZ_KEY_TOKEN"),
            PluginHostContract.jsGlobalsRemovedBySecurity,
        )
        val surviving = PluginHostContract.survivingHostFunctions +
            PluginHostContract.survivingJsGlobals
        val removed = PluginHostContract.hostFunctionsRemovedBySecurity +
            PluginHostContract.jsGlobalsRemovedBySecurity
        assertTrue(surviving.intersect(removed.toSet()).isEmpty())
        removed.forEach { name ->
            assertTrue(PluginHostContract.isRemovedBySecurity(name), name)
            assertFalse(PluginHostContract.isSurvivingHostFunction(name), name)
        }
        PluginHostContract.survivingHostFunctions.forEach { name ->
            assertTrue(PluginHostContract.isSurvivingHostFunction(name), name)
            assertFalse(PluginHostContract.isRemovedBySecurity(name), name)
        }
    }

    @Test
    fun timerClampAndBrowserDefaultsArePinned() {
        assertEquals(60_000L, PluginHostContract.MAX_PLUGIN_TIMER_DELAY_MS)
        assertEquals(20_000L, PluginHostContract.BROWSER_RESOLVE_DEFAULT_TIMEOUT_MS)
        assertFalse(PluginHostContract.BROWSER_RESOLVE_DEFAULT_STOP_ON_FIRST_MEDIA_MATCH)
        assertEquals(0L, PluginHostContract.BROWSER_RESOLVE_DEFAULT_EXTRA_DELAY_AFTER_LOAD_MS)
        assertTrue(PluginHostContract.BROWSER_RESOLVE_DEFAULT_AUTO_CLICK_PLAY_SELECTORS)
        assertFalse(PluginHostContract.BROWSER_RESOLVE_DEFAULT_AUTO_CLICK_SERVERS)
        // sniffMedia defaults deliberately differ from resolve defaults.
        assertEquals(15_000L, PluginHostContract.BROWSER_SNIFF_MEDIA_DEFAULT_TIMEOUT_MS)
        assertTrue(PluginHostContract.BROWSER_SNIFF_MEDIA_DEFAULT_STOP_ON_FIRST_MEDIA_MATCH)
        assertEquals(4_000L, PluginHostContract.BROWSER_SNIFF_MEDIA_DEFAULT_EXTRA_DELAY_AFTER_LOAD_MS)
    }

    @Test
    fun browserResolveKeysAreExactAndUnique() {
        assertEquals(
            listOf(
                "url", "headers", "userAgent", "timeoutMs", "waitForSelector",
                "waitForText", "evaluateJsAfterLoad", "urlSniffRegex",
                "stopOnFirstMediaMatch", "extraDelayAfterLoadMs",
                "autoClickPlaySelectors", "autoClickServers",
            ),
            PluginHostContract.browserResolveRequestKeys,
        )
        assertEquals(
            listOf(
                "finalUrl", "html", "cookieString", "cookies", "userAgent",
                "sniffedUrls", "sniffedMedia", "sniffedSubtitles",
            ),
            PluginHostContract.browserResolveResultKeys,
        )
        assertEquals("jsResult", PluginHostContract.BROWSER_RESOLVE_OPTIONAL_RESULT_KEY)
        assertEquals(
            listOf("url", "headers", "mimeType", "isSubtitles"),
            PluginHostContract.sniffedMediaKeys,
        )
        assertEquals(
            listOf("url", "lang", "name"),
            PluginHostContract.sniffedSubtitleKeys,
        )
        listOf(
            PluginHostContract.browserResolveRequestKeys,
            PluginHostContract.browserResolveResultKeys,
            PluginHostContract.sniffedMediaKeys,
            PluginHostContract.sniffedSubtitleKeys,
            PluginHostContract.browserResolveUnavailableErrorKeys,
            PluginHostContract.browserResolveFailureErrorKeys,
        ).forEach { keys ->
            assertEquals(keys.size, keys.toSet().size, "duplicate key in $keys")
        }
    }

    @Test
    fun browserResolveErrorShapesKeepTheirCurrentAsymmetry() {
        // Unavailable (no resolver/provider) is narrower than failure
        // (resolver threw). Current behaviour, pinned as-is.
        assertEquals(
            listOf("error", "sniffedUrls", "sniffedMedia"),
            PluginHostContract.browserResolveUnavailableErrorKeys,
        )
        assertEquals(
            listOf(
                "error", "finalUrl", "html", "cookieString", "cookies",
                "userAgent", "sniffedUrls", "sniffedMedia", "sniffedSubtitles",
            ),
            PluginHostContract.browserResolveFailureErrorKeys,
        )
        assertTrue(
            PluginHostContract.browserResolveFailureErrorKeys.containsAll(
                PluginHostContract.browserResolveUnavailableErrorKeys,
            ),
        )
    }

    @Test
    fun targetHostApiShapeHasNoLegacyPlatformLeak() {
        assertEquals(
            listOf("browserResolver", "http", "defaultUserAgent"),
            PluginHostContract.targetHostApiProperties,
        )
        assertEquals(
            listOf("okHttpClient", "tmdbBridge", "subDlClient", "aniSkipClient"),
            PluginHostContract.legacyHostApiProperties,
        )
        assertTrue(
            PluginHostContract.targetHostApiProperties
                .intersect(PluginHostContract.legacyHostApiProperties.toSet())
                .isEmpty(),
        )
    }
}
