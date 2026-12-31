// Expert AC round7 (sascio): K4/K5 next slice — common transport/state
// controller, the first K5 core piece on top of K1 PlayerUiModels, K2
// PlayerUiState and K3 PlayerVmHelpers (all landed by head 94a72af).
//
// K4 note: no new port interfaces here. Profile/prefs/library/download/
// services ports already exist as com.tavro.core ProfileApi/PreferencesApi/
// LibraryApi/DownloadApi/ServicesApi; duplicating them as player ports
// would fork the contract. The remaining K4 work (stream-resolution port
// behind Provider/Debrid/JsPlugin/Headless/AniSkip, scrobble port) stays
// held until its landed model types exist — StreamModels/GiftModels,
// entry install, DI S6a, secret migration and draft_* untouched.
//
// Scope is deliberately transport-only (K-plan K5 first half): play/pause,
// seek, speed + hold-for-2x, aspect ratio, dialogue/night capability
// gates, subtitle offset, controls/lock visibility, sleep timer. Engine
// commands go through TavroPlayer only; loadStream/failover/scoring
// orchestration is K6, PlayerScreen shell is K7. No 720p-cap field or
// behaviour invented (resolver-side, sascio decision pending).
// Delegate-free plain class: no Compose, no delegated properties, so the
// import-pruning delegate-operator trap from round5 V cannot occur here.
// Unwired. Compile UNVERIFIED; CI is the gate.
//
// Expert AK round9 (sascio) K7 wiring edit — ONLY delta vs head 4f37eff:
// optional [sharedUiState] constructor param (AG round8 seam note). When
// PlayerScreenController passes its single MutableStateFlow, transport and
// PlayerLoadController write the SAME PlayerUiState; null keeps the exact
// AC behaviour (own flow from initialState), so existing callers/tests are
// source-compatible. No other line changed.
package com.tavro.ui.player

