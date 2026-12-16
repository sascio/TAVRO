package com.tavro.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audio/subtitle preference matching: codes, regional variants, ranking. */
class LanguageMatchingTest {

    @Test
    fun normalizeHandlesCaseRegionAndJunk() {
        assertEquals("en", LanguageMatching.normalize("EN"))
        assertEquals("pt-br", LanguageMatching.normalize(" pt_BR "))
        assertNull(LanguageMatching.normalize(null))
        assertNull(LanguageMatching.normalize(""))
        assertNull(LanguageMatching.normalize("   "))
        assertNull(LanguageMatching.normalize("und"))
        assertNull(LanguageMatching.normalize("UND"))
        assertNull(LanguageMatching.normalize("unknown"))
    }

    @Test
    fun primaryStripsRegion() {
        assertEquals("pt", LanguageMatching.primary("pt-BR"))
        assertEquals("en", LanguageMatching.primary("en-US"))
        assertEquals("zh", LanguageMatching.primary("zh-CN"))
        assertEquals("ja", LanguageMatching.primary("ja"))
        assertNull(LanguageMatching.primary("und"))
    }

    @Test
    fun exactMatchBeatsPrimaryMatch() {
        assertEquals(2, LanguageMatching.matchRank("en-GB", "en-gb"))
        assertEquals(2, LanguageMatching.matchRank("pt-BR", "pt_br"))
        assertEquals(1, LanguageMatching.matchRank("pt-BR", "pt"))
        assertEquals(1, LanguageMatching.matchRank("en", "en-US"))
        assertEquals(1, LanguageMatching.matchRank("en-US", "en"))
        assertEquals(0, LanguageMatching.matchRank("en", "pt"))
        assertEquals(2, LanguageMatching.matchRank("eng", "en")) // canonicalized
        assertEquals(0, LanguageMatching.matchRank(null, "en"))
        assertEquals(0, LanguageMatching.matchRank("en", null))
        assertEquals(0, LanguageMatching.matchRank("en", "und"))
        assertEquals(0, LanguageMatching.matchRank("", "en"))
    }

    @Test
    fun isMatchConvenience() {
        assertTrue(LanguageMatching.isMatch("ja", "ja"))
        assertTrue(LanguageMatching.isMatch("zh-CN", "zh"))
        assertFalse(LanguageMatching.isMatch("hi", "ta"))
        assertFalse(LanguageMatching.isMatch(null, "en"))
    }

    @Test
    fun bestIndexPrefersExactOverPrimaryAndKeepsFirstTie() {
        val candidates = listOf("fr", "en-US", "en-GB", "de")
        // primary match at index1 vs exact at index2 → exact wins
        assertEquals(2, LanguageMatching.bestIndex("en-GB", candidates))
        // only primary matches → first primary occurrence wins
        assertEquals(1, LanguageMatching.bestIndex("en", listOf("de", "en-US", "en-GB")))
        // no match → -1
        assertEquals(-1, LanguageMatching.bestIndex("ja", candidates))
        assertEquals(-1, LanguageMatching.bestIndex("en", emptyList()))
        // null candidates skipped safely
        assertEquals(1, LanguageMatching.bestIndex("pt", listOf(null, "pt-BR", null)))
    }

    @Test
    fun threeLetterIsoCodesMatchTwoLetterPreferences() {
        // Media3/MediaCodec metadata often reports ISO639-2 ("jpn","eng")
        assertEquals(2, LanguageMatching.matchRank("ja", "jpn"))
        assertEquals(2, LanguageMatching.matchRank("en", "eng"))
        assertEquals(1, LanguageMatching.matchRank("en-US", "eng"))
        assertEquals(2, LanguageMatching.matchRank("fra", "fr"))
        // Unknown three-letter codes stay unmatched (no false positives)
        assertEquals(0, LanguageMatching.matchRank("en", "xyz"))
    }

    @Test
    fun malayalamAndIndianRegionalVariantCodesMatch() {
        // ISO 639-2/T "mal" ↔ ISO 639-1 "ml" (both directions)
        assertEquals(2, LanguageMatching.matchRank("ml", "mal"))
        assertEquals(2, LanguageMatching.matchRank("mal", "ml"))
        // Regional variants on either side (mal-IN, ml_IN, kan-IN, ...)
        assertEquals(1, LanguageMatching.matchRank("ml", "mal-IN"))
        assertEquals(1, LanguageMatching.matchRank("ml-IN", "mal"))
        assertEquals(2, LanguageMatching.matchRank("ml-IN", "ml_in"))
        assertEquals("ml-in", LanguageMatching.normalize("mal-IN"))
        // Kannada kn/kan added alongside Malayalam
        assertEquals(2, LanguageMatching.matchRank("kn", "kan"))
        assertEquals(1, LanguageMatching.matchRank("kn", "kan-IN"))
        // No false positives
        assertEquals(0, LanguageMatching.matchRank("ml", "ta"))
        // bestIndex picks the Malayalam track out of mixed metadata
        assertEquals(1, LanguageMatching.bestIndex("ml", listOf("en", "mal", "ta")))
        assertEquals(2, LanguageMatching.bestIndex("kn", listOf("ta", "kan", "ml")))
    }
}
