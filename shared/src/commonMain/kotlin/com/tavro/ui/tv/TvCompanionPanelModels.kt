// Expert CL round22 (sascio): TvCompanion panel presence/state seam.
// Identity/secret bind NAHI: no device id/host/port, PIN, pairing token,
// stream URL, profile or debrid key crosses this seam. Display labels are
// caller-resolved strings the panel renders but never parses or acts on;
// selection is by list index and every action is a caller callback, so the
// caller keeps the manager, credentials and payload construction.
package com.tavro.ui.tv

import com.tavro.data.tv.TvConnectionState

/** Caller-resolved display presence for one TV (discovered/saved/connected). */
data class TvDevicePresence(
    val displayName: String,
    /** Full detail line as shown, e.g. caller-formatted endpoint + state. */
    val detailLabel: String = "",
    val isPaired: Boolean = false
)

/** Playback state presence only; no media id or stream data. */
data class TvNowPlayingPresence(
    val isPlaying: Boolean = false,
    val title: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeInputFocused: Boolean = false,
    val currentInputHint: String? = null
)

/** Pending handoff presence only; caller rebuilds the real payload. */
data class TvHandoffPresence(
    val title: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val positionMs: Long = 0L
)

/** Selectable episode presence; resume position is caller-resolved state. */
data class TvEpisodePresence(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String? = null,
    val resumePositionMs: Long = 0L
)

enum class TvCompanionView { PAIRING, REMOTE }

object TvCompanionPanelPolicy {
    /**
     * Original panel rule: streamlined remote stays visible while connected,
     * or while auto-reconnecting to a saved TV, unless switching TVs.
     */
    fun view(
        connectionState: TvConnectionState,
        hasConnectedTv: Boolean,
        hasSavedTv: Boolean,
        showSwitchTvPairing: Boolean
    ): TvCompanionView = when {
        showSwitchTvPairing -> TvCompanionView.PAIRING
        connectionState == TvConnectionState.CONNECTED && hasConnectedTv -> TvCompanionView.REMOTE
        connectionState == TvConnectionState.RECONNECTING && hasSavedTv -> TvCompanionView.REMOTE
        else -> TvCompanionView.PAIRING
    }

    fun showPinCard(hasSelection: Boolean, showManualEntry: Boolean): Boolean =
        hasSelection || showManualEntry

    /**
     * [pairReady] is caller-resolved presence (target + complete PIN held
     * caller-side); the panel never sees the PIN or target itself.
     */
    fun canPair(pairReady: Boolean, isConnecting: Boolean): Boolean =
        pairReady && !isConnecting

    fun showResume(positionMs: Long): Boolean = positionMs > 5_000L
}
