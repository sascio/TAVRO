// Expert AG round8 (sascio): K6 load/failover orchestration slice on top of
// K1 PlayerUiModels, K2 PlayerUiState, K3 PlayerVmHelpers and the K5
// PlayerTransportController (all landed by head 973d080). Policy mirrors
// :app PlayerViewModel at 973d080: smart-failover off -> terminal
// UserError.SourceUnavailable; on -> current server joins failedServerIds,
// next non-failed server (UNWATCHABLE sorted last, stable order otherwise)
// loads non-explicitly with a FailoverNotice; no candidate while sources
// are still searching -> loading/waiting state, else terminal. Explicit
// selectServer removes the id from failedServerIds and toasts instead of
// showing the pill. Synchronous PlayerLoadOutcome.Rejected (e.g. DRM this
// engine cannot play) burns that candidate and tries the next instantly,
// per the TavroPlayer.load contract.
//
// State seam: this controller writes the SAME MutableStateFlow the future
// common PlayerViewModel owns; the wiring slice must hand that flow to
// PlayerTransportController too (it currently creates its own) — one-line
// constructor change there, deliberately not staged here (disjoint).
//
// HELD, not invented here: scoreServerForInitialAutoPlay /
// deduplicateAndSortServers (need com.tavro.core.p2p.
// extractP2pStreamRequest, still :core-only at 973d080 — expert-T held
// note unchanged), stream-resolution ports (Provider/Debrid/JsPlugin/
// Headless/AniSkip), quality-conflict/bandwidth check, P2P/sequential
// session teardown, resume-guard position policy (caller passes
// startPositionMs), stall-detection timers (caller calls triggerFailover).
// No 720p-cap behaviour (resolver-side, sascio decision pending).
// GiftModels/StreamModels/entry install/DI S6a/secret migration/draft_*
// untouched. Delegate-free plain class, no Compose. Unwired.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.StreamContainer
import com.tavro.core.model.StreamSource
import com.tavro.player.DrmScheme
import com.tavro.player.ExternalSubtitle
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerContainer
import com.tavro.player.PlayerDrm
import com.tavro.player.PlayerError
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.TavroPlayer
import com.tavro.ui.util.UserError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What a load/failover attempt settled on, for caller logging/tests. */
sealed interface PlayerLoadResult {
    data class Loaded(val serverId: String) : PlayerLoadResult
    data object WaitingForSources : PlayerLoadResult
    data object TerminalError : PlayerLoadResult
}

