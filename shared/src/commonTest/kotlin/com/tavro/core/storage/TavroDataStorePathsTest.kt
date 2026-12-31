// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Pins the three existing DataStore files exactly where the Android
 * `preferencesDataStore(name = ...)` delegate already puts them:
 * `filesDir/datastore/<name>.preferences_pb`. If any string here
 * changes, existing installs lose that store on upgrade — that is
 * the failure this test exists to make loud.
 */
class TavroDataStorePathsTest {

    @Test
    fun settingsPathIsPinned() {
        assertEquals("tavro_settings", TavroDataStorePaths.SETTINGS_NAME)
        assertEquals(
            "datastore/tavro_settings.preferences_pb",
            TavroDataStorePaths.relativePath(TavroDataStorePaths.SETTINGS_NAME),
        )
        assertEquals(
            "/data/user/0/app/files/datastore/tavro_settings.preferences_pb",
            TavroDataStorePaths.pathUnder(
                "/data/user/0/app/files",
                TavroDataStorePaths.SETTINGS_NAME,
            ),
        )
    }

    @Test
    fun giftsPathIsPinned() {
        assertEquals("tavro_gifts", TavroDataStorePaths.GIFTS_NAME)
        assertEquals(
            "datastore/tavro_gifts.preferences_pb",
            TavroDataStorePaths.relativePath(TavroDataStorePaths.GIFTS_NAME),
        )
        assertEquals(
            "/data/user/0/app/files/datastore/tavro_gifts.preferences_pb",
            TavroDataStorePaths.pathUnder(
                "/data/user/0/app/files",
                TavroDataStorePaths.GIFTS_NAME,
            ),
        )
    }

    @Test
    fun aiVaultPathIsPinned() {
        assertEquals("tavro_ai_vault", TavroDataStorePaths.AI_VAULT_NAME)
        assertEquals(
            "datastore/tavro_ai_vault.preferences_pb",
            TavroDataStorePaths.relativePath(TavroDataStorePaths.AI_VAULT_NAME),
        )
        assertEquals(
            "/data/user/0/app/files/datastore/tavro_ai_vault.preferences_pb",
            TavroDataStorePaths.pathUnder(
                "/data/user/0/app/files",
                TavroDataStorePaths.AI_VAULT_NAME,
            ),
        )
    }

    @Test
    fun allNamesAreTheThreePinnedStoresWithoutDuplicates() {
        assertEquals(
            listOf("tavro_settings", "tavro_gifts", "tavro_ai_vault"),
            TavroDataStorePaths.allNames,
        )
        assertEquals(
            TavroDataStorePaths.allNames.size,
            TavroDataStorePaths.allNames.toSet().size,
        )
        // Every pinned name resolves to its own distinct file.
        assertEquals(
            3,
            TavroDataStorePaths.allNames
                .map { TavroDataStorePaths.relativePath(it) }
                .toSet().size,
        )
    }

    @Test
    fun trailingSeparatorOnBaseDoesNotChangeThePath() {
        assertEquals(
            TavroDataStorePaths.pathUnder("/files", TavroDataStorePaths.SETTINGS_NAME),
            TavroDataStorePaths.pathUnder("/files/", TavroDataStorePaths.SETTINGS_NAME),
        )
        assertEquals(
            "/datastore/tavro_settings.preferences_pb",
            TavroDataStorePaths.pathUnder("/", TavroDataStorePaths.SETTINGS_NAME),
        )
    }

    @Test
    fun unsafeNamesAreRefused() {
        for (name in listOf(
            "",
            " ",
            "../tavro_settings",
            "..",
            ".",
            "a/b",
            "a\\b",
            "/tavro_settings",
            "tavro settings",
            "tavro-settings",
            "Tavro_Settings",
            "9tavro",
            "tavro_settings.preferences_pb",
        )) {
            assertFailsWith<IllegalArgumentException>("name=$name") {
                TavroDataStorePaths.relativePath(name)
            }
            assertFailsWith<IllegalArgumentException>("name=$name") {
                TavroDataStorePaths.pathUnder("/files", name)
            }
        }
    }

    @Test
    fun blankBaseDirectoryIsRefused() {
        for (base in listOf("", " ", "  ")) {
            assertFailsWith<IllegalArgumentException>("base='$base'") {
                TavroDataStorePaths.pathUnder(base, TavroDataStorePaths.SETTINGS_NAME)
            }
        }
    }
}
