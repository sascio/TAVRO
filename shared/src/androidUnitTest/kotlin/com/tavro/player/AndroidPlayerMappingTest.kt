package com.tavro.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlin.test.Test
import kotlin.test.assertEquals

// Android player slice 1 (sascio). Compile/device UNVERIFIED — staging draft.
// Pure mapping tests only: no ExoPlayer instance (no Robolectric in :shared).
// Needs androidUnitTest source set + kotlin("test") dep in shared/build.gradle.kts.

class AndroidPlayerMappingTest {

    @Test
    fun phaseMapping() {
        assertEquals(
            PlaybackPhase.IDLE,
            phaseOf(Player.STATE_IDLE, false, false, hasError = false, hasSource = false),
        )
        assertEquals(
            PlaybackPhase.LOADING,
            phaseOf(Player.STATE_IDLE, false, true, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.BUFFERING,
            phaseOf(Player.STATE_BUFFERING, false, true, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.PAUSED,
            phaseOf(Player.STATE_BUFFERING, false, false, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.PLAYING,
            phaseOf(Player.STATE_READY, true, true, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.PAUSED,
            phaseOf(Player.STATE_READY, false, false, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.ENDED,
            phaseOf(Player.STATE_ENDED, false, true, hasError = false, hasSource = true),
        )
        assertEquals(
            PlaybackPhase.ERROR,
            phaseOf(Player.STATE_READY, true, true, hasError = true, hasSource = true),
        )
    }

    @Test
    fun errorMapping() {
        assertEquals(
            PlayerErrorKind.NETWORK,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, "x", null,
            ).kind,
        )
        assertEquals(
            PlayerErrorKind.HTTP,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, "x", null,
            ).kind,
        )
        assertEquals(
            403,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, "x", null, 403,
            ).httpStatusCode,
        )
        assertEquals(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED, "x", null,
            ).kind,
        )
        assertEquals(
            PlayerErrorKind.DECODER_FAILED,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, "x", null,
            ).kind,
        )
        assertEquals(
            PlayerErrorKind.DRM_UNSUPPORTED,
            mapPlaybackError(
                PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED, "x", null,
            ).kind,
        )
        assertEquals(
            PlayerErrorKind.UNKNOWN,
            mapPlaybackError(PlaybackException.ERROR_CODE_UNSPECIFIED, "x", null).kind,
        )
    }
}