class PlayerLoadController(
    private val player: TavroPlayer,
    private val uiState: MutableStateFlow<PlayerUiState>,
) {
    private val failedServerIds = mutableSetOf<String>()

    /** Snapshot for tests/diagnostics; mutation stays inside. */
    val failedServers: Set<String> get() = failedServerIds.toSet()

    fun setSmartFailoverEnabled(enabled: Boolean) {
        uiState.update { it.copy(smartFailoverEnabled = enabled) }
    }

    /** Network restored / new title: app clears failed ids in both cases. */
    fun clearFailedServers() {
        failedServerIds.clear()
    }

    fun dismissFailoverNotice() {
        uiState.update { it.copy(failoverNotice = null) }
    }

    /**
     * Replace the candidate list (stream search progress). If a failover
     * was waiting for sources (loading, selected server failed) and a
     * fresh candidate exists, load it immediately — app streamJob-arrival
     * behaviour, simplified to the state this controller owns.
     */
    fun onServersUpdated(
        servers: List<ServerSourceOption>,
        isSearchingStreams: Boolean,
    ): PlayerLoadResult? {
        uiState.update {
            it.copy(availableServers = servers, isSearchingStreams = isSearchingStreams)
        }
        val state = uiState.value
        val waiting = state.isLoading &&
            state.smartFailoverEnabled &&
            state.selectedServer?.id?.let { it in failedServerIds } == true
        if (!waiting) return null
        val candidate = nextCandidate() ?: return null
        return loadCandidate(candidate, startPositionMs = state.currentPositionMs)
    }

    /**
     * Explicit or initial server selection. Removes the id from the failed
     * set (app selectServer does this unconditionally); explicit picks
     * toast, non-explicit picks show the failover pill.
     */
    fun selectServer(
        option: ServerSourceOption,
        isUserExplicit: Boolean = true,
        startPositionMs: Long = 0L,
    ): PlayerLoadResult {
        failedServerIds.remove(option.id)
        return loadCandidate(
            option,
            startPositionMs = startPositionMs,
            toast = if (isUserExplicit) "Switched to ${option.serverName}" else null,
            showFailoverNotice = !isUserExplicit,
        )
    }

    /** Engine error entry point (PlayerEvent.ErrorOccurred / state.error). */
    fun onEngineError(error: PlayerError): PlayerLoadResult {
        if (!uiState.value.smartFailoverEnabled) return terminalError()
        return failoverFromCurrent()
    }

    /** Stall entry point; caller owns the buffering/no-frame timers. */
    fun triggerFailover(): PlayerLoadResult {
        if (!uiState.value.smartFailoverEnabled) return terminalError()
        return failoverFromCurrent()
    }

    private fun failoverFromCurrent(): PlayerLoadResult {
        val state = uiState.value
        state.selectedServer?.let { failedServerIds.add(it.id) }
        val candidate = nextCandidate()
            ?: return if (state.isSearchingStreams) waitingForSources() else terminalError()
        return loadCandidate(candidate, startPositionMs = state.currentPositionMs)
    }

    /** Non-failed servers, UNWATCHABLE last, original order otherwise. */
    private fun nextCandidate(): ServerSourceOption? =
        uiState.value.availableServers
            .filter { it.id !in failedServerIds }
            .sortedBy { if (it.healthCategory == ServerHealthCategory.UNWATCHABLE) 1 else 0 }
            .firstOrNull()

    /**
     * Load [option]; on synchronous rejection mark it failed and walk to
     * the next candidate until one is accepted or none remain.
     */
    private fun loadCandidate(
        option: ServerSourceOption,
        startPositionMs: Long,
        toast: String? = null,
        showFailoverNotice: Boolean = true,
    ): PlayerLoadResult {
        var current: ServerSourceOption? = option
        while (current != null) {
            val server = current
            uiState.update { state ->
                state.copy(
                    selectedServer = server,
                    isLoading = true,
                    isBuffering = false,
                    errorMessage = null,
                    userError = null,
                    toastMessage = toast ?: state.toastMessage,
                    failoverNotice = if (showFailoverNotice) {
                        FailoverNotice(
                            serverName = server.serverName,
                            resolutionLabel = server.resolutionLabel.ifBlank { "Auto" },
                        )
                    } else {
                        null
                    },
                )
            }
            when (player.load(server.streamSource.toPlaybackRequest(startPositionMs))) {
                PlayerLoadOutcome.Accepted -> return PlayerLoadResult.Loaded(server.id)
                is PlayerLoadOutcome.Rejected -> {
                    failedServerIds.add(server.id)
                    current = nextCandidate()
                }
            }
        }
        return if (uiState.value.isSearchingStreams) waitingForSources() else terminalError()
    }

    private fun waitingForSources(): PlayerLoadResult {
        uiState.update {
            it.copy(isLoading = true, isBuffering = true, userError = null, errorMessage = null)
        }
        return PlayerLoadResult.WaitingForSources
    }

    private fun terminalError(): PlayerLoadResult {
        uiState.update {
            it.copy(
                isLoading = false,
                isBuffering = false,
                userError = UserError.SourceUnavailable,
                errorMessage = null,
            )
        }
        return PlayerLoadResult.TerminalError
    }
}

/**
 * StreamSource -> PlaybackRequest mapping (K6 seam the K-plan promised:
 * common code issues PlaybackRequest, engine internals stay platform).
 * Container/DRM names map 1:1; unknown DRM scheme keeps its raw string.
 */
internal fun StreamSource.toPlaybackRequest(startPositionMs: Long = 0L): PlaybackRequest =
    PlaybackRequest(
        url = url,
        container = when (container) {
            StreamContainer.AUTO -> PlayerContainer.AUTO
            StreamContainer.HLS -> PlayerContainer.HLS
            StreamContainer.DASH -> PlayerContainer.DASH
            StreamContainer.MP4 -> PlayerContainer.MP4
            StreamContainer.MKV -> PlayerContainer.MKV
            StreamContainer.WEBM -> PlayerContainer.WEBM
            StreamContainer.TS -> PlayerContainer.TS
            StreamContainer.P2P -> PlayerContainer.P2P
        },
        headers = headers,
        responseHeaders = responseHeaders,
        manifestContent = manifestContent,
        isLive = isLive,
        drm = drm?.let { config ->
            val scheme = when (config.scheme.lowercase()) {
                "widevine" -> DrmScheme.WIDEVINE
                "playready" -> DrmScheme.PLAYREADY
                "clearkey" -> DrmScheme.CLEARKEY
                "fairplay" -> DrmScheme.FAIRPLAY
                else -> DrmScheme.UNKNOWN
            }
            PlayerDrm(
                scheme = scheme,
                licenseUrl = config.licenseUrl,
                headers = config.headers,
                clearKeys = config.clearKeys,
                rawScheme = if (scheme == DrmScheme.UNKNOWN) config.scheme else null,
            )
        },
        externalSubtitles = subtitles.map { sub ->
            ExternalSubtitle(
                id = sub.url,
                url = sub.url,
                language = sub.language,
                label = sub.name,
                format = sub.mimeType,
                headers = sub.headers,
            )
        },
        startPositionMs = startPositionMs.coerceAtLeast(0L),
        autoPlay = true,
    )
