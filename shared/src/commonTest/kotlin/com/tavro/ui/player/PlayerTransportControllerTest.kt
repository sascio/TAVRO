// Expert AC round7 (sascio): K5 transport controller guard tests against
// the landed FakeTavroPlayer/NoOpTavroPlayer. kotlin-test only.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.player.DialogueBoostLevel
import com.tavro.player.FakeTavroPlayer
import com.tavro.player.NoOpTavroPlayer
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerAspectRatioMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerTransportControllerTest {

    private fun loadedController(): Pair<FakeTavroPlayer, PlayerTransportController> {
        val player = FakeTavroPlayer()
        player.load(PlaybackRequest(url = "https://example.invalid/movie.mkv"))
        player.simulateReady(durationMs = 120_000L)
        val controller = PlayerTransportController(player)
        controller.syncFromEngine()
        return player to controller
    }

    @Test
    fun syncAndTogglePlayPause() {
        val (player, controller) = loadedController()
        assertTrue(controller.uiState.value.isPlaying)
        assertEquals(120_000L, controller.uiState.value.durationMs)
        controller.togglePlayPause()
        assertFalse(controller.uiState.value.isPlaying)
        assertFalse(player.state.value.playWhenReady)
        controller.togglePlayPause()
        assertTrue(controller.uiState.value.isPlaying)
    }

    @Test
    fun seekUsesIntervalAndClampsAtZero() {
        val (_, controller) = loadedController()
        controller.seekForward()
        assertEquals(10_000L, controller.uiState.value.currentPositionMs)
        controller.setSeekIntervalSeconds(30)
        controller.seekForward()
        assertEquals(40_000L, controller.uiState.value.currentPositionMs)
        controller.seekToMs(-5_000L)
        assertEquals(0L, controller.uiState.value.currentPositionMs)
        controller.seekBackward()
        assertEquals(0L, controller.uiState.value.currentPositionMs)
        assertEquals(0L, controller.playbackProgress().currentPositionMs)
    }

    @Test
    fun speedClampsAndHoldFor2xRestores() {
        val (player, controller) = loadedController()
        controller.setPlaybackSpeed(9.0f)
        assertEquals(3.0f, controller.uiState.value.playbackSpeed)
        controller.setPlaybackSpeed(1.25f)
        controller.beginFastForward2x()
        assertTrue(controller.uiState.value.isFastForwarding2x)
        assertEquals(2.0f, player.state.value.speed)
        controller.beginFastForward2x() // idempotent, restore point kept
        controller.endFastForward2x()
        assertFalse(controller.uiState.value.isFastForwarding2x)
        assertEquals(1.25f, controller.uiState.value.playbackSpeed)
        assertEquals(1.25f, player.state.value.speed)
    }

    @Test
    fun aspectCycleMapsToEngineMode() {
        val (player, controller) = loadedController()
        assertEquals(AspectRatioMode.FIT, controller.uiState.value.aspectRatioMode)
        controller.cycleAspectRatioMode()
        assertEquals(AspectRatioMode.ZOOM, controller.uiState.value.aspectRatioMode)
        assertEquals(PlayerAspectRatioMode.ZOOM, player.state.value.aspectRatioMode)
        controller.setAspectRatioMode(AspectRatioMode.FIXED_16_9)
        assertEquals(PlayerAspectRatioMode.FIXED_16_9, player.state.value.aspectRatioMode)
    }

    @Test
    fun capabilityGatesLeaveUiUnchangedWhenUnsupported() {
        val controller = PlayerTransportController(NoOpTavroPlayer())
        assertFalse(controller.setDialogueBoostLevel(DialogueBoostLevel.HIGH))
        assertEquals(DialogueBoostLevel.OFF, controller.uiState.value.dialogueBoostLevel)
        assertFalse(controller.setNightModeDrcEnabled(true))
        assertFalse(controller.uiState.value.isNightModeDrcEnabled)

        val (player, capable) = loadedController()
        assertTrue(capable.setDialogueBoostLevel(DialogueBoostLevel.MEDIUM))
        assertEquals(DialogueBoostLevel.MEDIUM, player.dialogueBoostLevel)
        assertTrue(capable.setNightModeDrcEnabled(true))
        assertTrue(player.nightModeDrcEnabled)
    }

    @Test
    fun subtitleOffsetAndLockVisibility() {
        val (player, controller) = loadedController()
        controller.adjustSubtitleOffsetMs(250L)
        controller.adjustSubtitleOffsetMs(-50L)
        assertEquals(200L, controller.uiState.value.subtitleOffsetMs)
        assertEquals(200L, player.state.value.subtitleDelayMs)

        controller.setScreenLocked(true)
        assertFalse(controller.uiState.value.controlsVisible)
        controller.setControlsVisible(true) // locked: stays hidden
        assertFalse(controller.uiState.value.controlsVisible)
        controller.setScreenLocked(false)
        controller.toggleControls()
        assertTrue(controller.uiState.value.controlsVisible)
    }

    @Test
    fun sleepTimerCountdownExpiryPausesOnce() {
        val (_, controller) = loadedController()
        controller.selectSleepTimer(SleepTimerOption.MIN_15)
        assertEquals(900, controller.uiState.value.sleepTimerRemainingSeconds)
        assertFalse(controller.tickSleepTimer(60))
        assertEquals(840, controller.uiState.value.sleepTimerRemainingSeconds)
        assertTrue(controller.tickSleepTimer(840))
        assertEquals(SleepTimerOption.OFF, controller.uiState.value.selectedSleepTimer)
        assertNull(controller.uiState.value.sleepTimerRemainingSeconds)
        assertFalse(controller.uiState.value.isPlaying)
        assertFalse(controller.tickSleepTimer(60))
    }

    @Test
    fun endOfEpisodeSleepTimerConsumesEnded() {
        val (_, controller) = loadedController()
        assertFalse(controller.onPlaybackEnded())
        controller.selectSleepTimer(SleepTimerOption.END_OF_EPISODE)
        assertNull(controller.uiState.value.sleepTimerRemainingSeconds)
        assertFalse(controller.tickSleepTimer(600))
        assertTrue(controller.onPlaybackEnded())
        assertEquals(SleepTimerOption.OFF, controller.uiState.value.selectedSleepTimer)
        assertFalse(controller.onPlaybackEnded())
    }
}
