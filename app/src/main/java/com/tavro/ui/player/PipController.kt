package com.tavro.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Global Picture-in-Picture coordinator between Android Activity lifecycle
 * and Jetpack Compose Player UI.
 */
object PipController {
    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private val _isPipSupported = MutableStateFlow(true)
    val isPipSupported: StateFlow<Boolean> = _isPipSupported.asStateFlow()

    var onTogglePlayPause: (() -> Unit)? = null
    var onSeekRelative: ((Long) -> Unit)? = null
    var onPipDismissed: (() -> Unit)? = null
    var seekIntervalMs: Long = 10000L
    var isPlaying: () -> Boolean = { false }
    // Activity-owned request seam: returns the activity's honest
    // enterPictureInPictureMode result, never an invented success.
    var onRequestPip: (() -> Boolean)? = null

    fun isInPipMode(): Boolean = _isInPipMode.value

    fun setInPipMode(inPip: Boolean) {
        _isInPipMode.value = inPip
    }

    fun setPipSupported(supported: Boolean) {
        _isPipSupported.value = supported
    }

    /** False when no activity callback is registered. */
    fun requestPip(): Boolean = onRequestPip?.invoke() ?: false

    /**
     * Player-screen callbacks only. The activity's request callback is
     * deliberately not cleared here: the screen effect re-runs on every
     * play/pause toggle, and clearing it there left the PiP button
     * dependent on direct-activity fallbacks until the next resume.
     * Auto-enter stays safe after dispose because [isPlaying] resets
     * to false. The activity clears its own callback on destroy via
     * [clearCallbacks].
     */
    fun clearPlayerCallbacks() {
        onTogglePlayPause = null
        onSeekRelative = null
        onPipDismissed = null
        seekIntervalMs = 10000L
        isPlaying = { false }
    }

    fun clearCallbacks() {
        clearPlayerCallbacks()
        onRequestPip = null
    }
}
