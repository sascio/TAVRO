package com.tavro.core.gifts

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GiftModelsCommonTest {

    @Test
    fun wireEnumsFallBackSafely() {
        assertEquals(GiftCategory.SUPPORTER, GiftCategory.fromWire(" Supporter "))
        assertEquals(GiftCategory.GOODWILL, GiftCategory.fromWire("nope"))
        assertEquals(GiftCategory.GOODWILL, GiftCategory.fromWire(null))
        assertEquals(GiftStatus.ACTIVE, GiftStatus.fromWire("active"))
        assertEquals(GiftStatus.UNOPENED, GiftStatus.fromWire(null))
        assertEquals(CosmeticSlot.PIXEL_BANNER, CosmeticSlot.fromWire("pixel_banner"))
        assertNull(CosmeticSlot.fromWire("nope"))
    }

    @Test
    fun entitlementSerializerRoundTripsKnownKinds() {
        val feature = Json.decodeFromString<GiftEntitlement>(
            """{"kind":"feature","key":"f1","label":"F","min_app_build":3}""",
        )
        assertIs<GiftEntitlement.FeatureUnlock>(feature)
        assertEquals("f1", feature.key)
        assertEquals(3, feature.minAppBuild)
        assertEquals(
            feature,
            Json.decodeFromString<GiftEntitlement>(Json.encodeToString<GiftEntitlement>(feature)),
        )

        val cosmetic = Json.decodeFromString<GiftEntitlement>(
            """{"kind":"cosmetic","key":"c1","slot":"avatar_preset","exclusive_per_profile":false}""",
        )
        assertIs<GiftEntitlement.CosmeticUnlock>(cosmetic)
        assertEquals(CosmeticSlot.AVATAR_PRESET, cosmetic.slot)
        assertFalse(cosmetic.exclusivePerProfile)
    }

    @Test
    fun entitlementSerializerKeepsUnknownKindsAndBadSlots() {
        val unknown = Json.decodeFromString<GiftEntitlement>(
            """{"kind":"future_kind","key":"k"}""",
        )
        assertIs<GiftEntitlement.Unknown>(unknown)
        assertEquals("future_kind", unknown.kind)

        val badSlot = Json.decodeFromString<GiftEntitlement>(
            """{"kind":"cosmetic","key":"c1","slot":"hat"}""",
        )
        assertIs<GiftEntitlement.Unknown>(badSlot)
    }

    @Test
    fun grantRecordEffectivenessNeedsActiveAndUnexpired() {
        val active = GiftGrantRecord(id = "g1", status = "active", expiresAtMs = 2_000L)
        assertTrue(active.isCurrentlyEffective(nowMs = 1_000L))
        assertFalse(active.isCurrentlyEffective(nowMs = 2_000L))
        assertFalse(GiftGrantRecord(id = "g2", status = "unopened").isCurrentlyEffective(0L))
        assertEquals(GiftCategory.GOODWILL, active.categoryEnum)
        assertFalse(active.hasPendingChoices)
        assertTrue(
            GiftGrantRecord(id = "g3", pendingSlotChoices = mapOf("avatar_preset" to 1))
                .hasPendingChoices,
        )
    }

    @Test
    fun entitlementSnapshotFeatureAndBundledCosmetics() {
        val snapshot = EntitlementSnapshot(
            unlockedFeatures = setOf(EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE),
        )
        assertTrue(snapshot.hasFeature("anything"))
        assertTrue(snapshot.hasAllCosmeticsAccess)

        val bundled = mapOf(
            CosmeticSlot.AVATAR_PRESET to listOf(
                UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "avatar.one", "One"),
                UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "BAD KEY!", "Bad"),
            ),
        )
        val merged = snapshot.withBundledCatalogIfAllAccess(bundled)
        assertEquals(listOf("avatar.one"), merged.unlockedAvatars().map { it.key })

        val standard = EntitlementSnapshot()
        assertFalse(standard.hasFeature("anything"))
        assertEquals(standard, standard.withBundledCatalogIfAllAccess(bundled))
    }

    @Test
    fun cosmeticSanitizerPinsKeyColorAndRemoteArtRules() {
        assertEquals("#46D2FF", CosmeticSanitizer.sanitizeHexColor("#46D2FF"))
        assertEquals("#46D2FF", CosmeticSanitizer.sanitizeHexColor("red"))
        assertEquals("avatar.one", CosmeticSanitizer.sanitizeCosmeticKey(" Avatar.One "))
        assertNull(CosmeticSanitizer.sanitizeCosmeticKey("bad key!"))
        assertNull(CosmeticSanitizer.sanitizeCosmeticKey(null))

        assertEquals(
            "https://raw.githubusercontent.com/a/b.png",
            CosmeticSanitizer.sanitizeRemoteArtUrl("https://raw.githubusercontent.com/a/b.png"),
        )
        assertEquals(
            "https://x.supabase.co/a.png",
            CosmeticSanitizer.sanitizeRemoteArtUrl("https://x.supabase.co/a.png"),
        )
        // Cleartext, user-info, IP literals, localhost and unlisted hosts
        // must never be accepted as remote cosmetic art.
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("http://raw.githubusercontent.com/a.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://user@raw.githubusercontent.com/a.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://127.0.0.1/a.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://localhost/a.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://evil.example/a.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("not a url"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl(null))
    }

    @Test
    fun giftCodeNormalizationGroupsAndPrefixes() {
        assertEquals("EUTH-ABCD-1234", CosmeticSanitizer.normalizeGiftCode("abcd1234"))
        assertEquals("EUTH-ABCD-1234", CosmeticSanitizer.normalizeGiftCode("EUTH-abcd-1234"))
        assertEquals("ABC", CosmeticSanitizer.normalizeGiftCode("a-b-c"))
        assertEquals("", CosmeticSanitizer.normalizeGiftCode(null))
    }
}
