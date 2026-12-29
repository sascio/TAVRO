package com.tavro.player.android

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.tavro.player.BufferingProfile
import com.tavro.player.DrmScheme
import com.tavro.player.DrmSupportDecision
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerContainer
import com.tavro.player.PlayerDrm
import com.tavro.player.PlayerDrmSupport
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorAction
import com.tavro.player.PlayerErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract tests for slices S1+S2 (ExoPlayer adapter behind the details
 * hero, home hero preview and ambient backdrop).
 *
 * These pin the decisions the surfaces used to make inline, so the adapter
 * cannot quietly change hero behaviour: chunked transfer only for extracted
 * streams, separate audio merged only when present, muted start as volume
 * 0, fast-start only for the hero profiles, and the instant (zero-delay)
 * buffer distinct from the delayed one. Phase/error mapping and the
 * declared capabilities are pinned the same way. Engine playback itself is
 * not exercised here — that is device verification, not a unit test.
 */
class ExoPlayerAdapterContractTest {

    @Test
    fun extractedHeroTrailerKeepsChunkedFastStartMutedPlan() {
        val plan = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/video",
                audioUrl = "https://example.invalid/audio",
                autoPlay = true,
                startMuted = true,
                bufferingProfile = BufferingProfile.FAST_START,
                preferRangeChunkedTransfer = true,
            )
        )
        assertTrue(plan.chunkedTransfer)
        assertTrue(plan.mergeSeparateAudio)
        assertTrue(plan.fastStart)
        assertEquals(0f, plan.initialVolume, 0f)
    }

    @Test
    fun directMediaKeepsPlainUnmutedPlan() {
        // The details surface built a plain data source for direct media and
        // started at volume 1 when not muted; the adapter must not drift.
        val plan = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/direct.mp4",
                audioUrl = null,
                autoPlay = true,
                startMuted = false,
                bufferingProfile = BufferingProfile.FAST_START,
                preferRangeChunkedTransfer = false,
            )
        )
        assertFalse(plan.chunkedTransfer)
        assertFalse(plan.mergeSeparateAudio)
        assertTrue(plan.fastStart)
        assertEquals(1f, plan.initialVolume, 0f)
    }

    @Test
    fun blankAudioUrlDoesNotMergeAndStandardProfileIsNotFastStart() {
        val plan = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/video",
                audioUrl = "  ",
                bufferingProfile = BufferingProfile.STANDARD,
            )
        )
        assertFalse(plan.mergeSeparateAudio)
        assertFalse(plan.fastStart)
        assertFalse(plan.chunkedTransfer)
    }

    @Test
    fun heroTrailerRequestFactoryMatchesDetailsSurfaceShape() {
        val plan = planLoad(
            PlaybackRequest.heroTrailer(
                url = "https://example.invalid/video",
                audioUrl = "https://example.invalid/audio",
            )
        )
        assertTrue(plan.chunkedTransfer)
        assertTrue(plan.mergeSeparateAudio)
        assertTrue(plan.fastStart)
        // heroTrailer defaults to the Instant (zero-delay) shape.
        assertTrue(plan.instantFastStart)
        assertEquals(0f, plan.initialVolume, 0f)
    }

    @Test
    fun homeDirectPreviewKeepsPlainSourceAndInstantSplit() {
        // AutomaticTrailerPreview played direct media on a plain data
        // source (never chunked), fast-start instant only at zero delay.
        val instant = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/direct.mp4",
                autoPlay = true,
                startMuted = true,
                bufferingProfile = BufferingProfile.FAST_START_INSTANT,
                preferRangeChunkedTransfer = false,
            )
        )
        assertFalse(instant.chunkedTransfer)
        assertFalse(instant.mergeSeparateAudio)
        assertTrue(instant.fastStart)
        assertTrue(instant.instantFastStart)
        assertEquals(0f, instant.initialVolume, 0f)

        val delayed = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/direct.mp4",
                autoPlay = true,
                startMuted = false,
                bufferingProfile = BufferingProfile.FAST_START,
                preferRangeChunkedTransfer = false,
            )
        )
        assertTrue(delayed.fastStart)
        assertFalse(delayed.instantFastStart)
        assertEquals(1f, delayed.initialVolume, 0f)
    }

    @Test
    fun ambientExtractedTrailerKeepsChunkedMergedInstantSplit() {
        // AmbientBackdropPlayer always used chunked transfer for extracted
        // streams and merged the separate audio pair; zero delay selected
        // the instant buffer, a configured delay the regular fast-start.
        val instant = planLoad(
            PlaybackRequest.heroTrailer(
                url = "https://example.invalid/video",
                audioUrl = "https://example.invalid/audio",
                startMuted = true,
                instantStart = true,
            )
        )
        assertTrue(instant.chunkedTransfer)
        assertTrue(instant.mergeSeparateAudio)
        assertTrue(instant.fastStart)
        assertTrue(instant.instantFastStart)
        assertEquals(0f, instant.initialVolume, 0f)

        val delayed = planLoad(
            PlaybackRequest.heroTrailer(
                url = "https://example.invalid/video",
                audioUrl = "https://example.invalid/audio",
                startMuted = true,
                instantStart = false,
            )
        )
        assertTrue(delayed.chunkedTransfer)
        assertTrue(delayed.mergeSeparateAudio)
        assertTrue(delayed.fastStart)
        assertFalse(delayed.instantFastStart)
    }

    @Test
    fun detailsFastStartIsNotInstant() {
        // S1 details hero used the default (non-instant) fast-start
        // values; adding the instant variant must not move it.
        val plan = planLoad(
            PlaybackRequest(
                url = "https://example.invalid/video",
                bufferingProfile = BufferingProfile.FAST_START,
                preferRangeChunkedTransfer = true,
            )
        )
        assertTrue(plan.fastStart)
        assertFalse(plan.instantFastStart)
    }

    @Test
    fun volumeFadeEasingIsEaseOutAndClamped() {
        // The ambient backdrop ramped volume with an ease-out curve; the
        // adapter fade must keep that shape (fast start, gentle landing)
        // and never overshoot the 0..1 volume range.
        assertEquals(0f, easeOutQuint(0f), 0f)
        assertEquals(1f, easeOutQuint(1f), 0f)
        assertTrue(easeOutQuint(0.5f) > 0.9f)
        assertEquals(0f, easeOutQuint(-1f), 0f)
        assertEquals(1f, easeOutQuint(2f), 0f)
    }

    @Test
    fun phaseMappingMatchesInlineListenerSemantics() {
        assertEquals(
            PlaybackPhase.IDLE,
            mapPhase(Player.STATE_IDLE, playWhenReady = false, isPlaying = false),
        )
        assertEquals(
            PlaybackPhase.BUFFERING,
            mapPhase(Player.STATE_BUFFERING, playWhenReady = true, isPlaying = false),
        )
        // Buffering while paused by lifecycle is still buffering, not paused:
        // the surface keeps its spinner logic on this distinction.
        assertEquals(
            PlaybackPhase.BUFFERING,
            mapPhase(Player.STATE_BUFFERING, playWhenReady = false, isPlaying = false),
        )
        assertEquals(
            PlaybackPhase.PLAYING,
            mapPhase(Player.STATE_READY, playWhenReady = true, isPlaying = true),
        )
        assertEquals(
            PlaybackPhase.PAUSED,
            mapPhase(Player.STATE_READY, playWhenReady = false, isPlaying = false),
        )
        assertEquals(
            PlaybackPhase.ENDED,
            mapPhase(Player.STATE_ENDED, playWhenReady = false, isPlaying = false),
        )
    }

    @Test
    fun errorKindMappingDrivesFailoverAdvice() {
        assertEquals(
            PlayerErrorKind.NETWORK,
            mapErrorKind(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED),
        )
        assertEquals(
            PlayerErrorKind.HTTP,
            mapErrorKind(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS),
        )
        assertEquals(
            PlayerErrorKind.DRM_LICENSE_FAILED,
            mapErrorKind(PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED),
        )
        assertEquals(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            mapErrorKind(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED),
        )
        assertEquals(
            PlayerErrorKind.CODEC_UNSUPPORTED,
            mapErrorKind(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED),
        )
        assertEquals(
            PlayerErrorKind.DECODER_FAILED,
            mapErrorKind(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED),
        )
        assertEquals(
            PlayerErrorKind.UNKNOWN,
            mapErrorKind(PlaybackException.ERROR_CODE_UNSPECIFIED),
        )
        // Unsupported container/codec must advise trying the next source,
        // the same failover the hero artwork fallback relies on.
        assertEquals(
            PlayerErrorAction.TRY_NEXT_SOURCE,
            PlayerError(
                mapErrorKind(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED),
                "unsupported",
            ).suggestedAction,
        )
    }

    @Test
    fun capabilitiesDeclareOnlyWhatThisSliceImplements() {
        val capabilities = ExoPlayerTavroPlayer.CAPABILITIES
        assertTrue(capabilities.separateAudioStream)
        // Main-player slice (S3) features must not be promised yet.
        assertFalse(capabilities.pictureInPicture)
        assertFalse(capabilities.dialogueBoost)
        assertFalse(capabilities.nightModeDrc)
        assertFalse(capabilities.decoderModeSelection)
        assertFalse(capabilities.subtitleStyling)
        // Android DRM reality: Widevine/PlayReady/ClearKey playable,
        // FairPlay never.
        assertTrue(capabilities.drm.widevine)
        assertTrue(capabilities.drm.playReady)
        assertFalse(capabilities.drm.fairPlay)
        assertTrue(capabilities.drm.clearKeyLocalKeys)
        assertTrue(capabilities.drm.clearKeyLicenseUrl)
        assertTrue(capabilities.drm.clearKeyInHls)
    }

    @Test
    fun drmGateAcceptsAndroidSchemesAndRejectsFairPlayAndUnknown() {
        val drm = ExoPlayerTavroPlayer.CAPABILITIES.drm
        assertTrue(
            PlayerDrmSupport.evaluate(
                drm,
                PlayerDrm(DrmScheme.WIDEVINE, licenseUrl = "https://example.invalid/license"),
                PlayerContainer.DASH,
            ) is DrmSupportDecision.Supported
        )
        assertTrue(
            PlayerDrmSupport.evaluate(
                drm,
                PlayerDrm(DrmScheme.CLEARKEY, clearKeys = mapOf("aa" to "bb")),
                PlayerContainer.HLS,
            ) is DrmSupportDecision.Supported
        )
        val fairPlay = PlayerDrmSupport.evaluate(
            drm,
            PlayerDrm(DrmScheme.FAIRPLAY, licenseUrl = "https://example.invalid/license"),
            PlayerContainer.HLS,
        )
        assertTrue(fairPlay is DrmSupportDecision.Unsupported)
        assertEquals(
            PlayerErrorKind.DRM_UNSUPPORTED,
            (fairPlay as DrmSupportDecision.Unsupported).error.kind,
        )
        assertTrue(
            PlayerDrmSupport.evaluate(
                drm,
                PlayerDrm(DrmScheme.UNKNOWN, rawScheme = "mystery"),
                PlayerContainer.AUTO,
            ) is DrmSupportDecision.Unsupported
        )
    }
}
