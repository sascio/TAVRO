package com.tavro.data.badges

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.badges.BadgeMatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Covers `BadgeConfigRepository` — the file-override import mechanism documented in
 * `docs/BADGE_CONFIG.md`: absent/blank/malformed file → starter config (never throws),
 * valid file → wholesale replacement, `reload()` picks up a file dropped after the first
 * read, and `prime()` injects without touching disk.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BadgeConfigRepositoryTest {

    private lateinit var application: Application
    private lateinit var overrideFile: File

    private val customJson =
        """{"version":1,"badges":[{"id":"custom_badge","label":"Custom","category":"other","priority":10,"patterns":["custom"]}]}"""

    private fun starterIds() = BadgeMatcher.defaultConfig().badges.map { it.id }

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        overrideFile = File(application.filesDir, BadgeConfigRepository.OVERRIDE_FILE_NAME)
        overrideFile.delete()
        BadgeConfigRepository.prime(null) // reset the in-process cache between tests
    }

    @After
    fun tearDown() {
        overrideFile.delete()
        BadgeConfigRepository.prime(null)
    }

    @Test
    fun absentOverrideFile_fallsBackToStarterConfig() {
        val config = BadgeConfigRepository.get(application)
        assertEquals(starterIds(), config.badges.map { it.id })
        assertTrue(config.badges.any { it.id == "4k" })
        assertTrue(config.badges.any { it.id == "dolby_atmos" })
    }

    @Test
    fun validOverrideFile_replacesStarterWholesale() {
        overrideFile.writeText(customJson)
        val config = BadgeConfigRepository.get(application)
        assertEquals(listOf("custom_badge"), config.badges.map { it.id })
        assertFalse("starter badges must not merge with an override", config.badges.any { it.id == "4k" })
    }

    @Test
    fun malformedOverrideFile_neverThrowsAndFallsBackToStarter() {
        overrideFile.writeText("{ this is not json")
        val config = BadgeConfigRepository.get(application)
        assertEquals(starterIds(), config.badges.map { it.id })
    }

    @Test
    fun blankOverrideFile_fallsBackToStarter() {
        overrideFile.writeText("   \n")
        val config = BadgeConfigRepository.get(application)
        assertEquals(starterIds(), config.badges.map { it.id })
    }

    @Test
    fun reload_picksUpFileDroppedAfterFirstRead() {
        val first = BadgeConfigRepository.get(application)
        assertEquals(starterIds(), first.badges.map { it.id })

        overrideFile.writeText(customJson)
        val second = BadgeConfigRepository.reload(application)
        assertEquals(listOf("custom_badge"), second.badges.map { it.id })
    }

    @Test
    fun prime_seamInjectsWithoutTouchingDisk() {
        val injected = BadgeMatcher.parse(
            """{"version":1,"badges":[{"id":"primed","label":"Primed","category":"other","priority":50,"patterns":["primed"]}]}""",
        )
        BadgeConfigRepository.prime(injected)
        assertEquals(listOf("primed"), BadgeConfigRepository.get(application).badges.map { it.id })
    }
}
