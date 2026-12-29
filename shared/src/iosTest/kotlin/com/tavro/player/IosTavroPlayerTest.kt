package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Phase 2 contract tests for the iOS engine skeleton. These run on the iOS
 * simulator in CI and deliberately avoid network/playback: they pin the
 * synchronous DRM gate, honest capabilities and release semantics that
 * failover and hero surfaces depend on.
 */
class IosTavroPlayerTest {

    @Test
    fun widevineSourceIsRejectedSynchronously() {
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        val outcome = player.load(
            PlaybackRequest(
                url = "https://example.invalid/manifest.mpd",
                drm = PlayerDrm(scheme = DrmScheme.WIDEVINE, licenseUrl = "https://example.invalid/lic"),
            ),
        )
        val rejected = assertIs<PlayerLoadOutcome.Rejected>(outcome)
        assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, rejected.error.kind)
        assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, rejected.error.suggestedAction)
        assertEquals(PlaybackPhase.ERROR, player.state.value.phase)
        player.release()
    }

    @Test
    fun playReadyAndClearKeySourcesAreRejectedSynchronously() {
        val player = IosTavroPlayer(PlaybackMode.HERO_HOME)
        listOf(DrmScheme.PLAYREADY, DrmScheme.CLEARKEY, DrmScheme.FAIRPLAY, DrmScheme.UNKNOWN)
            .forEach { scheme ->
                val outcome = player.load(
                    PlaybackRequest(
                        url = "https://example.invalid/stream",
                        drm = PlayerDrm(scheme = scheme, licenseUrl = "https://example.invalid/lic"),
                    ),
                )
                assertIs<PlayerLoadOutcome.Rejected>(outcome, "scheme $scheme must be rejected on iOS v1")
            }
        player.release()
    }

    @Test
    fun capabilitiesAreHonestForV1() {
        val caps = IosTavroPlayer(PlaybackMode.MAIN).capabilities
        assertFalse(caps.pictureInPicture)
        assertFalse(caps.dialogueBoost)
        assertFalse(caps.nightModeDrc)
        assertFalse(caps.subtitleStyling)
        assertTrue(caps.separateAudioStream)
        assertEquals(DrmCapabilities.NONE, caps.drm)
    }

    @Test
    fun releaseIsIdempotentAndLaterLoadsAreRejected() {
        val player = IosTavroPlayer(PlaybackMode.AMBIENT)
        player.release()
        player.release()
        val outcome = player.load(PlaybackRequest(url = "https://example.invalid/a.mp4"))
        assertIs<PlayerLoadOutcome.Rejected>(outcome)
        // Commands after release are no-ops, never crashes.
        player.play()
        player.pause()
        player.stop()
        assertFalse(player.requestPictureInPicture())
    }

    @Test
    fun factoryCreatesOneInstancePerSurface() {
        val factory = IosTavroPlayerFactory()
        val hero = factory.create(PlaybackMode.HERO_HOME)
        val main = factory.create(PlaybackMode.MAIN)
        assertEquals(PlaybackMode.HERO_HOME, hero.mode)
        assertEquals(PlaybackMode.MAIN, main.mode)
        hero.release()
        main.release()
    }
}
