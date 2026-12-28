package com.tavro.data.storage

import com.tavro.core.addons.ManagedAddon
import com.tavro.data.backup.ConfigurationBackupManager
import com.tavro.data.local.AtomicJsonStore
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.local.WatchlistEntity
import com.tavro.data.profile.ProfileType
import com.tavro.data.profile.UserProfile
import com.tavro.data.profile.decodeStoredProfiles
import com.tavro.data.profile.normalizeStoredProfiles
import com.tavro.data.repository.Playlist
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pins the on-disk JSON snapshot contracts Phase 2 storage has to keep
 * decoding: the AtomicJsonStore playlist file, the configuration backup
 * envelope (current and legacy shapes), and the stored profiles blob.
 * Fixtures under src/test/resources/storage mirror what older Android
 * builds wrote — missing newer fields, unknown future keys, legacy
 * section names — so a common-code decoder that breaks any of them
 * fails here first. Robolectric supplies real org.json and AtomicFile;
 * no Context, DataStore, or Room database is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageSnapshotDecodeTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private fun fixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("storage/$name")
        assertNotNull("missing test fixture storage/$name", stream)
        return stream!!.bufferedReader().use { it.readText() }
    }

    private fun playlistStore(file: File) = AtomicJsonStore(
        file = file,
        serializer = ListSerializer(Playlist.serializer()),
        default = emptyList<Playlist>()
    )

    // ---- AtomicJsonStore playlist snapshot (user_playlists.json) ----

    @Test
    fun `legacy playlist snapshot decodes with defaults for newer fields`() = runBlocking {
        val file = tempFolder.newFile("user_playlists.json")
        file.writeText(fixture("user-playlists-legacy.json"))

        val playlists = playlistStore(file).read()

        assertEquals(2, playlists.size)
        val full = playlists[0]
        assertEquals("pl-full", full.id)
        assertEquals(1700007200000L, full.clientUpdatedAtMs)
        assertEquals(2, full.items.size)
        assertEquals("movie:550", full.items[0].uniqueKey)
        assertEquals(1999, full.items[0].year)
        assertEquals("tv:1399_s1e1", full.items[1].uniqueKey)
        assertEquals("Winter Is Coming", full.items[1].episodeTitle)

        val legacy = playlists[1]
        assertEquals("pl-legacy", legacy.id)
        assertEquals(1600000000000L, legacy.createdAt)
        // Fields added after this snapshot was written fall back to defaults.
        assertEquals(0L, legacy.lastPlayedAt)
        assertFalse(legacy.isSystem)
        assertFalse(legacy.isDeleted)
        assertTrue(legacy.clientUpdatedAtMs > legacy.createdAt)
        val legacyItem = legacy.items.single()
        assertEquals("movie:13", legacyItem.mediaId)
        assertNull(legacyItem.posterUrl)
        assertFalse(legacyItem.isTvSeries)
        assertNull(legacyItem.year)
    }

    @Test
    fun `rewriting a legacy playlist snapshot materialises defaults and drops unknown keys`() =
        runBlocking {
            val file = tempFolder.newFile("user_playlists.json")
            file.writeText(fixture("user-playlists-legacy.json"))
            val store = playlistStore(file)

            val decoded = store.read()
            store.write(decoded)

            assertEquals(decoded, store.read())
            val rewritten = file.readText()
            assertTrue(rewritten.contains("\"clientUpdatedAtMs\""))
            assertTrue(rewritten.contains("\"isDeleted\""))
            assertFalse(rewritten.contains("futureFieldFromNewerBuild"))
        }

    @Test
    fun `corrupt playlist snapshot falls back to empty instead of crashing`() = runBlocking {
        val file = tempFolder.newFile("user_playlists.json")
        file.writeText("[{\"id\": \"pl-broken\", ")

        assertEquals(emptyList<Playlist>(), playlistStore(file).read())
    }

    // ---- Configuration backup envelope ----

    @Test
    fun `current backup fixture inspects with every section counted`() {
        val result = ConfigurationBackupManager.inspectBackupContent(
            fixture("configuration-backup-v3.json")
        )

        assertTrue(result.isValid)
        val summary = result.summary!!
        assertEquals(1767000000000L, summary.exportedAt)
        assertEquals(18, summary.preferencesCount)
        assertEquals(2, summary.profilesCount)
        assertEquals(1, summary.repositoriesCount)
        assertEquals(2, summary.addonsCount)
        assertEquals(1, summary.playlistsCount)
        assertEquals(2, summary.savedContentCount)
        assertEquals(2, summary.historyCount)
        assertEquals("Test Device", summary.deviceModel)
        assertEquals("1.0.0", summary.appVersion)
        assertNotNull(result.rootJson)
    }

    @Test
    fun `legacy backup fixture inspects via old marker and section names`() {
        val result = ConfigurationBackupManager.inspectBackupContent(
            fixture("configuration-backup-legacy.json")
        )

        assertTrue(result.isValid)
        val summary = result.summary!!
        assertEquals(2, summary.preferencesCount)
        assertEquals(0, summary.profilesCount)
        assertEquals(0, summary.playlistsCount)
        assertEquals(1, summary.savedContentCount)
        assertEquals(1, summary.historyCount)
        assertNull(summary.deviceModel)
        assertNull(summary.appVersion)
    }

    @Test
    fun `inspect rejects blank malformed and foreign files`() {
        assertFalse(ConfigurationBackupManager.inspectBackupContent("  ").isValid)
        assertFalse(ConfigurationBackupManager.inspectBackupContent("{not json").isValid)
        assertFalse(
            ConfigurationBackupManager.inspectBackupContent(
                """{"app": "SomeOtherApp", "preferences": {}}"""
            ).isValid
        )
        assertFalse(
            ConfigurationBackupManager.inspectBackupContent(
                """{"preferences": {}}"""
            ).isValid
        )
    }

    @Test
    fun `backup preferences decode with schema coercion and sensitive keys dropped`() {
        val root = JSONObject(fixture("configuration-backup-v3.json"))
        val decoded = ConfigurationBackupManager.decodeBackupPreferences(
            root.getJSONObject("preferences")
        )

        assertEquals("1080p", decoded["default_quality"])
        assertEquals("liquid", decoded["glass_style"])
        assertEquals(true, decoded["auto_play_next_episode"])
        // Number and string forms coerce to the schema's boolean type.
        assertEquals(true, decoded["auto_skip_intro"])
        assertEquals(true, decoded["include_prereleases"])
        assertEquals(10, decoded["seek_interval_seconds"])
        assertEquals(18, decoded["subtitle_size_sp"])
        assertEquals(1767000000000L, decoded["last_update_check_timestamp"])
        assertEquals(
            setOf("https://example.com/repo.json", "https://example.org/plugins.json"),
            decoded["repository_urls"]
        )
        assertEquals(emptySet<String>(), decoded["disabled_plugins"])
        assertEquals("dune\u001Foppenheimer", decoded["recent_searches_csv"])
        // Unknown keys keep their JSON type; decimals become floats.
        assertEquals(1.5f, decoded["custom_float_pref"])
        assertEquals(7, decoded["custom_count_pref"])
        assertEquals(false, decoded["custom_flag_pref"])
        assertEquals("kept", decoded["future_pref_from_newer_build"])
        // JSON null must not overwrite a live preference.
        assertFalse(decoded.containsKey("skipped_update_version"))
        // Credentials never restore from a backup file.
        assertFalse(decoded.containsKey("trakt_api_key"))
        assertFalse(decoded.containsKey("supabase_access_token"))
        assertEquals(15, decoded.size)
    }

    @Test
    fun `backup string-set preferences accept comma form and mixed elements`() {
        val decoded = ConfigurationBackupManager.decodeBackupPreferences(
            JSONObject(
                """{"repository_urls": "https://a.example, https://b.example,,",
                    "disabled_plugins": [1, true, null, "plugin-x"]}"""
            )
        )

        assertEquals(
            setOf("https://a.example", "https://b.example"),
            decoded["repository_urls"]
        )
        assertEquals(setOf("1", "true", "plugin-x"), decoded["disabled_plugins"])
    }

    @Test
    fun `backup search history decodes to unit-separator joined strings`() {
        val root = JSONObject(fixture("configuration-backup-v3.json"))
        val decoded = ConfigurationBackupManager.decodeBackupSearchHistory(
            root.getJSONObject("searchHistory")
        )

        assertEquals("dune\u001Foppenheimer", decoded["__global__"])
        assertEquals("spirited away", decoded["cinema_user"])
        assertEquals(2, decoded.size)
    }

    @Test
    fun `backup sections decode including entries missing newer fields`() {
        val root = JSONObject(fixture("configuration-backup-v3.json"))

        val profiles = ConfigurationBackupManager.decodeBackupSection<UserProfile>(
            root.getJSONArray("profiles")
        )
        assertEquals(2, profiles.size)
        assertEquals("0123456789abcdef", profiles[0].pinHash)
        assertTrue(profiles[0].isLocked)
        assertEquals(ProfileType.STANDARD, profiles[1].type)
        assertFalse(profiles[1].isLocked)
        assertNull(profiles[1].pinHash)
        assertEquals(emptyMap<String, String>(), profiles[1].equippedCosmetics)

        val playlists = ConfigurationBackupManager.decodeBackupSection<Playlist>(
            root.getJSONArray("playlists")
        )
        assertEquals("pl-backup", playlists.single().id)
        assertEquals(1999, playlists.single().items.single().year)

        val saved = ConfigurationBackupManager.decodeBackupSection<WatchlistEntity>(
            root.getJSONArray("savedContent")
        )
        assertEquals(2, saved.size)
        assertEquals(8.4, saved[0].rating!!, 0.0)
        assertEquals("WATCHING", saved[0].status)
        // Legacy entry: only the required fields were ever written.
        assertEquals("tv:1399", saved[1].mediaId)
        assertEquals("default_user", saved[1].profileId)
        assertNull(saved[1].posterUrl)
        assertNull(saved[1].rating)
        assertNull(saved[1].year)
        assertEquals("TO_BE_WATCHED", saved[1].status)
        assertTrue(saved[1].addedTimestamp > 0L)

        val history = ConfigurationBackupManager.decodeBackupSection<PlaybackHistoryEntity>(
            root.getJSONArray("playbackHistory")
        )
        assertEquals(2, history.size)
        assertEquals(3600000L, history[0].currentPositionMs)
        assertEquals("tv:1399", history[1].mediaId)
        assertNull(history[1].episodeTitle)
        assertNull(history[1].seasonNumber)
        assertEquals("default_user", history[1].profileId)
        assertFalse(history[1].isCompleted)

        val addons = ConfigurationBackupManager.decodeBackupSection<ManagedAddon>(
            root.getJSONArray("addons")
        )
        assertEquals(2, addons.size)
        assertEquals("com.example.addon", addons[0].manifest!!.id)
        assertEquals("stream", addons[0].manifest!!.resources.single().name)
        assertTrue(addons[0].isActive)
        assertNull(addons[1].manifest)
        assertTrue(addons[1].enabled)
        assertFalse(addons[1].isActive)
    }

    @Test
    fun `legacy backup sections decode under their old names`() {
        val root = JSONObject(fixture("configuration-backup-legacy.json"))

        val saved = ConfigurationBackupManager.decodeBackupSection<WatchlistEntity>(
            root.getJSONArray("watchlist")
        )
        assertEquals("movie:13", saved.single().mediaId)
        assertNull(saved.single().posterUrl)

        val history = ConfigurationBackupManager.decodeBackupSection<PlaybackHistoryEntity>(
            root.getJSONArray("continueWatching")
        )
        assertEquals(120000L, history.single().currentPositionMs)
        assertNull(history.single().posterUrl)

        val prefs = ConfigurationBackupManager.decodeBackupPreferences(
            root.getJSONObject("preferences")
        )
        assertEquals("720p", prefs["default_quality"])
        assertEquals(true, prefs["first_run_completed"])
    }

    // ---- Stored profiles blob (tavro_profiles preferences JSON) ----

    @Test
    fun `legacy profiles blob decodes and normalizes onto current ids and avatars`() {
        val decoded = decodeStoredProfiles(fixture("profiles-legacy.json"))
        assertEquals(3, decoded.size)

        val normalized = normalizeStoredProfiles(decoded)

        val primary = normalized[0]
        assertEquals("default_user", primary.id)
        assertEquals(ProfileType.ADMIN, primary.type)
        assertTrue(primary.isLocked)
        assertEquals("1234", primary.pin)
        assertNull(primary.pinHash)
        // Removed legacy preset folds onto the current default set.
        assertEquals("default1", primary.avatarId)
        assertEquals("default1", primary.avatarPresetId)
        assertEquals(emptyMap<String, String>(), primary.equippedCosmetics)

        val kids = normalized[1]
        assertEquals("kids-1", kids.id)
        assertTrue(kids.isKidsProfile)
        // Custom photo avatars pass through untouched.
        assertEquals("custom:/data/user/0/files/avatar.png", kids.avatarId)
        assertEquals("banner_neon", kids.equippedPixelBannerKey())

        val guest = normalized[2]
        assertTrue(guest.id.isNotBlank())
        assertEquals(ProfileType.GUEST, guest.type)
        assertEquals("gift:golden_crown", guest.avatarId)
        assertFalse(guest.isLocked)
    }

    @Test
    fun `malformed profiles blob throws so the caller can fall back to defaults`() {
        var threw = false
        try {
            decodeStoredProfiles("[{\"name\": ")
        } catch (_: Exception) {
            threw = true
        }
        assertTrue(threw)
    }
}
