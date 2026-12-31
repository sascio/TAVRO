// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the metadata disk-cache layout, TTLs and caps exactly as the
 * three Android owners already use them, relative to the platform
 * cache directory. Cache loss is a refetch, not data loss — what
 * this test makes loud is a silent freshness, quota or
 * stale-on-failure change during the common storage move.
 */
class TavroMetadataCachePinTest {

    @Test
    fun rootsAndFixedPathsArePinned() {
        assertEquals("tmdb_disk_cache", TavroMetadataCachePin.TMDB_DIR)
        assertEquals("anilist_cache", TavroMetadataCachePin.ANILIST_DIR)
        // Extras nest inside the TMDB root, they are not a sibling.
        assertEquals("tmdb_disk_cache/extras", TavroMetadataCachePin.EXTRAS_DIR)
        assertEquals(
            listOf("tmdb_disk_cache", "anilist_cache"),
            TavroMetadataCachePin.allRoots,
        )
        assertEquals(
            listOf(
                "tmdb_disk_cache/anime.json",
                "tmdb_disk_cache/progressive_global.json",
                "tmdb_disk_cache/topten.json",
                "tmdb_disk_cache/imdb_map.json",
                "tmdb_disk_cache/logo_map.json",
                "tmdb_disk_cache/extras/person_name_map.json",
            ),
            TavroMetadataCachePin.allFixedRelativePaths,
        )
        assertEquals(
            TavroMetadataCachePin.allFixedRelativePaths.size,
            TavroMetadataCachePin.allFixedRelativePaths.toSet().size,
        )
    }

    @Test
    fun perItemPathsArePinned() {
        assertEquals(
            "tmdb_disk_cache/home_global.json",
            TavroMetadataCachePin.homeCatalogRelativePath("global"),
        )
        assertEquals(
            "tmdb_disk_cache/home_india_all.json",
            TavroMetadataCachePin.homeCatalogRelativePath("india_all"),
        )
        assertEquals(
            "tmdb_disk_cache/details/movie_550.json",
            TavroMetadataCachePin.detailsRelativePath("movie", "550"),
        )
        assertEquals(
            "tmdb_disk_cache/details/tv_1399.json",
            TavroMetadataCachePin.detailsRelativePath("tv", "1399"),
        )
        assertEquals(
            "tmdb_disk_cache/seasons/1399_s1.json",
            TavroMetadataCachePin.seasonRelativePath("1399", 1),
        )
        assertEquals(
            "tmdb_disk_cache/search/" + "a".repeat(64) + ".json",
            TavroMetadataCachePin.searchRelativePath("a".repeat(64)),
        )
        assertEquals(
            "tmdb_disk_cache/extras/branding/movie_550_IN.json",
            TavroMetadataCachePin.brandingRelativePath("movie:550:IN"),
        )
        assertEquals(
            "tmdb_disk_cache/extras/seasons/tv_1399_s1.json",
            TavroMetadataCachePin.seasonExtrasRelativePath("tv:1399:s1"),
        )
        assertEquals(
            "tmdb_disk_cache/extras/persons/287.json",
            TavroMetadataCachePin.personRelativePath("287"),
        )
        assertEquals(
            "anilist_cache/" + "b".repeat(40) + ".json",
            TavroMetadataCachePin.anilistRelativePath("b".repeat(40)),
        )
    }

