package com.tavro.core.gifts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GiftPolicyCommonTest {

    @Test
    fun clockGuardDetectsRollbackBeyondTolerance() {
        val evaluation = GiftClockGuard.evaluate(
            anchor = ClockAnchor(lastKnownWallMs = 1_000_000L),
            currentWallMs = 1_000_000L - GiftClockGuard.ROLLBACK_TOLERANCE_MS - 1L,
            currentElapsedRealtimeMs = 0L,
            receiptIatMs = 0L,
            receiptRefreshAfterMs = null,
            receiptExpMs = null,
        )
        assertTrue(evaluation.isClockTampered)
        assertTrue(evaluation.needsServerRefresh)
        assertFalse(evaluation.isOfflineGraceExpired)
    }

    @Test
    fun clockGuardUsesMonotonicEstimateWhenWallClockIsBehind() {
        val evaluation = GiftClockGuard.evaluate(
            anchor = ClockAnchor(
                lastKnownServerNowMs = 2_000_000L,
                lastKnownWallMs = 2_000_000L,
                lastElapsedRealtimeMs = 500_000L,
            ),
            currentWallMs = 2_010_000L,
            currentElapsedRealtimeMs = 560_000L,
            receiptIatMs = 0L,
            receiptRefreshAfterMs = null,
            receiptExpMs = 3_000_000L,
        )
        assertEquals(2_060_000L, evaluation.effectiveNowMs)
        assertFalse(evaluation.isClockTampered)
        assertFalse(evaluation.needsServerRefresh)
    }

    @Test
    fun entitlementResolverSkipsExpiredGrantsAndKeepsHighestQuota() {
        val receipt = SignedGiftReceipt(
            sub = "user-1",
            ver = 7,
            expMs = 9_000L,
            activeGrants = listOf(
                SignedReceiptGrant(
                    grantId = "expired",
                    expiresAtMs = 1_000L,
                    entitlements = listOf(GiftEntitlement.FeatureUnlock(key = "old_feature")),
                ),
                SignedReceiptGrant(
                    grantId = "live",
                    entitlements = listOf(
                        GiftEntitlement.FeatureUnlock(key = "new_feature"),
                        GiftEntitlement.QuotaOverride(key = "downloads", limit = 3),
                        GiftEntitlement.QuotaOverride(key = "downloads", limit = 9),
                        GiftEntitlement.FeatureUnlock(key = "future_only", minAppBuild = 999),
                    ),
                ),
            ),
        )
        val snapshot = GiftEntitlementResolver.resolveFromReceipt(
            receipt = receipt,
            currentAppBuild = 100,
            nowMs = 2_000L,
        )
        assertEquals("user-1", snapshot.userId)
        assertEquals(7, snapshot.entitlementVersion)
        assertEquals(setOf("new_feature"), snapshot.unlockedFeatures)
        assertEquals(mapOf("downloads" to 9), snapshot.quotaOverrides)
        assertEquals(9_000L, snapshot.receiptExpiresAtMs)
    }
}
