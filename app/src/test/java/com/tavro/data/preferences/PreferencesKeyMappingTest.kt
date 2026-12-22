package com.tavro.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreferencesKeyMappingTest {

    private lateinit var context: Context
    private lateinit var repository: PreferencesRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        repository = PreferencesRepository.getInstance(context)
    }

    @Test
    fun testPreferencesRepositorySingleton() {
        val repo2 = PreferencesRepository.getInstance(context)
        assertEquals(repository, repo2)
    }

    @Test
    fun testDefaultPlaybackAndGeneralPreferences() = runBlocking {
        // Quality
        val quality = repository.defaultQuality.first()
        assertEquals("Auto", quality)

        // Auto-play next episode
        val autoPlay = repository.autoPlayNextEpisode.first()
        assertTrue(autoPlay)

        // Seek interval
        val seekInterval = repository.seekIntervalSeconds.first()
        assertEquals(10, seekInterval)

        // Subtitle preferences
        val subSize = repository.subtitleSizeSp.first()
        assertEquals(18, subSize)
        val subBg = repository.subtitleBackgroundEnabled.first()
        assertTrue(subBg)
        val subColor = repository.subtitleColor.first()
        assertEquals("WHITE", subColor)
        val subOutline = repository.subtitleOutline.first()
        assertTrue(subOutline)

        // Playback automations
        val autoSkipIntro = repository.autoSkipIntro.first()
        assertFalse(autoSkipIntro)
        val skipIntroSecs = repository.skipIntroDurationSeconds.first()
        assertEquals(85, skipIntroSecs)
        val skipOutroSecs = repository.skipOutroDurationSeconds.first()
        assertEquals(90, skipOutroSecs)
        val countdownSecs = repository.countdownNextEpisodeSeconds.first()
        assertEquals(10, countdownSecs)

        // Buffer size & hardware acceleration
        val bufferSize = repository.playbackBufferSizeMb.first()
        assertEquals(50, bufferSize)
        val hwAccel = repository.hardwareAccelerationEnabled.first()
        assertTrue(hwAccel)
    }

    @Test
    fun testDefaultAppearanceAndInterfacePreferences() = runBlocking {
        val cardScale = repository.cardScaleMode.first()
        assertEquals(CardScaleMode.FLAGSHIP, cardScale)

        val navbarStyle = repository.navbarStyle.first()
        assertEquals(NavbarStyle.FLOATING, navbarStyle)

        val top10Style = repository.top10Style.first()
        assertEquals(Top10Style.PosterTinted, top10Style)
        assertEquals(Top10Style.CinemaOutline, Top10Style.fromId("glass_tab"))
        assertEquals(Top10Style.CinemaOutline, Top10Style.fromId("cinema_outline"))

        val sectionLabel = repository.sectionLabelStyle.first()
        assertEquals(SectionLabelStyle.AccentBar, sectionLabel)

        val longPressStyle = repository.longPressStyle.first()
        assertEquals(com.tavro.ui.longpress.LongPressSheetStyle.GLASS_MENU, longPressStyle)
        assertEquals(
            com.tavro.ui.longpress.LongPressSheetStyle.GLASS_MENU,
            com.tavro.ui.longpress.LongPressSheetStyle.fromId("hero_peek")
        )
        assertEquals(
            com.tavro.ui.longpress.LongPressSheetStyle.TRAILER_CARD,
            com.tavro.ui.longpress.LongPressSheetStyle.fromId("trailer_card")
        )

        val reduceMotion = repository.reduceMotion.first()
        assertFalse(reduceMotion)

        val uiBlurEnabled = repository.uiBlurEnabled.first()
        assertTrue(uiBlurEnabled)

        val glassStyle = repository.glassStyle.first()
        assertEquals(GlassStyle.LIQUID, glassStyle)
    }

    @Test
    fun testLiquidGlassAndBlurDefaultEvenWhenPreV170PrefsExistAndAllowPostUpgradeChange() = runBlocking {
        // Fresh or pre-migration (null / legacy frosted) always resolves to Liquid Glass + blur ON
        assertEquals(GlassStyle.LIQUID, GlassStyle.fromId(null))
        assertEquals(
            GlassStyle.LIQUID,
            PreferencesRepository.resolveGlassStylePreference(
                storedStyleId = GlassStyle.FROSTED.id,
                migratedToV170Default = false
            )
        )
        assertTrue(
            PreferencesRepository.resolveUiBlurEnabledPreference(
                storedBlurEnabled = false,
                migratedToV170Default = false
            )
        )

        // Pre-1.7.0 cloud backups promote to Liquid Glass + blur ON
        assertEquals(
            GlassStyle.LIQUID,
            PreferencesRepository.resolveSyncableGlassStyle(
                incomingStyleId = GlassStyle.FROSTED.id,
                incomingEpoch = null
            )
        )
        assertEquals(
            true,
            PreferencesRepository.resolveSyncableUiBlurEnabled(
                incomingBlurEnabled = false,
                incomingEpoch = null
            )
        )

        // Post-1.7.0 choices (explicit toggle or 1.7.0 cloud epoch) are preserved
        assertEquals(
            GlassStyle.FROSTED,
            PreferencesRepository.resolveGlassStylePreference(
                storedStyleId = GlassStyle.FROSTED.id,
                migratedToV170Default = true
            )
        )
        assertEquals(
            GlassStyle.FROSTED,
            PreferencesRepository.resolveSyncableGlassStyle(
                incomingStyleId = GlassStyle.FROSTED.id,
                incomingEpoch = PreferencesRepository.LIQUID_GLASS_DEFAULT_EPOCH
            )
        )
        assertEquals(
            false,
            PreferencesRepository.resolveSyncableUiBlurEnabled(
                incomingBlurEnabled = false,
                incomingEpoch = PreferencesRepository.LIQUID_GLASS_DEFAULT_EPOCH
            )
        )

        // Repository one-time migration + subsequent manual toggle round-trip
        repository.ensureLiquidGlassDefaultV170()
        assertEquals(GlassStyle.LIQUID, repository.glassStyle.first())
        assertTrue(repository.uiBlurEnabled.first())

        repository.setGlassStyle(GlassStyle.FROSTED)
        assertEquals(GlassStyle.FROSTED, repository.glassStyle.first())
        // Re-running migration does NOT clobber post-1.7.0 user preference
        assertFalse(repository.ensureLiquidGlassDefaultV170())
        assertEquals(GlassStyle.FROSTED, repository.glassStyle.first())

        // Restore Liquid default cleanly for downstream tests
        repository.setGlassStyle(GlassStyle.LIQUID)
        assertEquals(GlassStyle.LIQUID, repository.glassStyle.first())
    }

    @Test
    fun testUiBlurEnabledDefaultsToTrueAndTogglesCleanly() = runBlocking {
        assertTrue(repository.uiBlurEnabled.first())
        repository.setUiBlurEnabled(false)
        assertFalse(repository.uiBlurEnabled.first())
        repository.setUiBlurEnabled(true)
        assertTrue(repository.uiBlurEnabled.first())
    }

    @Test
    fun testNavbarStyleDockedSilentlyFallsBackToFloating() = runBlocking {
        repository.setNavbarStyle(NavbarStyle.DOCKED)
        val style = repository.navbarStyle.first()
        assertEquals(NavbarStyle.FLOATING, style)
    }


    @Test
    fun testMaxSupportedBufferSizeUtility() {
        val maxBuffer = PreferencesRepository.getMaxSupportedBufferSizeMb(context)
        assertTrue("Max buffer size must be one of 25, 50, 100", maxBuffer in listOf(25, 50, 100))
    }

    @Test
    fun testSmartFailoverAndAudioPassthroughPreferences() = runBlocking {
        val smartFailover = repository.smartFailoverEnabled.first()
        assertFalse(smartFailover)

        repository.setSmartFailoverEnabled(true)
        assertTrue(repository.smartFailoverEnabled.first())
        repository.setSmartFailoverEnabled(false)
        assertFalse(repository.smartFailoverEnabled.first())

        val audioPassthrough = repository.audioPassthroughEnabled.first()
        assertFalse(audioPassthrough)

        repository.setAudioPassthroughEnabled(true)
        assertTrue(repository.audioPassthroughEnabled.first())
        repository.setAudioPassthroughEnabled(false)
        assertFalse(repository.audioPassthroughEnabled.first())
    }

    @Test
    fun testCustomDownloadDirPreference() = runBlocking {
        repository.setCustomDownloadDir("/storage/emulated/0/MyMovies")
        val customDir = repository.customDownloadDir.first()
        assertEquals("/storage/emulated/0/MyMovies", customDir)

        repository.setCustomDownloadDir(null)
        val resetDir = repository.customDownloadDir.first()
        assertEquals(null, resetDir)
    }


    @Test
    fun testDonationSearchEntryRemovedAndWallEntryIndexed() {
        val entries = com.tavro.ui.settings.search.getAllSettingsSearchEntries()

        // Free-everywhere policy: the donation/payment search entry is fully removed.
        assertNull(
            "support_tavro donation entry must be removed",
            entries.firstOrNull { it.id == "support_tavro" },
        )
        val paymentKeywords = listOf("donate", "donation", "coffee", "bmac", "buy me a coffee")
        for (entry in entries) {
            for (kw in paymentKeywords) {
                assertFalse(
                    "entry '${entry.id}' must not advertise payment keyword '$kw'",
                    entry.keywords.any { it.contains(kw) },
                )
            }
        }

        // Retained: neutral Supporters Wall entry (non-gating recognition).
        val wallEntry = entries.firstOrNull { it.id == "supporters_wall" }
        assertNotNull("supporters_wall search entry must be present", wallEntry)
        assertEquals("Supporters Wall", wallEntry!!.title)
        assertEquals(com.tavro.ui.settings.models.SettingsPage.Supporters, wallEntry.page)
    }


    @Test
    fun trailerPreviewSettingsAreIndependentRetainOptionsAndClampDelay() = runBlocking {
        val defaults = com.tavro.core.trailer.TrailerPreviewSettings()
        repository.setHomeTrailerPreview(defaults)
        repository.setDetailsTrailerPreview(defaults)
        assertEquals(defaults, repository.homeTrailerPreview.first())
        assertEquals(defaults, repository.detailsTrailerPreview.first())
        try {
            val homeOn = defaults.copy(enabled = true, startWithSound = true, delaySeconds = 6)
            repository.setHomeTrailerPreview(homeOn)
            assertEquals(homeOn, repository.homeTrailerPreview.first())
            assertEquals(defaults, repository.detailsTrailerPreview.first())
            repository.setDetailsTrailerPreview(defaults.copy(enabled = true, delaySeconds = 50))
            assertEquals(10, repository.detailsTrailerPreview.first().delaySeconds)
            repository.setHomeTrailerPreview(homeOn.copy(enabled = false))
            assertEquals(homeOn.copy(enabled = false), repository.homeTrailerPreview.first())
            assertTrue(repository.detailsTrailerPreview.first().enabled)
        } finally {
            repository.setHomeTrailerPreview(defaults)
            repository.setDetailsTrailerPreview(defaults)
        }
    }

}
