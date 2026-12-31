// Expert EG round32 (sascio): pins AudioDspMath/AudioDspPolicy and
// ExternalSubtitlePolicy decisions, including app quirks. kotlin-test only.
package com.tavro.player

import com.tavro.core.model.SubtitleTrack
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioSubtitlePolicyTest {

    private fun assertClose(expected: Float, actual: Float) {
        assertTrue(abs(expected - actual) < 0.001f, "expected $expected got $actual")
    }

    @Test
    fun preEqAndLegacyGainsPerLevel() {
        assertTrue(AudioDspMath.getPreEqGains(DialogueBoostLevel.OFF).all { it == 0.0f })
        assertClose(8.0f, AudioDspMath.getPreEqGains(DialogueBoostLevel.HIGH)[3])
        assertClose(7.5f, AudioDspMath.getLegacyEqGains(DialogueBoostLevel.HIGH)[3])
        assertEquals(6, AudioDspMath.PRE_EQ_CUTOFFS_HZ.size)
        assertEquals(5, AudioDspMath.LEGACY_EQ_GAINS_HIGH.size)
    }

    @Test
    fun inputGainMbcDisabledHeadroom() {
        val off = AudioDspMath.getPreEqGains(DialogueBoostLevel.OFF)
        assertClose(0.0f, AudioDspMath.calculateInputGainMbcDisabled(0.0f, off))
        // min(12, -1.5 + 6 - 0) = 4.5
        assertClose(4.5f, AudioDspMath.calculateInputGainMbcDisabled(12.0f, off))
        val high = AudioDspMath.getPreEqGains(DialogueBoostLevel.HIGH)
        // min(12, 4.5 - 0.65 * 8) = -0.7 (negative allowed, app verbatim)
        assertClose(-0.7f, AudioDspMath.calculateInputGainMbcDisabled(12.0f, high))
        assertClose(-0.7f, AudioDspMath.calculateInputGainMbcDisabled(0.0f, high))
    }

    @Test
    fun mbcPostGainsCappedByHeadroom() {
        val high = AudioDspMath.getPreEqGains(DialogueBoostLevel.HIGH)
        val atZero = AudioDspMath.calculateMbcPostGains(0.0f, high)
        val atMax = AudioDspMath.calculateMbcPostGains(12.0f, high)
        assertEquals(3, atZero.size)
        // Demand grows with boost but never past available headroom.
        for (m in 0 until 3) {
            assertTrue(atMax[m] >= atZero[m])
            assertTrue(atMax[m] <= AudioDspMath.MBC_BASE_POST_GAINS_DB[m] + 12.0f)
        }
        assertTrue(AudioDspMath.MBC_GATE_THRESHOLDS_DBFS.all { it <= -85.0f })
        assertTrue(AudioDspMath.MBC_EXPANDER_RATIOS.all { it == 1.0f })
    }

    @Test
    fun legacyGainsNormalizeAndCap() {
        val high = AudioDspMath.getLegacyEqGains(DialogueBoostLevel.HIGH)
        val zero = AudioDspMath.calculateLegacyGains(0.0f, high)
        // Peak band normalized to 0 mB, lowest band -11 - 7.5 = -18.5 dB.
        assertEquals(0, zero.normalizedBandGainsMb[3].toInt())
        assertEquals(-1850, zero.normalizedBandGainsMb[0].toInt())
        // min(14, 0 + 0.75 * 7.5) = 5.625 dB -> 563 mB (round half up).
        assertTrue(zero.loudnessEnhancerMb in 562..563)
        val boosted = AudioDspMath.calculateLegacyGains(12.0f, high)
        assertEquals(1400, boosted.loudnessEnhancerMb)
    }

    @Test
    fun dspPolicyDecisions() {
        assertFalse(AudioDspPolicy.isDspNeeded(DialogueBoostLevel.OFF, false, 0.0f))
        assertTrue(AudioDspPolicy.isDspNeeded(DialogueBoostLevel.LOW, false, 0.0f))
        assertTrue(AudioDspPolicy.isDspNeeded(DialogueBoostLevel.OFF, true, 0.0f))
        assertTrue(AudioDspPolicy.isDspNeeded(DialogueBoostLevel.OFF, false, 0.5f))
        assertClose(12.0f, AudioDspPolicy.clampVolumeBoostDb(99.0f))
        assertClose(0.0f, AudioDspPolicy.clampVolumeBoostDb(-3.0f))
        assertEquals(350, AudioDspPolicy.legacyLoudnessTargetMb(true, 0))
        assertEquals(0, AudioDspPolicy.legacyLoudnessTargetMb(false, 0))
        assertEquals(500, AudioDspPolicy.legacyLoudnessTargetMb(true, 500))
    }

    @Test
    fun preferredLanguageAndFallbackGate() {
        assertEquals("en", ExternalSubtitlePolicy.normalizePreferredLanguage("off"))
        assertEquals("en", ExternalSubtitlePolicy.normalizePreferredLanguage(" AUTO "))
        assertEquals("en", ExternalSubtitlePolicy.normalizePreferredLanguage(""))
        assertEquals("hi", ExternalSubtitlePolicy.normalizePreferredLanguage(" HI "))
        assertTrue(ExternalSubtitlePolicy.needsFallback(1))
        assertFalse(ExternalSubtitlePolicy.needsFallback(2))
    }

    @Test
    fun targetAndExtraSegment() {
        assertEquals("series", ExternalSubtitlePolicy.targetType(1, 2))
        assertEquals("movie", ExternalSubtitlePolicy.targetType(1, null))
        assertEquals("tt123:1:2", ExternalSubtitlePolicy.targetId("tt123", 1, 2))
        assertEquals("tt123", ExternalSubtitlePolicy.targetId("tt123", null, null))
        assertNull(ExternalSubtitlePolicy.extraPathSegment(null, 0L, " ") { it })
        assertEquals(
            "videoHash=abc&videoSize=42&filename=a%20b",
            ExternalSubtitlePolicy.extraPathSegment("abc", 42L, "a b") { it.replace(" ", "%20") }
        )
        // Throwing encoder drops only the filename part (app try/catch).
        assertEquals(
            "videoHash=abc",
            ExternalSubtitlePolicy.extraPathSegment("abc", null, "x") { error("boom") }
        )
    }

    @Test
    fun imdbAndOpenSubtitlesPaths() {
        assertEquals("tt999", ExternalSubtitlePolicy.directImdbId("Movie tt111", " tt999 "))
        assertEquals("tt111", ExternalSubtitlePolicy.directImdbId("Movie tt111", null))
        assertNull(ExternalSubtitlePolicy.directImdbId("Movie", "nm123"))
        assertEquals(
            "imdbid-123/season-1/episode-2/sublanguageid-all",
            ExternalSubtitlePolicy.openSubtitlesPath("q", 1, 2, 2020, "tt123")
        )
        assertEquals(
            "query-q/year-2020/sublanguageid-all",
            ExternalSubtitlePolicy.openSubtitlesPath("q", null, null, 2020, null)
        )
        // Non-digit imdb remainder is rejected, falls to query path.
        assertEquals(
            "query-q/sublanguageid-all",
            ExternalSubtitlePolicy.openSubtitlesPath("q", null, null, null, "tt12a")
        )
    }

    @Test
    fun languageMappingQuirks() {
        assertEquals("en", ExternalSubtitlePolicy.iso6392ToBcp47("ENG"))
        assertEquals("pt-br", ExternalSubtitlePolicy.iso6392ToBcp47("pob"))
        assertEquals("es-419", ExternalSubtitlePolicy.iso6392ToBcp47("spl"))
        // Unknown 3-letter code truncates to 2 (app verbatim).
        assertEquals("xx", ExternalSubtitlePolicy.iso6392ToBcp47("xyz"))
        assertEquals("Hindi", ExternalSubtitlePolicy.bcp47ToLanguageName("hin"))
        assertEquals("Spanish (Latin America)", ExternalSubtitlePolicy.bcp47ToLanguageName("spl"))
        assertEquals("eng", ExternalSubtitlePolicy.pickRawLanguage(listOf("", null, " ")))
        assertEquals("hin", ExternalSubtitlePolicy.pickRawLanguage(listOf("", "hin", "eng")))
        assertFalse(ExternalSubtitlePolicy.isAdmissibleAddonSubtitleUrl("ftp://x"))
        assertTrue(ExternalSubtitlePolicy.isAdmissibleAddonSubtitleUrl("https://x"))
    }

    @Test
    fun cleanSearchTitleStripsReleaseTags() {
        assertEquals(
            "The Movie 2024",
            ExternalSubtitlePolicy.cleanSearchTitle("The.Movie.2024.WEB-DL.HEVC [Group]")
        )
        assertEquals(
            "Show Name",
            ExternalSubtitlePolicy.cleanSearchTitle("Show Name S01E02 Hindi Dual Audio")
        )
    }

    @Test
    fun capAndCurate() {
        val capped = ExternalSubtitlePolicy.capPerLanguage(
            listOf("u1" to "English", "u2" to "English", "u3" to "English", "u4" to "Hindi")
        )
        assertEquals(listOf("English", "English (Alt)", "Hindi"), capped.map { it.language })

        val curated = ExternalSubtitlePolicy.curate(
            listOf(
                SubtitleTrack(url = "a", language = "Spanish"),
                SubtitleTrack(url = "a", language = "Spanish"),
                SubtitleTrack(url = "b", language = "English (Alt)"),
                SubtitleTrack(url = "c", language = "Hindi"),
                SubtitleTrack(url = "d", language = "Hindi"),
                SubtitleTrack(url = "e", language = "Hindi")
            ),
            normalizedPreferred = "hi"
        )
        // Dedupe by URL, cap 2/language, preferred (Hindi) first, English next.
        assertEquals(
            listOf("Hindi", "Hindi (Alt)", "English", "Spanish"),
            curated.map { it.language }
        )
    }
}
