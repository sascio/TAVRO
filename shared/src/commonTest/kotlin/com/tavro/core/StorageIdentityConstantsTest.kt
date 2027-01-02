// Expert I guard tests (sascio). Compile UNVERIFIED; CI at pushed head
// is the gate.
//
// Locks the shared storage-identity constants (StorageIdentity.kt) to the
// shipped values they mirror. Companion to Expert B's
// StorageIdentityTest, which pins named stores + SecretKeys; this file
// covers only the new constants, so the two never duplicate a case.
// Declaring/testing these constants binds nothing and does not enable
// secret migration.
package com.tavro.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageIdentityConstantsTest {

    private val allIdentities = listOf(
        TavroStorageIdentity.DATABASE_NAME,
        TavroStorageIdentity.TABLE_WATCHLIST,
        TavroStorageIdentity.TABLE_PLAYBACK_HISTORY,
        TavroStorageIdentity.TABLE_TOP_TEN_CACHE,
        TavroStorageIdentity.TABLE_DOWNLOAD_AUTH_CONTEXT,
        TavroStorageIdentity.FAVORITE_MEDIA_IDS_KEY,
        TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
        TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
        TavroStorageIdentity.DEFAULT_PROFILE_ID,
    )

    @Test
    fun databaseIdentityMatchesShippedRoomPin() {
        // :app AppDatabase (name + version = 8) and :core
        // TavroRoomSchemaPin.DATABASE_NAME / DATABASE_VERSION.
        assertEquals("tavro_database", TavroStorageIdentity.DATABASE_NAME)
        assertEquals(8, TavroStorageIdentity.DATABASE_VERSION)
    }

    @Test
    fun roomTableNamesAreExactAndInEntitiesOrder() {
        assertEquals(
            listOf(
                "watchlist",
                "playback_history",
                "top_ten_cache",
                "download_auth_context",
            ),
            TavroStorageIdentity.roomTableNames,
        )
        assertEquals(
            TavroStorageIdentity.roomTableNames.size,
            TavroStorageIdentity.roomTableNames.toSet().size,
        )
    }

    @Test
    fun keyAndFileIdentitiesAreExact() {
        // favorite_media_ids: comma-joined String key in tavro_settings,
        // never a stringSet. The two .json names are bare filesDir names.
        assertEquals("favorite_media_ids", TavroStorageIdentity.FAVORITE_MEDIA_IDS_KEY)
        assertEquals("user_playlists.json", TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        assertEquals("download_metadata.json", TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME)
        assertEquals("default_user", TavroStorageIdentity.DEFAULT_PROFILE_ID)
    }

    @Test
    fun fileNamesAreBareNamesNotPaths() {
        // Persisting an absolute path breaks across installs/containers;
        // callers join these onto CorePaths.filesDir.
        for (name in listOf(
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
        )) {
            assertTrue(name.endsWith(".json"), name)
            assertFalse('/' in name, name)
            assertFalse('\\' in name, name)
        }
    }

    @Test
    fun identitiesAreDistinctAndDoNotCollideWithNamedStores() {
        assertEquals(allIdentities.size, allIdentities.toSet().size)
        assertTrue(allIdentities.none { it.isBlank() })
        val storeNames = setOf(
            TavroStoreNames.SETTINGS,
            TavroStoreNames.PROFILES,
            TavroStoreNames.CUSTOM_AVATARS,
        )
        assertTrue(allIdentities.none { it in storeNames })
    }

    @Test
    fun noIdentityUsesInventedDraftOrSyncTokenFamily() {
        for (identity in allIdentities) {
            assertFalse(identity.startsWith("draft_"), identity)
            assertFalse(identity.startsWith("sync_token_"), identity)
        }
    }
}
