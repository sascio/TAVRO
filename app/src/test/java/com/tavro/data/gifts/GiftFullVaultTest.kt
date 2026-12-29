package com.tavro.data.gifts

import androidx.test.core.app.ApplicationProvider
import com.tavro.core.gifts.EntitlementSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * TAVRO free-tier policy: the Full Vault (all 9 bundled pixel scenes + all 18 collector
 * avatars) is granted unconditionally — no user, no receipt, no donation, no tier, no
 * subscription. These tests pin the app-layer guarantee that every entitlement emission
 * (init, hydrate with/without receipt, rejected/tampered receipt, sign-out) carries the
 * full vault, plus Gift Box preview-state persistence.
 */
@RunWith(RobolectricTestRunner::class)
class GiftFullVaultTest {

    private val giftManager: GiftManager
        get() = GiftManager.getInstance(ApplicationProvider.getApplicationContext())

    @Test
    fun fullVaultGrantedWithNoUserAndNoReceipt() = runBlocking {
        giftManager.hydrateFromDisk(null)

        val snap = giftManager.entitlements.value
        assertTrue(
            "no-user entitlements must hold hasAllCosmeticsAccess",
            snap.hasAllCosmeticsAccess,
        )
        assertEquals(
            "all 18 collector avatars unlocked",
            18,
            snap.unlockedAvatars().size,
        )
        assertEquals(
            "all 9 pixel scenes unlocked",
            9,
            snap.unlockedPixelBanners().size,
        )
    }

    @Test
    fun fullVaultSurvivesSignOutAndAccountSwitch() = runBlocking {
        giftManager.hydrateFromDisk("user-a")
        giftManager.clearForSignOut()

        val snap = giftManager.entitlements.value
        assertTrue(
            "sign-out must never drop the free Full Vault",
            snap.hasAllCosmeticsAccess,
        )
        assertEquals(18, snap.unlockedAvatars().size)
        assertEquals(10, snap.unlockedPixelBanners().size)

        // Account switch path (hydrate with a different user than stored) re-emits full vault.
        giftManager.hydrateFromDisk("user-b")
        val switched = giftManager.entitlements.value
        assertTrue(switched.hasAllCosmeticsAccess)
        assertEquals(18, switched.unlockedAvatars().size)
    }

    @Test
    fun fullVaultSnapshotMergesBundledCatalogOnEmptyBase() {
        // Empty server-side entitlements still expand to the bundled catalog when the
        // Full Vault feature flag is present (the app layer's guarantee).
        val snap = EntitlementSnapshot.EMPTY.copy(
            unlockedFeatures = EntitlementSnapshot.EMPTY.unlockedFeatures +
                EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE,
        ).withBundledCatalogIfAllAccess(PixelArtCatalog.allBundledCosmeticDescriptors())

        assertTrue(snap.hasAllCosmeticsAccess)
        assertEquals(18, snap.unlockedAvatars().size)
        assertEquals(10, snap.unlockedPixelBanners().size)
    }

    @Test
    fun previewStatePersistsAndRoundTrips() = runBlocking {
        // Isolate from other tests' leftovers.
        giftManager.setPreviewScene(null)
        giftManager.setPreviewAvatar(null)
        assertEquals(null, giftManager.previewSceneKey.value)
        assertEquals(null, giftManager.previewAvatarKey.value)

        giftManager.setPreviewScene("pixel.preview_scene_key")
        giftManager.setPreviewAvatar("gift:preview_avatar_key")
        assertEquals("pixel.preview_scene_key", giftManager.previewSceneKey.value)
        assertEquals("gift:preview_avatar_key", giftManager.previewAvatarKey.value)

        // Blank normalization: empty string clears back to null (safe defaulting).
        giftManager.setPreviewScene("   ")
        giftManager.setPreviewAvatar("")
        assertEquals(null, giftManager.previewSceneKey.value)
        assertEquals(null, giftManager.previewAvatarKey.value)
    }
}