import com.tavro.player.DialogueBoostLevel
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlayerAspectRatioMode
import com.tavro.player.TavroPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PlayerTransportController(
    private val player: TavroPlayer,
    initialState: PlayerUiState = PlayerUiState(),
    sharedUiState: MutableStateFlow<PlayerUiState>? = null,
) {
    private val _uiState = sharedUiState ?: MutableStateFlow(initialState)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var speedBeforeFastForward: Float? = null

    /** Pull engine-owned facts into [uiState]; UI-owned fields untouched. */
    fun syncFromEngine() {
        val engine = player.state.value
        _uiState.update { current ->
            current.copy(
                isLoading = engine.phase == PlaybackPhase.LOADING,
                isBuffering = engine.isBuffering,
                isPlaying = engine.isPlaying,
                currentPositionMs = engine.positionMs,
                durationMs = engine.durationMs ?: 0L,
                bufferedPositionMs = engine.bufferedPositionMs,
                isLiveStream = engine.isLive,
                errorMessage = engine.error?.message ?: current.errorMessage,
            )
        }
    }

    fun playbackProgress(): PlaybackProgressState {
        val s = _uiState.value
        return PlaybackProgressState(
            currentPositionMs = s.currentPositionMs,
            bufferedPositionMs = s.bufferedPositionMs,
            durationMs = s.durationMs,
        )
    }

    fun play() {
        player.play()
        syncFromEngine()
    }

    fun pause() {
        player.pause()
        syncFromEngine()
    }

    fun togglePlayPause() {
        val engine = player.state.value
        if (engine.isPlaying || engine.playWhenReady) pause() else play()
    }

    fun seekToMs(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        syncFromEngine()
    }

    fun seekForward() = seekBySeconds(_uiState.value.seekIntervalSeconds)

    fun seekBackward() = seekBySeconds(-_uiState.value.seekIntervalSeconds)

    fun seekBySeconds(seconds: Int) {
        player.seekBy(seconds.toLong() * 1_000L)
        syncFromEngine()
    }

    fun setSeekIntervalSeconds(seconds: Int) {
        _uiState.update { it.copy(seekIntervalSeconds = seconds.coerceAtLeast(1)) }
    }

    /** Speed clamped to the TavroPlayer contract range (0.25x-3x). */
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        speedBeforeFastForward = null
        player.setSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped, isFastForwarding2x = false) }
    }

    fun beginFastForward2x() {
        if (_uiState.value.isFastForwarding2x) return
        speedBeforeFastForward = _uiState.value.playbackSpeed
        player.setSpeed(FAST_FORWARD_SPEED)
        _uiState.update { it.copy(playbackSpeed = FAST_FORWARD_SPEED, isFastForwarding2x = true) }
    }

    fun endFastForward2x() {
        if (!_uiState.value.isFastForwarding2x) return
        val restore = (speedBeforeFastForward ?: 1.0f).coerceIn(MIN_SPEED, MAX_SPEED)
        speedBeforeFastForward = null
        player.setSpeed(restore)
        _uiState.update { it.copy(playbackSpeed = restore, isFastForwarding2x = false) }
    }

    fun setAspectRatioMode(mode: AspectRatioMode) {
        player.setAspectRatioMode(mode.toEngineMode())
        _uiState.update { it.copy(aspectRatioMode = mode) }
    }

    fun cycleAspectRatioMode() {
        val entries = AspectRatioMode.entries
        val next = entries[(entries.indexOf(_uiState.value.aspectRatioMode) + 1) % entries.size]
        setAspectRatioMode(next)
    }

    /** Returns false (UI state unchanged) when the engine cannot do it. */
    fun setDialogueBoostLevel(level: DialogueBoostLevel): Boolean {
        if (!player.capabilities.dialogueBoost) return false
        player.setDialogueBoost(level)
        _uiState.update { it.copy(dialogueBoostLevel = level) }
        return true
    }

    /** Returns false (UI state unchanged) when the engine cannot do it. */
    fun setNightModeDrcEnabled(enabled: Boolean): Boolean {
        if (!player.capabilities.nightModeDrc) return false
        player.setNightModeDrc(enabled)
        _uiState.update { it.copy(isNightModeDrcEnabled = enabled) }
        return true
    }

    fun setSubtitleOffsetMs(offsetMs: Long) {
        player.setSubtitleDelayMs(offsetMs)
        _uiState.update { it.copy(subtitleOffsetMs = offsetMs) }
    }

    fun adjustSubtitleOffsetMs(deltaMs: Long) =
        setSubtitleOffsetMs(_uiState.value.subtitleOffsetMs + deltaMs)

    fun setControlsVisible(visible: Boolean) {
        _uiState.update {
            it.copy(controlsVisible = visible && !it.isScreenLocked)
        }
    }

    fun toggleControls() = setControlsVisible(!_uiState.value.controlsVisible)

    fun setScreenLocked(locked: Boolean) {
        _uiState.update {
            it.copy(
                isScreenLocked = locked,
                controlsVisible = if (locked) false else it.controlsVisible,
            )
        }
    }

    fun selectSleepTimer(option: SleepTimerOption) {
        _uiState.update {
            it.copy(
                selectedSleepTimer = option,
                sleepTimerRemainingSeconds =
                    if (option.minutes > 0) option.minutes * 60 else null,
            )
        }
    }

    /**
     * Advance a timed sleep timer. Returns true exactly once, when it
     * expires and playback is paused. END_OF_EPISODE has no countdown;
     * [onPlaybackEnded] consumes it instead.
     */
    fun tickSleepTimer(elapsedSeconds: Int = 1): Boolean {
        val remaining = _uiState.value.sleepTimerRemainingSeconds ?: return false
        val next = remaining - elapsedSeconds.coerceAtLeast(0)
        if (next > 0) {
            _uiState.update { it.copy(sleepTimerRemainingSeconds = next) }
            return false
        }
        _uiState.update {
            it.copy(
                selectedSleepTimer = SleepTimerOption.OFF,
                sleepTimerRemainingSeconds = null,
            )
        }
        pause()
        return true
    }

    /** Returns true when an END_OF_EPISODE sleep timer consumed the end. */
    fun onPlaybackEnded(): Boolean {
        if (_uiState.value.selectedSleepTimer != SleepTimerOption.END_OF_EPISODE) return false
        _uiState.update {
            it.copy(
                selectedSleepTimer = SleepTimerOption.OFF,
                sleepTimerRemainingSeconds = null,
                isPlaying = false,
            )
        }
        return true
    }

    private fun AspectRatioMode.toEngineMode(): PlayerAspectRatioMode = when (this) {
        AspectRatioMode.FIT -> PlayerAspectRatioMode.FIT
        AspectRatioMode.ZOOM -> PlayerAspectRatioMode.ZOOM
        AspectRatioMode.FIXED_16_9 -> PlayerAspectRatioMode.FIXED_16_9
        AspectRatioMode.STRETCH -> PlayerAspectRatioMode.STRETCH
    }

    companion object {
        const val MIN_SPEED: Float = 0.25f
        const val MAX_SPEED: Float = 3.0f
        const val FAST_FORWARD_SPEED: Float = 2.0f
    }
}
