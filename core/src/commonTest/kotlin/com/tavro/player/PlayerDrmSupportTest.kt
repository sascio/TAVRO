package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The DRM gate is the one piece of player policy that must be identical on
 * every platform, because it decides failover: a source this engine cannot
 * play must be rejected instantly, not after a licence timeout.
 */
class PlayerDrmSupportTest {

    /** Android-engine shape: every scheme TAVRO sources use is playable. */
    private val androidLike = DrmCapabilities(
        widevine = true,
        playReady = true,
        fairPlay = false,
        clearKeyLocalKeys = true,
        clearKeyLicenseUrl = true,
        clearKeyInHls = true,
    )

    /** iOS-engine shape: no Widevine/PlayReady CDM, ClearKey local keys only, not in HLS. */
    private val iosLike = DrmCapabilities(
        widevine = false,
        playReady = false,
        fairPlay = false,
        clearKeyLocalKeys = true,
        clearKeyLicenseUrl = false,
        clearKeyInHls = false,
    )

    @Test
    fun noDrmIsAlwaysSupported() {
        assertIs<DrmSupportDecision.Supported>(
            PlayerDrmSupport.evaluate(iosLike, drm = null, container = PlayerContainer.HLS),
        )
    }

    @Test
    fun widevineAndPlayReadyPlayOnAndroidButFailFastOnIos() {
        for (scheme in listOf(DrmScheme.WIDEVINE, DrmScheme.PLAYREADY)) {
            val drm = PlayerDrm(scheme = scheme, licenseUrl = "https://example.invalid/license")
            assertIs<DrmSupportDecision.Supported>(
                PlayerDrmSupport.evaluate(androidLike, drm, PlayerContainer.DASH),
            )
            val decision = PlayerDrmSupport.evaluate(iosLike, drm, PlayerContainer.DASH)
            val unsupported = assertIs<DrmSupportDecision.Unsupported>(decision)
            assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, unsupported.error.kind)
            // Failover, not a dead end: another server may serve it playable.
            assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, unsupported.error.suggestedAction)
        }
    }

    @Test
    fun clearKeyWithLocalKeysPlaysOnIosDashButNotHls() {
        val drm = PlayerDrm(
            scheme = DrmScheme.CLEARKEY,
            clearKeys = mapOf("00112233" to "44556677"),
        )
        assertIs<DrmSupportDecision.Supported>(
            PlayerDrmSupport.evaluate(iosLike, drm, PlayerContainer.DASH),
        )
        assertIs<DrmSupportDecision.Unsupported>(
            PlayerDrmSupport.evaluate(iosLike, drm, PlayerContainer.HLS),
        )
        assertIs<DrmSupportDecision.Supported>(
            PlayerDrmSupport.evaluate(androidLike, drm, PlayerContainer.HLS),
        )
    }

    @Test
    fun clearKeyLicenceUrlOnlyNeedsLicenceSupport() {
        val drm = PlayerDrm(
            scheme = DrmScheme.CLEARKEY,
            licenseUrl = "https://example.invalid/license",
        )
        assertIs<DrmSupportDecision.Supported>(
            PlayerDrmSupport.evaluate(androidLike, drm, PlayerContainer.DASH),
        )
        assertIs<DrmSupportDecision.Unsupported>(
            PlayerDrmSupport.evaluate(iosLike, drm, PlayerContainer.DASH),
        )
    }

    @Test
    fun clearKeyWithNeitherKeysNorLicenceIsUnsupported() {
        val drm = PlayerDrm(scheme = DrmScheme.CLEARKEY)
        assertIs<DrmSupportDecision.Unsupported>(
            PlayerDrmSupport.evaluate(androidLike, drm, PlayerContainer.DASH),
        )
    }

    @Test
    fun unknownSchemeIsUnsupportedEverywhere() {
        val drm = PlayerDrm(scheme = DrmScheme.UNKNOWN, rawScheme = "some-future-drm")
        val decision = PlayerDrmSupport.evaluate(androidLike, drm, PlayerContainer.AUTO)
        val unsupported = assertIs<DrmSupportDecision.Unsupported>(decision)
        assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, unsupported.error.kind)
    }
}
