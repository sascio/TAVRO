// Expert DE round27 (sascio): VM binds guard tests — engine
// derivation (tracks/qualities/server-switch merge, episode nav)
// aur derived-vs-port bind split app-verbatim pins ke saath.
// FakeTavroPlayer + recording policy, kotlin-test only.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.EpisodeItem
import com.tavro.data.tv.TvConnectionState
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.FakeTavroPlayer
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlayerAspectRatioMode
import com.tavro.player.PlayerAudioTrack
import com.tavro.player.PlayerState
import com.tavro.player.PlayerSubtitleTrack
import com.tavro.player.PlayerVideoQuality
import com.tavro.ui.player.subtitles.CaptionBackgroundStyle
import com.tavro.ui.player.subtitles.CaptionEdgeStyle
import org.jetbrains.compose.resources.DrawableResource
import tavro.generated.resources.Res
import tavro.generated.resources.ic_quality_fhd
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerVmBindsTest {

    private class RecordingPolicy : PlayerVmPolicyPort {
        val calls = mutableListOf<String>()
        override fun playPreviousEpisode() { calls += "prev" }
        override fun playNextEpisode() { calls += "next" }
        override fun playUpNextNow() { calls += "upNextNow" }
        override fun cancelUpNext() { calls += "cancelUpNext" }
        override fun skipIntro() { calls += "skipIntro" }
        override fun skipOutro() { calls += "skipOutro" }
        override fun dismissSkip() { calls += "dismissSkip" }
        override fun selectEpisode(episode: EpisodeItem) {
            calls += "episode:${episode.episodeNumber}"
        }
        override fun onSeasonSelected(season: Int) { calls += "season:$season" }
        override fun onExit() { calls += "exit" }
        override fun selectServer(server: ServerSourceOption) {
            calls += "server:${server.id}"
        }
        override fun selectQuality(quality: VideoQualityOption) {
            calls += "quality:${quality.id}"
        }
        override fun resolveQualityTitle(
            quality: VideoQualityOption,
        ): Pair<DrawableResource, String> =
            Res.drawable.ic_quality_fhd to quality.label
        override fun setVideoDecoderMode(mode: VideoDecoderMode) {
            calls += "videoDecoder:$mode"
        }
        override fun setAudioDecoderMode(mode: AudioDecoderMode) {
            calls += "audioDecoder:$mode"
        }
        override fun searchExternalSubtitles() { calls += "searchSubs" }
        override fun selectExternalSubtitle(subtitle: SubtitleOption) {
            calls += "externalSub:${subtitle.id}"
        }
        override fun onSubtitleSelected(subtitle: SubtitleOption) {
            calls += "subSelected:${subtitle.id}"
        }
        override fun onAudioTrackSelected(track: AudioTrackOption) {
            calls += "audioSelected:${track.id}"
        }
        override fun resetAutoHideTimer() { calls += "resetTimer" }
        override fun cancelAutoHideTimer() { calls += "cancelTimer" }
        override fun onSourcesPanelOpened() { calls += "sourcesProbe" }
        override fun onScrubProgress(positionMs: Long) {
            calls += "scrubProgress:$positionMs"
        }
        override fun onSeekRelative(deltaMs: Long, targetMs: Long) {
            calls += "seekRel:$deltaMs->$targetMs"
        }
        override fun onSeekTo(targetMs: Long) { calls += "seekTo:$targetMs" }
        override fun onRestartFromBeginning() { calls += "restart" }
        override fun onAspectRatioSelected(mode: AspectRatioMode) {
            calls += "aspect:$mode"
        }
        override fun onSeekIntervalSelected(seconds: Int) {
            calls += "seekInterval:$seconds"
        }
        override fun onSmartFailoverToggled(enabled: Boolean) {
            calls += "failover:$enabled"
        }
        override fun onSleepTimerSelected(option: SleepTimerOption) {
            calls += "sleep:$option"
        }
        override fun onDialogueBoostChanged(level: DialogueBoostLevel) {
            calls += "boost:$level"
        }
        override fun onNightModeDrcChanged(enabled: Boolean) {
            calls += "night:$enabled"
        }
        override fun onCaptionStyleChanged() { calls += "captionPersist" }
        override fun onShowUnlockButton() { calls += "showUnlock" }
        override fun onUnlocked() { calls += "unlocked" }
    }

    private fun sheetsBundle(): PlayerSheetsBundle = PlayerSheetsBundle(
        castState = CastPickerState(
            isScanning = false,
            discoveredDevices = emptyList(),
            activeDevice = null,
            scanError = null,
            tvConnectionState = TvConnectionState.DISCONNECTED,
            connectedTv = null,
            savedTv = null,
            discoveredTvs = emptyList(),
            isDiscoveringTvs = false,
        ),
        castActions = CastPickerActions(
            onRefreshDiscovery = {},
            onDisconnectDlna = {},
            onPlayOnTv = { Result.success(Unit) },
            onDisconnectTv = {},
            externalPlayers = emptyList(),
            onLaunchExternalPlayer = { false },
            onCastToDlna = { _, _, _ -> Result.success(Unit) },
            onCopyStreamLink = {},
        ),
        sourcesSeams = PlayerSourcesSeams(
            matchesStreamCategory = { _, _ -> true },
            badgeSeams = PlayerSheetsBadgeSeams(),
        ),
    )

    private fun setup(
        initial: PlayerUiState = PlayerUiState(),
    ): Triple<FakeTavroPlayer, PlayerScreenController, RecordingPolicy> {
        val player = FakeTavroPlayer()
        val controller = PlayerScreenController(player, initial)
        return Triple(player, controller, RecordingPolicy())
    }

    private fun binds(
        player: FakeTavroPlayer,
        controller: PlayerScreenController,
        policy: RecordingPolicy,
    ): PlayerVmBindsAssembly = PlayerVmBindsAssembly(
        player = player,
        controller = controller,
        policy = policy,
        sheetsBundle = sheetsBundle(),
    )

    // -- Derivation --

    @Test
    fun emptyEngineTracksKeepBaseDefaults() {
        val base = PlayerUiState(mediaTitle = "Title")
        val derived = playerUiStateFromEngine(base, PlayerState())
        assertEquals(base.availableQualities, derived.availableQualities)
        assertEquals(base.availableSubtitles, derived.availableSubtitles)
        assertEquals(base.availableAudioTracks, derived.availableAudioTracks)
        assertEquals("Title", derived.mediaTitle)
        assertFalse(derived.isLoading)
    }

    @Test
    fun engineTracksQualitiesAndSelectionDerive() {
        val engine = PlayerState(
            phase = PlaybackPhase.PLAYING,
            positionMs = 5_000L,
            durationMs = 60_000L,
            bufferedPositionMs = 20_000L,
            speed = 1.5f,
            aspectRatioMode = PlayerAspectRatioMode.ZOOM,
            subtitleDelayMs = 250L,
            audioTracks = listOf(
                PlayerAudioTrack("a1", "English", "en"),
                PlayerAudioTrack("a2", "Hindi", "hi", isSelected = true),
            ),
            subtitleTracks = listOf(
                PlayerSubtitleTrack("s1", "English", "en", isSelected = true),
            ),
            selectedSubtitleId = "s1",
            qualities = listOf(
                PlayerVideoQuality("auto", "Auto", isAuto = true),
                PlayerVideoQuality(
                    "q1", "1080p", height = 1080, isSelected = true,
                ),
            ),
        )
        val derived = playerUiStateFromEngine(PlayerUiState(), engine)
        assertTrue(derived.isPlaying)
        assertEquals(5_000L, derived.currentPositionMs)
        assertEquals(1.5f, derived.playbackSpeed)
        assertEquals(AspectRatioMode.ZOOM, derived.aspectRatioMode)
        assertEquals(250L, derived.subtitleOffsetMs)
        assertEquals("a2", derived.selectedAudioTrack.id)
        assertTrue(derived.availableAudioTracks[1].isSelected)
        assertEquals("off", derived.availableSubtitles[0].id)
        assertEquals("s1", derived.selectedSubtitle.id)
        assertEquals("q1", derived.selectedQuality.id)
    }

    @Test
    fun serverSwitchQualitiesSurviveDerivationAndSelection() {
        val serverSwitch = VideoQualityOption(
            id = "srv1",
            label = "Server 1080p",
            linkedServerId = "srv1",
            isServerSwitch = true,
        )
        val base = PlayerUiState(
            availableQualities = listOf(serverSwitch),
            selectedQuality = serverSwitch,
        )
        val engine = PlayerState(
            qualities = listOf(
                PlayerVideoQuality("auto", "Auto", isAuto = true),
            ),
        )
        val derived = playerUiStateFromEngine(base, engine)
        assertEquals(
            listOf("auto", "srv1"),
            derived.availableQualities.map { it.id },
        )
        // Engine ne kuch select nahi kiya; server-switch selection bacha.
        assertEquals("srv1", derived.selectedQuality.id)
    }

    @Test
    fun episodeNavDerivesOnlyWithEpisodesAndPosition() {
        fun episode(season: Int, number: Int) = EpisodeItem(
            id = "e$season-$number",
            title = "Ep $number",
            seasonNumber = season,
            episodeNumber = number,
            data = "",
        )
        val base = PlayerUiState(
            seasonNumber = 1,
            episodeNumber = 2,
            availableEpisodes = listOf(
                episode(1, 1), episode(1, 2), episode(1, 3),
            ),
            hasPrevEpisode = false,
            hasNextEpisode = false,
        )
        val derived = playerUiStateFromEngine(base, PlayerState())
        assertTrue(derived.hasPrevEpisode)
        assertTrue(derived.hasNextEpisode)

        val noList = playerUiStateFromEngine(
            base.copy(availableEpisodes = emptyList()),
            PlayerState(),
        )
        assertFalse(noList.hasPrevEpisode)
        assertFalse(noList.hasNextEpisode)
    }

    // -- Derived binds --

    @Test
    fun unlockBindActuallyUnlocksBeforeHook() {
        val (player, controller, policy) = setup(
            PlayerUiState(
                isScreenLocked = true,
                controlsVisible = false,
                activeSidePanel = PlayerSidePanelType.SPEED,
            ),
        )
        binds(player, controller, policy).actions.onUnlocked()
        val state = controller.uiState.value
        assertFalse(state.isScreenLocked)
        assertTrue(state.controlsVisible)
        assertEquals(PlayerSidePanelType.NONE, state.activeSidePanel)
        assertEquals(listOf("resetTimer", "unlocked"), policy.calls)
    }

    @Test
    fun panelAndControlsTransitionsMatchApp() {
        val (player, controller, policy) = setup()
        val assembly = binds(player, controller, policy)

        assembly.actions.openSidePanel(PlayerSidePanelType.SOURCES)
        assertEquals(
            PlayerSidePanelType.SOURCES,
            controller.uiState.value.activeSidePanel,
        )
        assertTrue("sourcesProbe" in policy.calls)

        assembly.actions.setEpisodeSelectorOpen(true)
        assertTrue(controller.uiState.value.isEpisodeSelectorOpen)
        assertEquals(
            PlayerSidePanelType.NONE,
            controller.uiState.value.activeSidePanel,
        )

        assembly.keyActions.hideControls()
        assertFalse(controller.uiState.value.controlsVisible)
        assertFalse(controller.uiState.value.isEpisodeSelectorOpen)
        assertTrue("cancelTimer" in policy.calls)

        // Locked par show/toggle gate hai app me.
        assembly.actions.setScreenLocked(true)
        assembly.keyActions.showControls()
        assertFalse(controller.uiState.value.controlsVisible)
        assembly.gestureActions.onSingleTap()
        assertFalse(controller.uiState.value.controlsVisible)
    }

    @Test
    fun seekAndScrubClampToDuration() {
        val (player, controller, policy) = setup(
            PlayerUiState(currentPositionMs = 55_000L, durationMs = 60_000L),
        )
        val assembly = binds(player, controller, policy)

        assembly.actions.onSeekRelative(10_000L)
        assertEquals(60_000L, controller.uiState.value.currentPositionMs)
        assertTrue("seekRel:10000->60000" in policy.calls)

        assembly.actions.onScrubStart(30_000L)
        assertTrue(controller.uiState.value.isScrubbing)
        assembly.actions.onScrubProgress(31_000L)
        assertEquals(31_000L, controller.uiState.value.scrubPositionMs)
        assembly.actions.onScrubEnd(32_000L)
        assertFalse(controller.uiState.value.isScrubbing)
        assertEquals(32_000L, controller.uiState.value.currentPositionMs)
        assertTrue("seekTo:32000" in policy.calls)
    }

    @Test
    fun hold2xKeepsSpeedStateAndRestoresEngineSpeed() {
        val (player, controller, policy) = setup(
            PlayerUiState(playbackSpeed = 1.25f),
        )
        val assembly = binds(player, controller, policy)

        assembly.gestureActions.onHold2xStart()
        assertTrue(controller.uiState.value.isFastForwarding2x)
        // App: speed state hold ke dauraan nahi badalta.
        assertEquals(1.25f, controller.uiState.value.playbackSpeed)
        assertEquals(2.0f, player.state.value.speed)

        assembly.gestureActions.onHold2xEnd()
        assertFalse(controller.uiState.value.isFastForwarding2x)
        assertEquals(1.25f, player.state.value.speed)
    }

    @Test
    fun aspectCycleOrderAndIndicatorLabels() {
        val (player, controller, policy) = setup()
        val assembly = binds(player, controller, policy)

        assembly.actions.onCycleAspectRatio()
        assertEquals(
            AspectRatioMode.ZOOM,
            controller.uiState.value.aspectRatioMode,
        )
        assertEquals(
            "Fill Screen",
            controller.uiState.value.pinchAspectToast,
        )
        assembly.gestureActions.onPinchBadgeLabel("fit")
        assertEquals(
            "Fit to Screen",
            controller.uiState.value.pinchAspectToast,
        )
        assertTrue("aspect:ZOOM" in policy.calls)
    }

    @Test
    fun captionSettersSyncDerivedFlagsAndPersistHook() {
        val (player, controller, policy) = setup()
        val assembly = binds(player, controller, policy)

        assembly.actions.onCaptionEdgeStyleChange(CaptionEdgeStyle.NONE)
        assertFalse(controller.uiState.value.subtitleOutline)
        assembly.actions.onCaptionBackgroundStyleChange(
            CaptionBackgroundStyle.SOLID_BOX,
        )
        assertTrue(controller.uiState.value.subtitleBackgroundEnabled)
        assembly.actions.onSubtitleSizeChange(99)
        assertEquals(34, controller.uiState.value.subtitleSizeSp)
        assembly.actions.onSubtitleColorChange(" yellow ")
        assertEquals("YELLOW", controller.uiState.value.subtitleColor)
        assertEquals(
            4,
            policy.calls.count { it == "captionPersist" },
        )
    }

    @Test
    fun subtitleSelectRoutesOffEmbeddedAndExternal() {
        val (player, controller, policy) = setup()
        val assembly = binds(player, controller, policy)

        assembly.actions.onSelectSubtitle(SubtitleOption("s1", "English"))
        assertEquals("s1", player.state.value.selectedSubtitleId)

        assembly.actions.onSelectSubtitle(PlayerSubtitleOffOption)
        assertNull(player.state.value.selectedSubtitleId)

        assembly.actions.onSelectSubtitle(
            SubtitleOption("ext1", "External", url = "https://x.invalid/a.srt"),
        )
        assertTrue("externalSub:ext1" in policy.calls)
        assertEquals(
            "ext1",
            controller.uiState.value.selectedSubtitle.id,
        )
    }

    @Test
    fun policyBindsDelegateWithoutStateWrites() {
        val (player, controller, policy) = setup()
        val assembly = binds(player, controller, policy)

        assembly.actions.onNextEpisode()
        assembly.actions.onSkipIntro()
        assembly.actions.onExit()
        assembly.actions.onSelectQuality(
            VideoQualityOption("q1", "1080p"),
        )
        assembly.actions.onSelectVideoDecoderMode(VideoDecoderMode.SOFTWARE)
        assertEquals(
            listOf("next", "skipIntro", "exit", "quality:q1",
                "videoDecoder:SOFTWARE"),
            policy.calls,
        )
    }

    @Test
    fun syncFromEngineWritesDerivationIntoSharedFlow() {
        val (player, controller, policy) = setup(
            PlayerUiState(mediaTitle = "Title"),
        )
        val assembly = binds(player, controller, policy)
        player.simulateReady(durationMs = 90_000L)
        player.simulateTracks(
            audioTracks = listOf(
                PlayerAudioTrack("a1", "English", "en", isSelected = true),
            ),
        )
        assembly.syncFromEngine()
        assertEquals("Title", controller.uiState.value.mediaTitle)
        assertEquals(90_000L, controller.uiState.value.durationMs)
        assertEquals("a1", controller.uiState.value.selectedAudioTrack.id)
    }
}
