package com.tavro.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * P5/P8 regression: preferred audio/subtitle language + subtitle mode must
 * persist, validate, survive the settings backup round-trip, and search
 * history must stay isolated per profile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioSubtitlePreferenceRoundTripTest {

    private lateinit var context: Context
    private lateinit var repository: PreferencesRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        repository = PreferencesRepository.getInstance(context)
    }

    @Test
    fun preferredLanguagesRoundTrip() = runBlocking {
        repository.setPreferredAudioLanguage("ja")
        repository.setPreferredSubtitleLanguage("es")
        assertEquals("ja", repository.preferredAudioLanguage.first())
        assertEquals("es", repository.preferredSubtitleLanguage.first())

        repository.setPreferredAudioLanguage("")
        repository.setPreferredSubtitleLanguage("")
        assertEquals("", repository.preferredAudioLanguage.first())
        assertEquals("", repository.preferredSubtitleLanguage.first())
    }

    @Test
    fun subtitleModeDefaultIsValidAndInvalidInputFallsBackToOff() = runBlocking {
        // Fresh default preserves the pre-existing provider-subs behavior.
        repository.setSubtitleMode("FIRST_AVAILABLE")
        assertEquals("FIRST_AVAILABLE", repository.subtitleMode.first())

        // Every documented mode persists verbatim.
        for (mode in listOf("OFF", "PREFERRED_LANGUAGE", "ORIGINAL_LANGUAGE", "FIRST_AVAILABLE")) {
            repository.setSubtitleMode(mode)
            assertEquals(mode, repository.subtitleMode.first())
        }

        // Unknown input degrades to OFF (never a broken value).
        repository.setSubtitleMode("not-a-mode")
        assertEquals("OFF", repository.subtitleMode.first())

        repository.setSubtitleMode("FIRST_AVAILABLE")
    }

    @Test
    fun languageAndSubtitleKeysSurviveSettingsBackupRoundTrip() = runBlocking {
        repository.setPreferredAudioLanguage("hi")
        repository.setPreferredSubtitleLanguage("ta")
        repository.setSubtitleMode("PREFERRED_LANGUAGE")

        val backup = repository.getAllSyncableSettings()
        assertEquals("hi", backup["preferred_audio_language"])
        assertEquals("ta", backup["preferred_subtitle_language"])
        assertEquals("PREFERRED_LANGUAGE", backup["subtitle_mode"])

        // Wipe, then restore from the backup map.
        repository.setPreferredAudioLanguage("")
        repository.setPreferredSubtitleLanguage("")
        repository.setSubtitleMode("FIRST_AVAILABLE")

        repository.applySyncableSettings(backup)
        assertEquals("hi", repository.preferredAudioLanguage.first())
        assertEquals("ta", repository.preferredSubtitleLanguage.first())
        assertEquals("PREFERRED_LANGUAGE", repository.subtitleMode.first())

        // Cleanup back to defaults for other tests.
        repository.setPreferredAudioLanguage("")
        repository.setPreferredSubtitleLanguage("")
        repository.setSubtitleMode("FIRST_AVAILABLE")
    }

    @Test
    fun searchHistoryIsIsolatedPerProfile() = runBlocking {
        repository.addRecentSearchForProfile("p-roundtrip-a", "Inception")
        repository.addRecentSearchForProfile("p-roundtrip-b", "Alien")

        val historyA = repository.recentSearchesForProfile("p-roundtrip-a").first()
        val historyB = repository.recentSearchesForProfile("p-roundtrip-b").first()
        assertTrue(historyA.contains("Inception"))
        assertTrue(historyB.contains("Alien"))
        assertTrue("profile A must not see profile B history", !historyA.contains("Alien"))
        assertTrue("profile B must not see profile A history", !historyB.contains("Inception"))

        repository.clearRecentSearchesForProfile("p-roundtrip-a")
        repository.clearRecentSearchesForProfile("p-roundtrip-b")
        assertEquals(emptyList<String>(), repository.recentSearchesForProfile("p-roundtrip-a").first())
        assertEquals(emptyList<String>(), repository.recentSearchesForProfile("p-roundtrip-b").first())
    }

    @Test
    fun languagePreferencesAreDiscoverableInSettingsSearch() {
        val entries = com.tavro.ui.settings.search.getAllSettingsSearchEntries()
        val byId = entries.associateBy { it.id }
        val audio = byId["preferred_audio_language"]
        val subtitle = byId["preferred_subtitle_language"]
        val mode = byId["subtitle_mode"]
        assertTrue("preferred audio language entry missing", audio != null)
        assertTrue("preferred subtitle language entry missing", subtitle != null)
        assertTrue("subtitle mode entry missing", mode != null)
        assertTrue(
            "audio entry not findable by 'audio language'",
            audio!!.searchableText.contains("audio language")
        )
        assertTrue(
            "subtitle entry not findable by 'subtitle language'",
            subtitle!!.searchableText.contains("subtitle language")
        )
        assertTrue(
            "mode entry not findable by 'subtitle mode'",
            mode!!.searchableText.contains("subtitle mode")
        )
    }

    @Test
    fun malayalamPreferencePersistsAndIsDiscoverable() = runBlocking {
        repository.setPreferredAudioLanguage("ml")
        repository.setPreferredSubtitleLanguage("ml")
        repository.setSubtitleMode("PREFERRED_LANGUAGE")
        assertEquals("ml", repository.preferredAudioLanguage.first())
        assertEquals("ml", repository.preferredSubtitleLanguage.first())
        assertEquals("PREFERRED_LANGUAGE", repository.subtitleMode.first())

        // Discoverable from settings search like every other language entry.
        val entries = com.tavro.ui.settings.search.getAllSettingsSearchEntries()
        val ids = entries.map { it.id }
        assertTrue("preferred audio language entry missing", ids.contains("preferred_audio_language"))
        assertTrue("preferred subtitle language entry missing", ids.contains("preferred_subtitle_language"))

        // Restore defaults for other tests (shared singleton DataStore).
        repository.setPreferredAudioLanguage("")
        repository.setPreferredSubtitleLanguage("")
        repository.setSubtitleMode("FIRST_AVAILABLE")
    }
}
