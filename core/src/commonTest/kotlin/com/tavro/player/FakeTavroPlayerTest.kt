package com.tavro.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Contract tests for the fake, written the way hero/details/player UI logic
 * will use the real engines: load, observe state/events, issue commands.
 * Also pins the load-handler generation guard (S3b-load): a stale load's
 * outcome must never cut across a newer load.
 */
class FakeTavroPlayerTest {

    private fun collectEvents(player: TavroPlayer): MutableList<PlayerEvent> {
        val events = mutableListOf<PlayerEvent>()
        CoroutineScope(Dispatchers.Unconfined).launch {
            player.events.collect { events += it }
        }
        return events
    }

    @Test
    fun heroTrailerRequestCarriesHeroDefaults() {
        val request = PlaybackRequest.heroTrailer(
            url = "https://example.invalid/video",
            audioUrl = "https://example.invalid/audio",
            previewCapMs = 15_000,
        )
        assertTrue(request.autoPlay)
        assertTrue(request.startMuted)
        // Default hero shape is the Instant variant (zero hero delay).
        assertEquals(BufferingProfile.FAST_START_INSTANT, request.bufferingProfile)
        // A delayed hero still fast-starts, just not on the instant buffer:
        // the shipped surfaces buffer the two differently.
        assertEquals(
            BufferingProfile.FAST_START,
            PlaybackRequest.heroTrailer(
                url = "https://example.invalid/video",
                instantStart = false,
            ).bufferingProfile,
        )
        assertTrue(request.preferRangeChunkedTransfer)
        assertEquals(15_000L, request.previewCapMs)
        assertNull(request.metadata) // a muted preview never claims now-playing
    }

    @Test
    fun heroLoadStartsMutedAndTapTogglesMute() {
        val player = FakeTavroPlayer(mode = PlaybackMode.HERO_DETAILS)
        val outcome = player.load(PlaybackRequest.heroTrailer(url = "https://example.invalid/v"))
        assertIs<PlayerLoadOutcome.Accepted>(outcome)
        assertTrue(player.state.value.muted)
        assertTrue(player.state.value.playWhenReady)

        player.toggleMuted() // tap anywhere on the hero
        assertFalse(player.state.value.muted)
        player.toggleMuted()
        assertTrue(player.state.value.muted)
    }

    @Test
    fun firstFrameAndEndedAreStateAndEvents() {
        val player = FakeTavroPlayer(mode = PlaybackMode.HERO_HOME)
        val events = collectEvents(player)
        player.load(PlaybackRequest.heroTrailer(url = "https://example.invalid/v"))
        player.simulateReady(durationMs = 30_000)
        player.simulateFirstFrame()
        player.simulateFirstFrame() // duplicate must not re-fire
        assertTrue(player.state.value.firstFrameRendered)

        player.advancePlaybackTime(30_000)
        assertEquals(PlaybackPhase.ENDED, player.state.value.phase)
        assertEquals(
            listOf(PlayerEvent.FirstFrameRendered, PlayerEvent.Ended),
            events,
        )
    }

    @Test
    fun previewCapPausesAndReportsOnce() {
        val player = FakeTavroPlayer(mode = PlaybackMode.HERO_HOME)
        val events = collectEvents(player)
        player.load(
            PlaybackRequest.heroTrailer(url = "https://example.invalid/v", previewCapMs = 15_000),
        )
        player.simulateReady(durationMs = 120_000)
        player.advancePlaybackTime(20_000)
        assertEquals(15_000L, player.state.value.positionMs)
        assertEquals(PlaybackPhase.PAUSED, player.state.value.phase)
        assertEquals(listOf<PlayerEvent>(PlayerEvent.PreviewCapReached), events)
    }

