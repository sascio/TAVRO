// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the eleven legacy SharedPreferences store names, their
 * placement and their backup split exactly as the Android owners
 * already behave. Keys and values stay with each owner file and
 * are deliberately not repeated here, so the two cannot drift.
 */
class TavroLegacyPrefsPinTest {

    @Test
    fun allElevenStoreNamesArePinnedInOrder() {
        assertEquals(
            listOf(
                "tavro_session",
                "tavro_settings",
                "smart_cache_prefs",
                "tavro_typography_sync",
                "tavro_custom_avatars",
                "tavro_profiles",
                "tavro_telemetry",
                "tv_companion_prefs",
                "p2p_settings",
                "trakt_auth_prefs",
                "simkl_auth_prefs",
            ),
            TavroLegacyPrefsPin.allNames,
        )
        assertEquals(11, TavroLegacyPrefsPin.allNames.toSet().size)
    }

    @Test
    fun relativePathsUseSharedPrefsXmlLayout() {
        assertEquals(
            "shared_prefs/tavro_session.xml",
            TavroLegacyPrefsPin.relativePath(TavroLegacyPrefsPin.SESSION_NAME),
        )
        assertEquals(
            "shared_prefs/p2p_settings.xml",
            TavroLegacyPrefsPin.relativePath(TavroLegacyPrefsPin.P2P_SETTINGS_NAME),
        )
        for (name in TavroLegacyPrefsPin.allNames) {
            assertEquals("shared_prefs/$name.xml", TavroLegacyPrefsPin.relativePath(name))
        }
    }

    @Test
    fun pathUnderNormalisesOnlyTrailingSeparators() {
        assertEquals(
            "/data/app/shared_prefs/tavro_profiles.xml",
            TavroLegacyPrefsPin.pathUnder("/data/app", TavroLegacyPrefsPin.PROFILES_NAME),
        )
        assertEquals(
            "/data/app/shared_prefs/tavro_profiles.xml",
            TavroLegacyPrefsPin.pathUnder("/data/app/", TavroLegacyPrefsPin.PROFILES_NAME),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroLegacyPrefsPin.pathUnder(" ", TavroLegacyPrefsPin.PROFILES_NAME)
        }
    }

    @Test
    fun invalidNamesCannotReachThePath() {
        for (bad in listOf("", " ", "../tavro_session", "a/b", "a.b", "Tavro", "9lives", "a-b")) {
            assertFailsWith<IllegalArgumentException> {
                TavroLegacyPrefsPin.relativePath(bad)
            }
        }
    }

    @Test
    fun knownStoreCheckMatchesThePinnedList() {
        for (name in TavroLegacyPrefsPin.allNames) {
            assertTrue(TavroLegacyPrefsPin.isKnownStore(name))
        }
        assertFalse(TavroLegacyPrefsPin.isKnownStore("tavro_gifts"))
        assertFalse(TavroLegacyPrefsPin.isKnownStore("tavro_ai_vault"))
        assertFalse(TavroLegacyPrefsPin.isKnownStore(""))
    }

    @Test
    fun onlyTheTwoAuthStoresAreBackupExcluded() {
        assertEquals(
            listOf("trakt_auth_prefs", "simkl_auth_prefs"),
            TavroLegacyPrefsPin.BACKUP_EXCLUDED_NAMES,
        )
        assertTrue(TavroLegacyPrefsPin.isBackupExcluded(TavroLegacyPrefsPin.TRAKT_AUTH_NAME))
        assertTrue(TavroLegacyPrefsPin.isBackupExcluded(TavroLegacyPrefsPin.SIMKL_AUTH_NAME))
        val eligible = TavroLegacyPrefsPin.allNames.filter {
            !TavroLegacyPrefsPin.isBackupExcluded(it)
        }
        assertEquals(9, eligible.size)
        assertTrue(TavroLegacyPrefsPin.SETTINGS_NAME in eligible)
    }

    @Test
    fun settingsNameCollidesWithDataStoreButFilesDiffer() {
        assertTrue(TavroLegacyPrefsPin.SETTINGS_NAME_COLLIDES_WITH_DATASTORE)
        assertEquals(
            TavroDataStorePaths.SETTINGS_NAME,
            TavroLegacyPrefsPin.SETTINGS_NAME,
        )
        val (legacy, dataStore) = TavroLegacyPrefsPin.collidingSettingsPaths()
        assertEquals("shared_prefs/tavro_settings.xml", legacy)
        assertEquals("datastore/tavro_settings.preferences_pb", dataStore)
        assertTrue(legacy != dataStore)
    }

    @Test
    fun privateModeOnlyAndNoDataStoreNamesLeakIn() {
        assertTrue(TavroLegacyPrefsPin.PRIVATE_MODE_ONLY)
        // The Wave 9 DataStore-only stores are not legacy stores;
        // only the colliding settings name appears in both lists.
        val overlap = TavroLegacyPrefsPin.allNames.toSet() intersect
            TavroDataStorePaths.allNames.toSet()
        assertEquals(setOf("tavro_settings"), overlap)
    }
}
