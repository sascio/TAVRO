// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins the HTTP disk-cache store and force-cache header rewrite
 * exactly as the Android owner already behaves. Which endpoints
 * resolve to which max-age is pinned by the resolver's own test and
 * is deliberately not repeated here; this test takes the resolved
 * value as an input so the two cannot drift apart.
 */
class TavroHttpCachePinTest {

    @Test
    fun storeLayoutAndCapArePinned() {
        assertEquals("http_cache", TavroHttpCachePin.HTTP_CACHE_DIR)
        assertEquals(50L * 1024L * 1024L, TavroHttpCachePin.MAX_SIZE_BYTES)
        assertEquals(
            "/data/cache/http_cache",
            TavroHttpCachePin.httpCacheDirUnder("/data/cache"),
        )
        assertEquals(
            "/data/cache/http_cache",
            TavroHttpCachePin.httpCacheDirUnder("/data/cache/"),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroHttpCachePin.httpCacheDirUnder(" ")
        }
    }

    @Test
    fun rewriteOnlyForSuccessfulGetOnResolvedEndpoint() {
        assertTrue(TavroHttpCachePin.shouldRewrite("GET", 200, 21_600))
        assertTrue(TavroHttpCachePin.shouldRewrite("GET", 204, 21_600))
        assertTrue(TavroHttpCachePin.shouldRewrite("GET", 299, 21_600))
        // Error and redirect statuses pass through untouched.
        assertFalse(TavroHttpCachePin.shouldRewrite("GET", 199, 21_600))
        assertFalse(TavroHttpCachePin.shouldRewrite("GET", 300, 21_600))
        assertFalse(TavroHttpCachePin.shouldRewrite("GET", 404, 21_600))
        assertFalse(TavroHttpCachePin.shouldRewrite("GET", 500, 21_600))
        // Only GET is rewritten; the method match is exact-case.
        assertFalse(TavroHttpCachePin.shouldRewrite("POST", 200, 21_600))
        assertFalse(TavroHttpCachePin.shouldRewrite("HEAD", 200, 21_600))
        assertFalse(TavroHttpCachePin.shouldRewrite("get", 200, 21_600))
        // An endpoint the resolver does not recognise is untouched.
        assertFalse(TavroHttpCachePin.shouldRewrite("GET", 200, null))
    }

    @Test
    fun cacheControlValueIsExactWithFixedStaleWindow() {
        assertEquals(86_400, TavroHttpCachePin.STALE_WHILE_REVALIDATE_SECONDS)
        assertEquals(
            "public, max-age=21600, stale-while-revalidate=86400",
            TavroHttpCachePin.cacheControlValue(21_600),
        )
        // The stale window does not scale with the resolved TTL.
        assertEquals(
            "public, max-age=2592000, stale-while-revalidate=86400",
            TavroHttpCachePin.cacheControlValue(2_592_000),
        )
        assertEquals(
            "public, max-age=43200, stale-while-revalidate=86400",
            TavroHttpCachePin.rewrittenCacheControl("GET", 200, 43_200),
        )
        assertNull(TavroHttpCachePin.rewrittenCacheControl("POST", 200, 43_200))
        assertNull(TavroHttpCachePin.rewrittenCacheControl("GET", 500, 43_200))
        assertNull(TavroHttpCachePin.rewrittenCacheControl("GET", 200, null))
    }

    @Test
    fun headerRewriteShapeIsPinned() {
        assertEquals("Cache-Control", TavroHttpCachePin.REPLACED_RESPONSE_HEADER)
        assertEquals(
            listOf("Pragma", "Age", "Expires"),
            TavroHttpCachePin.REMOVED_RESPONSE_HEADERS,
        )
    }

    @Test
    fun initIsOnceOnlyWithUncachedFallback() {
        assertEquals(
            TavroHttpCachePin.InitOutcome.INSTALLED,
            TavroHttpCachePin.initOutcome(
                alreadyInstalled = false,
                constructionSucceeded = true,
            ),
        )
        assertEquals(
            TavroHttpCachePin.InitOutcome.FAILED_UNCACHED_FALLBACK,
            TavroHttpCachePin.initOutcome(
                alreadyInstalled = false,
                constructionSucceeded = false,
            ),
        )
        // A later attempt is ignored whatever it would have built.
        assertEquals(
            TavroHttpCachePin.InitOutcome.ALREADY_INSTALLED_IGNORED,
            TavroHttpCachePin.initOutcome(
                alreadyInstalled = true,
                constructionSucceeded = true,
            ),
        )
        assertEquals(
            TavroHttpCachePin.InitOutcome.ALREADY_INSTALLED_IGNORED,
            TavroHttpCachePin.initOutcome(
                alreadyInstalled = true,
                constructionSucceeded = false,
            ),
        )
        assertTrue(TavroHttpCachePin.INIT_IS_ONCE_ONLY)
        assertTrue(TavroHttpCachePin.INIT_FAILURE_FALLS_BACK_TO_UNCACHED)
        assertTrue(TavroHttpCachePin.EARLY_CALLS_MAY_RUN_UNCACHED)
    }

    @Test
    fun metadataClientUsesCacheOnlyOnceInstalled() {
        assertFalse(TavroHttpCachePin.metadataClientUsesDiskCache(cacheInstalled = false))
        assertTrue(TavroHttpCachePin.metadataClientUsesDiskCache(cacheInstalled = true))
        assertTrue(TavroHttpCachePin.ONLY_METADATA_CLIENT_HAS_DISK_CACHE)
    }

    @Test
    fun evictionAndAccountingShapeIsPinned() {
        assertTrue(TavroHttpCachePin.EVICT_VIA_STORE_API_ONLY)
        assertTrue(TavroHttpCachePin.ACCOUNTED_IN_METADATA_TOTAL)
    }

    @Test
    fun storeIsSiblingOfSnapshotRootsNotNested() {
        // The HTTP store sits beside the Wave 13 snapshot roots
        // under the same cache directory, never inside one, so
        // snapshot pruning can never reach into the live store.
        assertFalse(
            TavroHttpCachePin.HTTP_CACHE_DIR.startsWith(
                TavroMetadataCachePin.TMDB_DIR + "/",
            ),
        )
        assertFalse(
            TavroHttpCachePin.HTTP_CACHE_DIR.startsWith(
                TavroMetadataCachePin.ANILIST_DIR + "/",
            ),
        )
        assertFalse(
            TavroMetadataCachePin.allRoots.contains(TavroHttpCachePin.HTTP_CACHE_DIR),
        )
    }
}
