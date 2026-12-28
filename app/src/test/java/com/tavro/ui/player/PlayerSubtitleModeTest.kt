package com.tavro.ui.player

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.network.BandwidthEstimator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Covers the subtitle preference resolver (Phase 3): auto modes pick per their rule,
 * a manual selection is never overridden, and OFF/empty inputs select nothing.
 * `resolveSubtitleModeSelection` / `applySubtitlePreference` / the pref fields are
 * internal seams exposed for these tests (behavior unchanged).
 *
 * Headless-safe: `PlayerViewModel` with a null ExoPlayer — state updates happen before
 * the `exoPlayer ?: return` guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerSubtitleModeTest {

    private val en = SubtitleOption(id = "en_1", label = "English", language = "en")
    private val ja = SubtitleOption(id = "ja_1", label = "Japanese", language = "ja")

    private lateinit var viewModel: PlayerViewModel

    @Before
    fun setUp() {
        BandwidthEstimator.Default.setEstimatedBandwidthForTesting(20_000_000L)
        viewModel = PlayerViewModel(ApplicationProvider.getApplicationContext<Application>())
    }

    @After
    fun tearDown() {
        BandwidthEstimator.Default.resetForTesting()
    }

    @Test
    fun offMode_autoSelectionIsSuppressed() {
        viewModel.subtitleModePref = "OFF"
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("off", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun preferredLanguage_picksMatchingTrack() {
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = "ja"
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("ja_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun preferredLanguage_noMatchFallsBackToFirst() {
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = "de"
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("en_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun preferredLanguage_blankPrefFallsBackToFirst() {
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = ""
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("en_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun firstAvailable_defaultPicksFirstUsable() {
        viewModel.subtitleModePref = "FIRST_AVAILABLE"
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("en_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun originalLanguage_usesSelectedAudioTrackLanguage() {
        viewModel.subtitleModePref = "ORIGINAL_LANGUAGE"
        viewModel.selectAudioTrack(
            AudioTrackOption(id = "a1", label = "Japanese", language = "ja"),
        )
        viewModel.applySubtitlePreference(listOf(en, ja))
        assertEquals("ja_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun manualSelection_isNeverOverriddenByPreference() {
        viewModel.subtitleModePref = "FIRST_AVAILABLE"
        viewModel.selectSubtitle(ja) // manual pick sets the user-chosen latch
        viewModel.applySubtitlePreference(listOf(en)) // preference would pick en
        assertEquals("ja_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun resolver_emptyOrAllOffCandidates_returnsNull() {
        viewModel.subtitleModePref = "FIRST_AVAILABLE"
        assertNull(viewModel.resolveSubtitleModeSelection(emptyList()))
        assertNull(
            viewModel.resolveSubtitleModeSelection(
                listOf(SubtitleOption(id = "off", label = "Off")),
            ),
        )
    }

    @Test
    fun resolver_offMode_returnsNullEvenWithCandidates() {
        viewModel.subtitleModePref = "OFF"
        assertNull(viewModel.resolveSubtitleModeSelection(listOf(en, ja)))
        assertFalse(viewModel.uiState.value.selectedSubtitle.id != "off")
    }

    // ── Malayalam (preferred-language selection end-to-end) ──────────────────

    @Test
    fun malayalamPreferred_picksMalayalamTrack() {
        val ml = SubtitleOption(id = "ml_1", label = "Malayalam", language = "ml")
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = "ml"
        viewModel.applySubtitlePreference(listOf(en, ml))
        assertEquals("ml_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun malayalamPreferred_iso6392TrackMetadataStillMatches() {
        val mal = SubtitleOption(id = "mal_1", label = "Malayalam", language = "mal")
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = "ml"
        viewModel.applySubtitlePreference(listOf(en, mal))
        assertEquals("mal_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun malayalamPreferred_regionalVariantTrackMatches() {
        val malIn = SubtitleOption(id = "ml_in_1", label = "Malayalam (India)", language = "mal-IN")
        viewModel.subtitleModePref = "PREFERRED_LANGUAGE"
        viewModel.preferredSubtitleLanguagePref = "ml"
        viewModel.applySubtitlePreference(listOf(en, malIn))
        assertEquals("ml_in_1", viewModel.uiState.value.selectedSubtitle.id)
    }

    @Test
    fun offMode_staysOffEvenWhenMalayalamTrackExists() {
        val ml = SubtitleOption(id = "ml_1", label = "Malayalam", language = "ml")
        viewModel.subtitleModePref = "OFF"
        viewModel.applySubtitlePreference(listOf(ml))
        assertEquals("off", viewModel.uiState.value.selectedSubtitle.id)
    }
}
