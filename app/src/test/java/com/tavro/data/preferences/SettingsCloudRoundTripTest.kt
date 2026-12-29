package com.tavro.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.trailer.TrailerPreviewSettings
import com.tavro.core.sync.supabase.CloudSettingEntry
import com.tavro.data.sync.supabase.SyncEfficiencyPolicy
import com.tavro.data.security.KeystoreTokenCipher
import com.tavro.data.security.RawAesGcmEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsCloudRoundTripTest {
    private lateinit var context: Context
    private lateinit var repo: PreferencesRepository

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        // Each Robolectric test gets its own application context; do not retain the
        // production singleton from an earlier test's SharedPreferences storage.
        repo = PreferencesRepository.createForTesting(context, KeystoreTokenCipher(RawAesGcmEngine()))
    }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun `explicit current layout appearance and playback preferences round trip through cloud payload`() = runBlocking {
        repo.setHomeTrailerPreview(TrailerPreviewSettings(true, false, 7))
        repo.setDetailsTrailerPreview(TrailerPreviewSettings(false, true, 3))
        repo.setGlassPerformanceMode(true)
        repo.setProgressiveTopBlur(true)
        repo.setPreferredRefreshRateHz(120)
        repo.setMediaDetailsLayoutStyle(MediaDetailsLayoutStyle.KEY_ART_STAGE)
        repo.setEpisodeLayoutStyle(EpisodeLayoutStyle.VERTICAL)
        repo.setStreamBadgesEnabled(false)
        repo.setAppIconId("default")
        repo.setPlayerAspectRatio("ZOOM")
        repo.setPlaybackBufferSizeMb(25)
        repo.setPlayerDecoderMode("HARDWARE")
        repo.setAutoCheckUpdates(false)
        repo.setIncludePrereleases(true)
        repo.setTypographyState(TypographyPreferencesState(
            selectedFontId = AppFontPreset.INTER_CLASSIC.id,
            useCondensedMetadata = true,
            textScale = AppTextScale.LARGE,
            customFontScope = CustomFontScope.HEADINGS,
            displayNormalizeEnabled = false,
        ))
        assertEquals("Local font write must update startup mirror", AppFontPreset.INTER_CLASSIC.id,
            AppFontManager.readSyncState(context).selectedFontId)
        val keys = setOf("home_trailer_enabled", "home_trailer_sound", "home_trailer_delay",
            "details_trailer_enabled", "details_trailer_sound", "details_trailer_delay",
            "glass_performance_mode", "progressive_top_blur", "preferred_refresh_rate_hz",
            "media_details_layout_style", "episode_layout_style", "stream_badges_enabled", "app_icon_id",
            "player_aspect_ratio", "playback_buffer_size_mb", "player_decoder_mode",
            "hardware_acceleration_enabled", "app_font_id", "use_condensed_metadata", "app_text_scale",
            "custom_font_scope", "display_normalize_enabled", "auto_check_updates", "include_prereleases")
        val saved = repo.getAllSyncableSettings().filterKeys { it in keys }
        assertEquals(keys, saved.keys)
        assertEquals("false", saved["details_trailer_enabled"])
        assertEquals("HARDWARE", saved["player_decoder_mode"])
        // Exercise the actual Supabase per-key `{val, ts}` wire model, not a different backup format.
        val encoded = Json.encodeToString(saved.mapValues { CloudSettingEntry(value = it.value, ts = 1234L) })
        val remote = Json.decodeFromString<Map<String, CloudSettingEntry>>(encoded).mapValues { it.value.value }
        repo.setHomeTrailerPreview(TrailerPreviewSettings(false, true, 0))
        repo.setDetailsTrailerPreview(TrailerPreviewSettings(true, false, 0))
        repo.setGlassPerformanceMode(false)
        repo.setMediaDetailsLayoutStyle(MediaDetailsLayoutStyle.CLASSIC)
        repo.setPlayerDecoderMode("SOFTWARE")
        repo.setTypographyState(TypographyPreferencesState())
        assertEquals("Fixture reset must update startup mirror", AppFontPreset.DEVICE_SYSTEM.id,
            AppFontManager.readSyncState(context).selectedFontId)
        assertEquals(AppFontPreset.INTER_CLASSIC.id, remote["app_font_id"])
        repo.applySyncableSettings(remote, isInitialRestore = true)
        assertEquals(saved, repo.getAllSyncableSettings().filterKeys { it in keys })
        assertEquals(TrailerPreviewSettings(true, false, 7), repo.homeTrailerPreview.first())
        assertEquals(TrailerPreviewSettings(false, true, 3), repo.detailsTrailerPreview.first())
        assertEquals(MediaDetailsLayoutStyle.KEY_ART_STAGE, repo.cachedMediaDetailsLayoutStyle)
        assertEquals(EpisodeLayoutStyle.VERTICAL, repo.cachedEpisodeLayoutStyle)
        val restoredMirror = AppFontManager.readSyncState(context.applicationContext)
        assertEquals(AppFontPreset.INTER_CLASSIC.id, restoredMirror.selectedFontId)
        assertEquals(AppTextScale.LARGE, restoredMirror.textScale)
        assertTrue(restoredMirror.useCondensedMetadata)
        assertEquals(CustomFontScope.HEADINGS, restoredMirror.customFontScope)
        assertFalse(restoredMirror.displayNormalizeEnabled)
        assertEquals(repo.typographyState.first(), restoredMirror)
        assertEquals("HARDWARE", repo.playerDecoderMode.first())
        assertTrue(repo.hardwareAccelerationEnabled.first())
    }

    @Test fun `legacy decoder and malformed cloud values cannot break local playback`() = runBlocking {
        repo.setPlayerDecoderMode("HARDWARE")
        repo.applySyncableSettings(mapOf("hardware_acceleration_enabled" to "false"))
        assertEquals("SOFTWARE", repo.playerDecoderMode.first())
        assertFalse(repo.hardwareAccelerationEnabled.first())
        repo.applySyncableSettings(mapOf("home_trailer_delay" to "9999", "details_trailer_delay" to "-2",
            "home_trailer_enabled" to "invalid", "playback_buffer_size_mb" to "9999",
            "player_aspect_ratio" to "INVALID", "app_font_id" to "custom:unknown"))
        assertEquals(10, repo.homeTrailerPreview.first().delaySeconds)
        assertEquals(0, repo.detailsTrailerPreview.first().delaySeconds)
        assertTrue(repo.playbackBufferSizeMb.first() <= PreferencesRepository.getMaxSupportedBufferSizeMb(context))
        assertEquals("100", repo.getAllSyncableSettings()["playback_buffer_size_mb"])
        assertFalse(repo.getAllSyncableSettings().values.contains("custom:unknown"))
    }

    @Test fun `private device-specific records never enter cloud settings JSON`() = runBlocking {
        repo.setCustomDownloadDir("/local/test-private-folder")
        repo.setStreamBadgeUrls(listOf("https://example.invalid/private?token=synthetic"))
        repo.setTypographyState(TypographyPreferencesState(
            selectedFontId = "custom:local-only",
            customFonts = listOf(CustomFontRecord("custom:local-only", "Local", "local.ttf", "ttf", 42L, true)),
        ))
        val snap = repo.getAllSyncableSettings()
        for (key in listOf("custom_download_dir", "stream_badge_urls_json", "custom_fonts_json", "app_font_id",
            "supabase_access_token", "supabase_refresh_token", "trakt_access_token", "simkl_access_token",
            "real_debrid_api_key", "all_debrid_api_key", "torbox_api_key", "crash_reporting_enabled")) {
            assertFalse("private key $key", snap.containsKey(key))
        }
        assertFalse(snap.values.any { it.contains("test-private-folder") || it.contains("synthetic") || it.contains("local.ttf") })
        repo.applySyncableSettings(mapOf("custom_download_dir" to "/other", "stream_badge_urls_json" to "https://other.invalid/",
            "custom_fonts_json" to "[]", "app_font_id" to "custom:remote"))
        assertEquals("custom:local-only", repo.typographyState.first().selectedFontId)
        assertEquals(1, repo.typographyState.first().customFonts.size)
        assertEquals(listOf("https://example.invalid/private?token=synthetic"), repo.streamBadgeUrls.first())
    }

    @Test fun `new settings become dirty even when an older sync snapshot had no keys`() {
        val old = mapOf("amoled_mode" to "true")
        val local = old + mapOf("home_trailer_enabled" to "false", "glass_performance_mode" to "true")
        val delta = SyncEfficiencyPolicy.computeSettingsDiff(old, local, old, SyncEfficiencyPolicy.hashSettings(old))
        assertEquals(mapOf("home_trailer_enabled" to "false", "glass_performance_mode" to "true"), delta.toPush)
        val settled = SyncEfficiencyPolicy.computeSettingsDiff(delta.resolvedSnapshot, local, local, SyncEfficiencyPolicy.hashSettings(local))
        assertTrue(settled.toPush.isEmpty())
        assertTrue(settled.toPull.isEmpty())
    }
}
