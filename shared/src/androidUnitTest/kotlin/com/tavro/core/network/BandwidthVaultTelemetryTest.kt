package com.tavro.core.network

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins for the Expert CU round24 move (sascio): BandwidthEstimator +
 * VaultCallTelemetry verbatim in :shared androidMain, plus the
 * caller-resolved [bindDohDnsTelemetry] assembly prep. No network,
 * no Android framework calls (null Context path only, telemetry
 * disabled so android.util.Log is never touched). Global seams are
 * reset after every test, mirroring DohDnsTelemetrySeamTest.
 */
class BandwidthVaultTelemetryTest {

    @AfterTest
    fun resetGlobals() {
        DohDns.bindTelemetry(null, null)
        BandwidthEstimator.Default.resetForTesting()
        VaultCallTelemetry.enabled = false
        VaultCallTelemetry.currentScreen = "startup"
        VaultCallTelemetry.reset()
    }

    @Test
    fun coldStartWithoutContextFallsBackToDefaultPrior() {
        val estimator = BandwidthEstimator.Default
        assertEquals(
            BandwidthEstimator.DEFAULT_BITRATE_BPS,
            estimator.estimateColdStartFromCapabilities(null),
        )
        assertEquals(
            BandwidthEstimator.DEFAULT_BITRATE_BPS,
            estimator.getEstimatedBandwidthBps(null),
        )
    }

    @Test
    fun throughputSamplesFilterSmallPayloadsAndFeedEwma() {
        val estimator = BandwidthEstimator.Default
        estimator.recordThroughputSample(bytesTransferred = 1024L, durationMs = 100L)
        assertEquals(
            BandwidthEstimator.DEFAULT_BITRATE_BPS,
            estimator.getEstimatedBandwidthBps(null),
        )
        // 1 MiB in 1000 ms = 8_388_608 bps, first sample sets EWMA.
        estimator.recordThroughputSample(bytesTransferred = 1024L * 1024L, durationMs = 1000L)
        assertEquals(8_388_608L, estimator.getEstimatedBandwidthBps(null))
    }

    @Test
    fun qualityTiersAndConflictUseShippedThresholds() {
        val estimator = BandwidthEstimator.Default
        assertEquals("480p", estimator.decideAutoQuality(2_000_000L))
        assertEquals("720p", estimator.decideAutoQuality(8_000_000L))
        assertEquals("1080p", estimator.decideAutoQuality(20_000_000L))
        assertEquals("4K", estimator.decideAutoQuality(40_000_000L))
        assertEquals(22_000_000L, estimator.getRequiredBitrate("2160p"))
        assertEquals("1080p", estimator.normalizeTier(" FHD "))
        assertEquals("Auto", estimator.normalizeTier("auto"))

        val conflict = estimator.checkQualityConflict("4K", estimatedBps = 8_000_000L)
        assertEquals("4K", conflict?.requestedQuality)
        assertEquals(22_000_000L, conflict?.requiredBitrateBps)
        assertNull(estimator.checkQualityConflict("auto", estimatedBps = 1L))
        estimator.suppressConflictForSession("4K")
        assertTrue(estimator.isTierSuppressed("2160p"))
        assertNull(estimator.checkQualityConflict("4K", estimatedBps = 8_000_000L))
    }

    @Test
    fun vaultEndpointNormalizationMatchesShippedRules() {
        assertEquals(
            "/3/movie/:id",
            VaultCallTelemetry.normalizeEndpoint("/3/movie/123"),
        )
        // Shipped rules key off the /3 prefix: the first regex rewrites
        // /3/tv/<id> to /3/tv/:id, the second then collapses the
        // season/episode numbers, keeping the /3 prefix.
        assertEquals(
            "/3/tv/:id/season/:n/episode/:e",
            VaultCallTelemetry.normalizeEndpoint("/3/tv/42/season/2/episode/5"),
        )
        // A bare /tv/... path matches neither shipped regex and is
        // returned unchanged (shipped quirk, pinned as-is).
        assertEquals(
            "/tv/42/season/2/episode/5",
            VaultCallTelemetry.normalizeEndpoint("/tv/42/season/2/episode/5"),
        )
        assertEquals(
            "/3/person/:id",
            VaultCallTelemetry.normalizeEndpoint("/3/person/7"),
        )
        VaultCallTelemetry.markScreen("  ")
        assertEquals("unknown", VaultCallTelemetry.currentScreen)
    }

    @Test
    fun bindingInstallsCoreParityTelemetryAndUnbindRestoresAbsence() {
        bindDohDnsTelemetry()
        val bound = DohDns.createOkHttpClient()
        assertEquals(listOf(VaultCallTelemetry.interceptor), bound.interceptors)
        // Event-listener half lands only on lazy sharedBaseClient,
        // which an earlier test may already have frozen, so it is
        // not assertable here; interceptor half is per-call (above).
        DohDns.bindTelemetry(null, null)
        assertTrue(DohDns.createOkHttpClient().interceptors.isEmpty())
    }
}
