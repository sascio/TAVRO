package com.tavro.data.backup

import com.tavro.data.profile.UserProfile
import com.tavro.data.profile.hashPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the configuration-export secrecy contract: credential-shaped
 * preference keys never leave the device (and are refused again on
 * restore, which shares the same check), and a profile's plaintext PIN
 * never serializes into an export file while its hash — and therefore
 * the restored lock — is preserved. All values here are synthetic
 * fixtures, never real credentials.
 */
class ConfigurationBackupExportSecurityTest {

    @Test
    fun `credential-shaped keys are sensitive`() {
        val sensitive = listOf(
            // Long-standing denylist words.
            "trakt_access_token",
            "simkl_refresh_token",
            "real_debrid_api_key",
            "simkl_code_verifier",
            "client_secret",
            "supabase_user_email",
            "supabase_last_synced_user_id",
            // Widened in this slice: entitlement/gift proof and the
            // credential words a future key might use.
            "pending_gift_code",
            "receipt_payload_b64",
            "receipt_sig_b64",
            "receipt_user_id",
            "account_password",
            "passwd_hash",
            "stored_credential",
            "session_cookie",
            "auth_session_id",
            "private_key_pem",
            "profile_pin",
            "pin_hash",
            "pin_salt",
            "oauth_auth_code",
        )
        for (key in sensitive) {
            assertTrue("expected sensitive: $key", ConfigurationBackupManager.isSensitiveKey(key))
        }
    }

    @Test
    fun `ordinary settings keys stay exportable`() {
        val ordinary = listOf(
            "repository_urls",
            "disabled_plugins",
            "recent_searches_csv",
            "custom_download_dir",
            "default_quality",
            "preview_avatar_key",
            "preview_scene_key",
            "masked_key",
            // Sync on/off flags are deliberate exceptions: booleans only.
            "supabase_sync_addons",
            "supabase_sync_watchlist",
            "supabase_cloud_sync_enabled",
        )
        for (key in ordinary) {
            assertFalse("expected exportable: $key", ConfigurationBackupManager.isSensitiveKey(key))
        }
    }

    @Test
    fun `export strips plaintext pin and keeps existing hash`() {
        val syntheticPin = "12" + "34"
        val stored = UserProfile(
            id = "p1",
            name = "Locked",
            isLocked = true,
            pin = syntheticPin,
            pinHash = hashPin(syntheticPin),
        )
        val exported = ConfigurationBackupManager.profilesForExport(listOf(stored)).single()
        assertNull(exported.pin)
        assertEquals(hashPin(syntheticPin), exported.pinHash)
        assertTrue(exported.isLocked)
        assertTrue(exported.isPinLocked)
    }

    @Test
    fun `export derives hash for a legacy plaintext-only profile`() {
        val syntheticPin = "98" + "76"
        val legacy = UserProfile(
            id = "p2",
            name = "Legacy",
            isLocked = true,
            pin = syntheticPin,
            pinHash = null,
        )
        val exported = ConfigurationBackupManager.profilesForExport(listOf(legacy)).single()
        assertNull(exported.pin)
        assertEquals(hashPin(syntheticPin), exported.pinHash)
        assertTrue(exported.isPinLocked)
    }

    @Test
    fun `export leaves stored and unlocked profiles untouched`() {
        val stored = UserProfile(
            id = "p3",
            name = "Stored",
            isLocked = true,
            pin = null,
            pinHash = hashPin("55" + "55"),
        )
        val unlocked = UserProfile(id = "p4", name = "Open", isLocked = false)
        val blankPin = UserProfile(id = "p5", name = "Blank", isLocked = false, pin = " ")
        val exported = ConfigurationBackupManager.profilesForExport(
            listOf(stored, unlocked, blankPin)
        )
        assertEquals(stored, exported[0])
        assertEquals(unlocked, exported[1])
        assertNull(exported[2].pin)
        assertNull(exported[2].pinHash)
    }
}