    @Test
    fun unsupportedDrmRejectsSynchronouslyForFailover() {
        val iosLikeCapabilities = FakeTavroPlayer.DEFAULT_CAPABILITIES.copy(
            drm = DrmCapabilities(
                widevine = false,
                playReady = false,
                fairPlay = false,
                clearKeyLocalKeys = true,
                clearKeyLicenseUrl = false,
                clearKeyInHls = false,
            ),
        )
        val player = FakeTavroPlayer(capabilities = iosLikeCapabilities)
        val outcome = player.load(
            PlaybackRequest(
                url = "https://example.invalid/manifest.mpd",
                container = PlayerContainer.DASH,
                drm = PlayerDrm(
                    scheme = DrmScheme.WIDEVINE,
                    licenseUrl = "https://example.invalid/license",
                ),
            ),
        )
        val rejected = assertIs<PlayerLoadOutcome.Rejected>(outcome)
        assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, rejected.error.kind)
        assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, rejected.error.suggestedAction)
        assertEquals(PlaybackPhase.ERROR, player.state.value.phase)

        // The failover load (next server, no DRM) is accepted on the same instance.
        assertIs<PlayerLoadOutcome.Accepted>(
            player.load(PlaybackRequest(url = "https://example.invalid/plain.m3u8")),
        )
        assertNull(player.state.value.error)
    }

    @Test
    fun positionOnlyAdvancesWhilePlayingAndScalesWithSpeed() {
        val player = FakeTavroPlayer()
        player.load(PlaybackRequest(url = "https://example.invalid/v", startPositionMs = 5_000))
        player.simulateReady(durationMs = 60_000)
        player.setSpeed(2.0f)
        player.advancePlaybackTime(1_000)
        assertEquals(7_000L, player.state.value.positionMs)

        player.pause()
        player.advancePlaybackTime(10_000)
        assertEquals(7_000L, player.state.value.positionMs)
    }

    @Test
    fun seekAndSpeedAreClamped() {
        val player = FakeTavroPlayer()
        player.load(PlaybackRequest(url = "https://example.invalid/v"))
        player.simulateReady(durationMs = 60_000)
        player.seekTo(-5_000)
        assertEquals(0L, player.state.value.positionMs)
        player.seekBy(10_000)
        assertEquals(10_000L, player.state.value.positionMs)
        player.seekTo(999_000)
        assertEquals(60_000L, player.state.value.positionMs)

        player.setSpeed(10f)
        assertEquals(FakeTavroPlayer.MAX_SPEED, player.state.value.speed)
        player.setSpeed(0f)
        assertEquals(FakeTavroPlayer.MIN_SPEED, player.state.value.speed)
    }

    @Test
    fun tracksQualityAndSubtitleSelectionReflectInState() {
        val player = FakeTavroPlayer()
        player.load(PlaybackRequest(url = "https://example.invalid/v"))
        player.simulateReady(durationMs = 60_000)
        player.simulateTracks(
            audioTracks = listOf(
                PlayerAudioTrack(id = "a-en", label = "English", language = "en", isSelected = true),
                PlayerAudioTrack(id = "a-hi", label = "Hindi", language = "hi"),
            ),
            qualities = listOf(
                PlayerVideoQuality(id = PlayerVideoQuality.AUTO_ID, label = "Auto", isAuto = true, isSelected = true),
                PlayerVideoQuality(id = "q720", label = "720p", height = 720),
            ),
        )
        player.selectAudioTrack("a-hi")
        assertEquals("a-hi", player.state.value.audioTracks.single { it.isSelected }.id)

        player.selectQuality("q720")
        assertEquals("q720", player.state.value.qualities.single { it.isSelected }.id)

        player.addExternalSubtitle(
            ExternalSubtitle(id = "sub-1", url = "https://example.invalid/en.srt", language = "en", format = "srt"),
        )
        assertEquals("sub-1", player.state.value.selectedSubtitleId)
        player.selectSubtitleTrack(null) // subtitles off
        assertNull(player.state.value.selectedSubtitleId)
        assertTrue(player.state.value.subtitleTracks.none { it.isSelected })
    }

    @Test
    fun capabilityGatedCommandsAreNoOpsWhenUnsupported() {
        val player = FakeTavroPlayer(
            capabilities = FakeTavroPlayer.DEFAULT_CAPABILITIES.copy(
                pictureInPicture = false,
                dialogueBoost = false,
            ),
        )
        player.load(PlaybackRequest(url = "https://example.invalid/v"))
        assertFalse(player.requestPictureInPicture())
        player.setDialogueBoost(DialogueBoostLevel.HIGH)
        assertEquals(DialogueBoostLevel.OFF, player.dialogueBoostLevel)
    }

    @Test
    fun pictureInPictureReportsStateAndEvent() {
        val player = FakeTavroPlayer()
        val events = collectEvents(player)
        player.load(PlaybackRequest(url = "https://example.invalid/v"))
        assertTrue(player.requestPictureInPicture())
        assertTrue(player.state.value.isInPictureInPicture)
        assertEquals(listOf<PlayerEvent>(PlayerEvent.PictureInPictureChanged(true)), events)
    }

    @Test
    fun stopResetsAndReleaseIsTerminalAndIdempotent() {
        val player = FakeTavroPlayer(mode = PlaybackMode.AMBIENT)
        player.load(PlaybackRequest.heroTrailer(url = "https://example.invalid/v"))
        player.simulateReady(durationMs = 30_000)
        player.stop()
        assertEquals(PlaybackPhase.IDLE, player.state.value.phase)

        // Reusable after stop (hero owner handoff).
        assertIs<PlayerLoadOutcome.Accepted>(
            player.load(PlaybackRequest.heroTrailer(url = "https://example.invalid/v2")),
        )

        player.release()
        player.release() // idempotent
        assertTrue(player.isReleased)
        assertIs<PlayerLoadOutcome.Rejected>(
            player.load(PlaybackRequest(url = "https://example.invalid/v3")),
        )
        player.play() // no-op, must not throw or change state
        assertEquals(PlaybackPhase.IDLE, player.state.value.phase)
    }

    @Test
    fun errorKindsMapToFailoverAdvice() {
        assertEquals(
            PlayerErrorAction.TRY_NEXT_SOURCE,
            PlayerError(PlayerErrorKind.CODEC_UNSUPPORTED, "x").suggestedAction,
        )
        assertEquals(
            PlayerErrorAction.RETRY_SAME_SOURCE,
            PlayerError(PlayerErrorKind.NETWORK, "x").suggestedAction,
        )
        assertEquals(
            PlayerErrorAction.SHOW_MESSAGE,
            PlayerError(PlayerErrorKind.UNKNOWN, "x").suggestedAction,
        )
    }

    @Test
    fun loadGuardNewerLoadSupersedesOlderTicket() {
        val guard = PlayerLoadGenerationGuard()
        assertEquals(0L, guard.generation)
        assertFalse(guard.isCurrent(0L)) // generation 0 never exists
        val first = guard.begin()
        assertTrue(first.isCurrent)
        val second = guard.begin()
        assertTrue(second.generation > first.generation)
        assertFalse(first.isCurrent)
        assertTrue(second.isCurrent)
        // The stale outcome is discarded, the current one published.
        assertNull(guard.outcomeIfCurrent(first, PlayerLoadOutcome.Accepted))
        assertEquals(
            PlayerLoadOutcome.Accepted,
            guard.outcomeIfCurrent(second, PlayerLoadOutcome.Accepted),
        )
    }

    @Test
    fun loadGuardInvalidateSupersedesCurrentTicket() {
        // Stop/release: no new load begins, yet the in-flight outcome
        // must not publish over the torn-down player.
        val guard = PlayerLoadGenerationGuard()
        val ticket = guard.begin()
        guard.invalidate()
        assertFalse(ticket.isCurrent)
        assertNull(guard.outcomeIfCurrent(ticket, PlayerLoadOutcome.Accepted))
        // A load begun after invalidation is current again.
        assertTrue(guard.begin().isCurrent)
    }

    @Test
    fun loadHandlerReceivesTicketAndCommonOutcome() {
        // The handler seam itself: common request in, ticket for the
        // generation check, common outcome out — no platform types.
        val guard = PlayerLoadGenerationGuard()
        var seenGeneration = -1L
        val handler = object : PlayerLoadHandler {
            override fun load(
                request: PlaybackRequest,
                ticket: PlayerLoadTicket,
            ): PlayerLoadOutcome {
                seenGeneration = ticket.generation
                return if (ticket.isCurrent) {
                    PlayerLoadOutcome.Accepted
                } else {
                    PlayerLoadOutcome.Rejected(
                        PlayerError(PlayerErrorKind.UNKNOWN, "stale"),
                    )
                }
            }
        }
        val ticket = guard.begin()
        val outcome = handler.load(
            PlaybackRequest(url = "https://example.invalid/v"),
            ticket,
        )
        assertEquals(ticket.generation, seenGeneration)
        assertIs<PlayerLoadOutcome.Accepted>(outcome)
    }
}