    @Test
    fun invalidPathInputsAreRefused() {
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.homeCatalogRelativePath("Global")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.homeCatalogRelativePath("../global")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.detailsRelativePath("person", "550")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.detailsRelativePath("movie", "")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.seasonRelativePath("1399", 0)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.searchRelativePath("a".repeat(63))
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.searchRelativePath("A".repeat(64))
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.anilistRelativePath("b".repeat(64))
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.under("", TavroMetadataCachePin.ANIME_RELATIVE_PATH)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.under("/cache", "../anilist_cache/x.json")
        }
    }

    @Test
    fun sanitizeMatchesBothOwnersExactly() {
        assertEquals("movie_550_IN", TavroMetadataCachePin.sanitizeFileToken("movie:550:IN"))
        assertEquals("a_b_c", TavroMetadataCachePin.sanitizeFileToken("a/b\\c"))
        assertEquals("A.B-c_d", TavroMetadataCachePin.sanitizeFileToken("A.B-c_d"))
        assertEquals("__", TavroMetadataCachePin.sanitizeFileToken(" é"))
        assertEquals("", TavroMetadataCachePin.sanitizeFileToken(""))
    }

    @Test
    fun ttlsAndCapsArePinnedPerOwner() {
        val hour = 60L * 60L * 1000L
        val day = 24L * hour
        assertEquals(6L * hour, TavroMetadataCachePin.CATALOG_TTL_MS)
        assertEquals(12L * hour, TavroMetadataCachePin.SEARCH_TTL_MS)
        assertEquals(7L * day, TavroMetadataCachePin.DETAILS_TTL_MS)
        assertEquals(3L * day, TavroMetadataCachePin.SEASON_TTL_MS)
        assertEquals(14L * day, TavroMetadataCachePin.LOGO_MAP_TTL_MS)
        assertEquals(30L * day, TavroMetadataCachePin.IMDB_MAP_TTL_MS)
        assertEquals(7L * day, TavroMetadataCachePin.BRANDING_TTL_MS)
        assertEquals(14L * day, TavroMetadataCachePin.PERSON_TTL_MS)
        assertEquals(24L * hour, TavroMetadataCachePin.ANILIST_SEARCH_TTL_MS)
        assertEquals(7L * day, TavroMetadataCachePin.ANILIST_BY_ID_TTL_MS)
        assertEquals(48L * hour, TavroMetadataCachePin.STATIC_BUNDLE_MAX_AGE_MS)
        assertEquals(24L * hour, TavroMetadataCachePin.STATIC_BUNDLE_FUTURE_SKEW_MS)
        assertEquals(2, TavroMetadataCachePin.SEARCH_CACHE_SCHEMA)
        assertEquals(400, TavroMetadataCachePin.MAX_DETAILS_FILES)
        assertEquals(300, TavroMetadataCachePin.MAX_SEASON_FILES)
        assertEquals(150, TavroMetadataCachePin.MAX_SEARCH_FILES)
        assertEquals(220, TavroMetadataCachePin.MAX_EXTRAS_FILES_PER_DIR)
        assertEquals(2500, TavroMetadataCachePin.MAX_LOGO_MAP_ENTRIES)
        assertEquals(-1, TavroMetadataCachePin.NO_FILE_CAP)
        assertEquals(32, TavroMetadataCachePin.TMDB_PRUNE_HEADROOM)
        assertEquals(24, TavroMetadataCachePin.EXTRAS_PRUNE_HEADROOM)
        assertTrue(TavroMetadataCachePin.TMDB_WRITE_IS_ATOMIC)
        assertTrue(TavroMetadataCachePin.EXTRAS_WRITE_IS_ATOMIC)
        assertFalse(TavroMetadataCachePin.ANILIST_WRITE_IS_ATOMIC)
    }

    @Test
    fun freshnessAsymmetryIsPinned() {
        val ttl = TavroMetadataCachePin.DETAILS_TTL_MS
        // Per-item: age in 0 until ttl, future savedAt is stale.
        assertTrue(TavroMetadataCachePin.isItemFresh(1_000L, 1_000L, ttl))
        assertTrue(TavroMetadataCachePin.isItemFresh(1_000L, 1_000L + ttl - 1L, ttl))
        assertFalse(TavroMetadataCachePin.isItemFresh(1_000L, 1_000L + ttl, ttl))
        assertFalse(TavroMetadataCachePin.isItemFresh(2_000L, 1_000L, ttl))
        // Stale-on-failure read: any past snapshot qualifies.
        assertTrue(TavroMetadataCachePin.isItemFresh(1_000L, Long.MAX_VALUE - 1L, Long.MAX_VALUE))
        // Whole-file: no lower bound, future savedAt still fresh.
        assertTrue(TavroMetadataCachePin.isSnapshotFresh(2_000L, 1_000L, ttl))
        assertTrue(TavroMetadataCachePin.isSnapshotFresh(1_000L, 1_000L + ttl - 1L, ttl))
        assertFalse(TavroMetadataCachePin.isSnapshotFresh(1_000L, 1_000L + ttl, ttl))
        // Static bundle window: -24h skew to +48h, both inclusive.
        val maxAge = TavroMetadataCachePin.STATIC_BUNDLE_MAX_AGE_MS
        val skew = TavroMetadataCachePin.STATIC_BUNDLE_FUTURE_SKEW_MS
        assertTrue(TavroMetadataCachePin.isStaticBundleFresh(10_000L + skew, 10_000L))
        assertFalse(TavroMetadataCachePin.isStaticBundleFresh(10_000L + skew + 1L, 10_000L))
        assertTrue(TavroMetadataCachePin.isStaticBundleFresh(10_000L, 10_000L + maxAge))
        assertFalse(TavroMetadataCachePin.isStaticBundleFresh(10_000L, 10_000L + maxAge + 1L))
    }

    @Test
    fun pruneDeleteCountMatchesBothOwners() {
        // At or under cap: nothing goes.
        assertEquals(0, TavroMetadataCachePin.pruneDeleteCount(400, 400, 32))
        assertEquals(0, TavroMetadataCachePin.pruneDeleteCount(10, 400, 32))
        // Overflow plus headroom, per owner.
        assertEquals(33, TavroMetadataCachePin.pruneDeleteCount(401, 400, 32))
        assertEquals(25, TavroMetadataCachePin.pruneDeleteCount(221, 220, 24))
        assertEquals(182, TavroMetadataCachePin.pruneDeleteCount(300, 150, 32))
        // Never more than the directory holds.
        assertEquals(10, TavroMetadataCachePin.pruneDeleteCount(10, 1, 32))
        assertFailsWith<IllegalArgumentException> {
            TavroMetadataCachePin.pruneDeleteCount(-1, 400, 32)
        }
    }

    @Test
    fun underAndTempSiblingAreExact() {
        assertEquals(
            "/cache/tmdb_disk_cache/anime.json",
            TavroMetadataCachePin.under("/cache/", TavroMetadataCachePin.ANIME_RELATIVE_PATH),
        )
        assertEquals(
            "/cache/anilist_cache/" + "b".repeat(40) + ".json",
            TavroMetadataCachePin.under(
                "/cache",
                TavroMetadataCachePin.anilistRelativePath("b".repeat(40)),
            ),
        )
        assertEquals(
            "tmdb_disk_cache/imdb_map.json.tmp",
            TavroMetadataCachePin.tempSiblingRelativePath(
                TavroMetadataCachePin.IMDB_MAP_RELATIVE_PATH,
            ),
        )
    }
}
