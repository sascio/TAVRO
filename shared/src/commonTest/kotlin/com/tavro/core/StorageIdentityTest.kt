// Expert B guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Storage identity locks: named stores stay distinct and exact, and the
// draft_*/sync_token_* invented-key families are never bound (SecretKeys
// header + SyncApi HOLD note). Secret migration is NOT enabled by this test.
//
// Honesty note: tavro_database / favorite_media_ids / user_playlists.json /
// download_metadata.json have NO shared commonMain constant today
// (favorite_media_ids is PreferencesImpl's private K.FAVORITES; the Room
// name+version pin lives in :core TavroRoomSchemaPin, which :shared does
// not depend on; the two .json files are :app literals). Those four are
// pinned below as literals so the identity set stays distinct and reviewed
// in one place; a rename inside :app/:core will NOT turn this test red —
// that guard is TavroRoomSchemaPinTest (:core) + BackupRulesTest (:app).
package com.tavro.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageIdentityTest {

    // Literal pins, sources at 67dfcf1:
    // - "tavro_database" v8: app AppDatabase (version = 8, databaseBuilder
    //   name) and core TavroRoomSchemaPin.DATABASE_NAME/DATABASE_VERSION.
    // - "favorite_media_ids": PreferencesImpl private K.FAVORITES, plain
    //   comma-joined String key in tavro_settings, NEVER a stringSet.
    // - "user_playlists.json": app PlaylistRepository filesDir file.
    // - "download_metadata.json": app DownloadRepository metadataFile.
    private val pinnedIdentities = listOf(
        TavroStoreNames.SETTINGS,
        TavroStoreNames.PROFILES,
        TavroStoreNames.CUSTOM_AVATARS,
        "tavro_database",
        "favorite_media_ids",
        "user_playlists.json",
        "download_metadata.json",
    )

    @Test
    fun namedStoreNamesAreExact() {
        assertEquals("tavro_settings", TavroStoreNames.SETTINGS)
        assertEquals("tavro_profiles", TavroStoreNames.PROFILES)
        assertEquals("tavro_custom_avatars", TavroStoreNames.CUSTOM_AVATARS)
    }

    @Test
    fun allStorageIdentitiesAreDistinct() {
        // Binding two impls to one store (or a file/key colliding with a
        // store name) mixes data silently; every identity must be unique.
        assertEquals(pinnedIdentities.size, pinnedIdentities.toSet().size)
        assertTrue(pinnedIdentities.none { it.isBlank() })
    }

    @Test
    fun noIdentityUsesInventedDraftOrSyncTokenFamily() {
        for (identity in pinnedIdentities) {
            assertFalse(identity.startsWith("draft_"), identity)
            assertFalse(identity.startsWith("sync_token_"), identity)
        }
    }

    @Test
    fun secretKeysNeverBindDraftOrSyncTokenKeys() {
        val allKeys = listOf(
            SecretKeys.REAL_DEBRID_API_KEY,
            SecretKeys.ALL_DEBRID_API_KEY,
            SecretKeys.TORBOX_API_KEY,
            SecretKeys.TRAKT_ACCESS_TOKEN,
            SecretKeys.TRAKT_REFRESH_TOKEN,
            SecretKeys.TRAKT_CODE_VERIFIER,
            SecretKeys.SIMKL_ACCESS_TOKEN,
            SecretKeys.SIMKL_CODE_VERIFIER,
            SecretKeys.TRAKT_PENDING_CODE_VERIFIER,
            SecretKeys.TRAKT_PENDING_STATE,
            SecretKeys.SIMKL_PENDING_CODE_VERIFIER,
            SecretKeys.SIMKL_PENDING_STATE,
            SecretKeys.SUPABASE_ACCESS_TOKEN,
            SecretKeys.SUPABASE_REFRESH_TOKEN,
            SecretKeys.GEMINI_API_KEY,
        )
        assertEquals(allKeys.size, allKeys.toSet().size) // no two services share a key
        for (key in allKeys) {
            assertTrue(key.isNotBlank())
            assertFalse(key.startsWith("draft_"), key)
            assertFalse(key.startsWith("sync_token_"), key)
        }
    }

    @Test
    fun legacyMigrationKeySetsStayDisjointAndSized() {
        // Sizes pinned so adding a key to a migration set is a reviewed
        // change, not a drive-by. This test does not enable migration.
        assertEquals(12, SecretKeys.ANDROID_PLAINTEXT_LEGACY.size)
        assertEquals(2, SecretKeys.ANDROID_ENCRYPTED_LEGACY.size)
        assertTrue(
            SecretKeys.ANDROID_PLAINTEXT_LEGACY
                .intersect(SecretKeys.ANDROID_ENCRYPTED_LEGACY.toSet())
                .isEmpty(),
        )
        // Gemini BYOK stays in its own vault (DO NOT migrate): in neither set.
        assertFalse(SecretKeys.GEMINI_API_KEY in SecretKeys.ANDROID_PLAINTEXT_LEGACY)
        assertFalse(SecretKeys.GEMINI_API_KEY in SecretKeys.ANDROID_ENCRYPTED_LEGACY)
        for (key in SecretKeys.ANDROID_PLAINTEXT_LEGACY + SecretKeys.ANDROID_ENCRYPTED_LEGACY) {
            assertFalse(key.startsWith("draft_"), key)
            assertFalse(key.startsWith("sync_token_"), key)
        }
    }
}
