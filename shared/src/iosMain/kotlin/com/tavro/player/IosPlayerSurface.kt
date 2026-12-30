package com.tavro.player

import kotlinx.cinterop.ExperimentalForeignApi
import platform.QuartzCore.CAMetalLayer
import platform.QuartzCore.kCALayerHeightSizable
import platform.QuartzCore.kCALayerWidthSizable
import platform.UIKit.UIView

/**
 * File 1 of 9 (player-wiring REPORT.md) — Kotlin-side surface bridge.
 * Naming: sascio. Compile/device UNVERIFIED (staged 2026-12-30, no push).
 *
 * Why this exists: the two existing halves do not meet.
 *  - Kotlin engine: `IosTavroPlayer.attachSurface(CAMetalLayer)` /
 *    `detachSurface()` (combine-push/step2 .../iosMain/.../IosTavroPlayer.kt:117,122).
 *  - Swift shell: `PlayerSurfaceEngine.attach(to: UIView, generation:)`,
 *    `detach(generation:)`, `setRenderingEnabled(_:generation:)`
 *    (combine-push/step3 .../PlayerHost/PlayerSurfaceHost.swift:61-72),
 *    host is a plain UIView with no metal layer.
 * Option A (recommended): Kotlin owns the CAMetalLayer; Swift/CMP only
 * hosts the UIView and forwards generation + rendering gate. No engine
 * types cross into Swift, and this survives the CMP entry replacing the
 * SwiftUI placeholder.
 *
 * Ordering rule until device proof says otherwise: attach BEFORE first
 * load. `wid` is a pre-init mpv option (IosTavroPlayer.kt:432-436);
 * attach-after-load goes through applySurface() and "may not take effect
 * until vo reinit", contradicting docs/ios-player/INTEGRATION.md
 * ("attach before or after load() both work").
 *
 * P1 patch (Slice C audit findings 4, 5, 7, 8; Kotlin slice only):
 * attach alone NEVER loads. A hero load is deferred until the first
 * setRenderingEnabled(true) for the live generation, so an off-window /
 * inactive attach cannot start muted autoplay unseen or burn the
 * preview cap. Gate-off / detach pause a loaded hero and gate-on
 * resumes it without reload; pauseHero() + resumeHero() cover the
 * background-return path. Mute starts true, is forced with an explicit
 * setMuted(true) immediately before load (explicitMute trap,
 * IosTavroPlayer.kt:155,188-192), and toggle/setMuted are no-ops
 * before load and after error / preview-cap / ended. Terminal state
 * is exposed via [IosHeroPlayerBridge.status] + stateSummary() and
 * clears the exposed first-frame flag so Swift can restore artwork
 * and reset the audio session. Compile/device still UNVERIFIED.
 */

/**
 * Pure generation/rendering gate, split out so iosTest can pin the
 * stale-generation contract without a window. Mirrors the Swift host
 * contract: fresh token per attach, stale detach/gate calls are no-ops,
 * rendering starts disabled for every new generation.
 */
internal class SurfaceGenerationGate {
    var currentGeneration: Long = 0L
        private set
    var isAttached: Boolean = false
        private set
    var isRenderingEnabled: Boolean = false
        private set

    /** Returns true when this attach becomes the live generation. */
    fun attach(generation: Long): Boolean {
        if (isAttached && generation <= currentGeneration) return false
        currentGeneration = generation
        isAttached = true
        isRenderingEnabled = false
        return true
    }

    /** Returns true only for the live generation; stale detach is a no-op. */
    fun detach(generation: Long): Boolean {
        if (!isAttached || generation != currentGeneration) return false
        isAttached = false
        isRenderingEnabled = false
        return true
    }

    /**
     * Returns the effective value for the live generation (even when
     * unchanged, so a repeated gate-on can still flush a deferred load
     * or resume), or null for a stale generation / detached surface.
     * Callers that mutate the engine must compare against the previous
     * [isRenderingEnabled] themselves and act only on a real change.
     */
    fun setRenderingEnabled(enabled: Boolean, generation: Long): Boolean? {
        if (!isAttached || generation != currentGeneration) return null
        isRenderingEnabled = enabled
        return enabled
    }
}

/**
 * Owns the CAMetalLayer for one [IosTavroPlayer] and binds it into a
 * host UIView as a sublayer. Main-thread only (UIView/CALayer mutation),
 * matching the Swift host contract ("all methods are called on the
 * main thread", PlayerSurfaceHost.swift:59).
 */
@OptIn(ExperimentalForeignApi::class)
class IosPlayerSurface(private val player: IosTavroPlayer) {

    private val gate = SurfaceGenerationGate()
    private var metalLayer: CAMetalLayer? = null
    private var hostView: UIView? = null

    val isAttached: Boolean get() = gate.isAttached
    val isRenderingEnabled: Boolean get() = gate.isRenderingEnabled

    /**
     * Add a fresh metal layer to [view] and hand it to the engine.
     * A re-attach (new generation) replaces the old layer first.
     * Returns false for a stale/duplicate generation.
     */
    fun attach(view: UIView, generation: Long): Boolean {
        if (!gate.attach(generation)) return false
        removeLayer()
        val layer = CAMetalLayer()
        layer.frame = view.bounds
        layer.contentsScale = view.contentScaleFactor
        // Follow host resizes without a layout callback into Kotlin.
        // UNVERIFIED symbol spelling at compile: kCALayerWidthSizable /
        // kCALayerHeightSizable (platform.QuartzCore). If CI rejects,
        // drop autoresizingMask and call syncFrame(view) from the host.
        layer.autoresizingMask = kCALayerWidthSizable or kCALayerHeightSizable
        view.layer.addSublayer(layer)
        metalLayer = layer
        hostView = view
        player.attachSurface(layer)
        return true
    }

    /**
     * Synchronous, idempotent; stale generation is a no-op.
     * Returns true only when the live generation actually detached.
     */
    fun detach(generation: Long): Boolean {
        if (!gate.detach(generation)) return false
        player.detachSurface()
        removeLayer()
        hostView = null
        return true
    }

    /**
     * Surface half of the rendering gate. Off = detachSurface()
     * (mpv vo=null, IosTavroPlayer.kt:122-125); on = re-attach the
     * same layer. Re-attach-after-detach is exactly the unproven wid
     * path — device checklist must cover it. The engine is only
     * touched on a real change; the bridge layer above adds the
     * pause/resume + deferred-load semantics (gate-off must not let
     * playback or the preview cap advance unseen).
     * Returns the effective value for the live generation, or null
     * for a stale generation / detached surface.
     */
    fun setRenderingEnabled(enabled: Boolean, generation: Long): Boolean? {
        val wasEnabled = gate.isRenderingEnabled
        val effective = gate.setRenderingEnabled(enabled, generation) ?: return null
        if (effective == wasEnabled) return effective
        val layer = metalLayer ?: return effective
        if (effective) {
            hostView?.let { syncFrame(it) }
            player.attachSurface(layer)
        } else {
            player.detachSurface()
        }
        return effective
    }

    /** Re-size the metal layer to the host (rotation / hero resize). */
    fun syncFrame(view: UIView) {
        val layer = metalLayer ?: return
        layer.frame = view.bounds
        layer.contentsScale = view.contentScaleFactor
    }

    private fun removeLayer() {
        metalLayer?.removeFromSuperlayer()
        metalLayer = null
    }
}

/** Terminal outcome of the current hero load, for Swift UI/session reset. */
internal enum class HeroTerminal { NONE, ERROR, PREVIEW_CAP, ENDED }

/** What the bridge must do when the rendering gate turns on. */
internal enum class HeroGateOnAction { NONE, FLUSH_PENDING_LOAD, RESUME }

/**
 * Pure hero load/gate/mute state machine (audit findings 4, 5, 7, 8),
 * split out so iosTest can pin the contract without an engine/window.
 * [IosHeroPlayerBridge] is the only caller and performs the engine
 * side effects each decision implies. Main-thread only, like the host.
 *
 * Rules:
 *  - A load requested while detached or gate-off stays pending; attach
 *    alone never flushes it, only gate-on for the live generation does.
 *  - Re-requesting the same load while pending/loaded is a no-reload
 *    no-op (onAppear must not restart the hero); after a terminal
 *    outcome the same load may be retried.
 *  - Gate-off / detach remember a playing hero for auto-resume on the
 *    next gate-on; pauseHero() remembers it for explicit resumeHero()
 *    only, so a coordinator pause is not undone by a gate cycle.
 *  - Muted starts true, resets true on every new load and on every
 *    terminal outcome; toggle/setMuted are allowed only while a load
 *    is live and non-terminal.
 *  - Error / ended are observed from engine phase; preview-cap is
 *    observed from position >= cap once the engine has paused there
 *    (checkPreviewCap pauses, IosTavroPlayer.kt:665-672). Observation
 *    happens on bridge polls/calls, matching the proof's polled API.
 */
internal class HeroBridgeLogic {

    var hasPendingLoad: Boolean = false
        private set
    var isLoaded: Boolean = false
        private set
    var terminal: HeroTerminal = HeroTerminal.NONE
        private set
    var muted: Boolean = true
        private set

    private var loadKey: String? = null
    private var previewCapMs: Long? = null
    private var autoResumeOnGateOn: Boolean = false
    private var resumeAvailable: Boolean = false

    val canResume: Boolean
        get() = isLoaded && terminal == HeroTerminal.NONE &&
            (autoResumeOnGateOn || resumeAvailable)

    val canToggleMute: Boolean
        get() = isLoaded && terminal == HeroTerminal.NONE

    /**
     * Latched preview-cap outcome for the Swift adapter
     * (`bridge.previewCapReached`). Stays true until a new/retry
     * load ([requestLoad] clears [terminal] for any key that is not
     * the live/pending one) or stop/release ([reset]).
     */
    val previewCapReached: Boolean
        get() = terminal == HeroTerminal.PREVIEW_CAP

    /**
     * Register a load request. Returns "deferred" / "already-loaded"
     * when no engine load must happen now, or null when the caller
     * must load immediately (attached + gate-on) and then report via
     * [markLoadAccepted] / [markLoadRejected].
     */
    fun requestLoad(
        key: String,
        previewCapMs: Long?,
        attached: Boolean,
        renderingEnabled: Boolean,
    ): String? {
        if (key == loadKey && terminal == HeroTerminal.NONE) {
            if (hasPendingLoad) return "deferred"
            if (isLoaded) return "already-loaded"
        }
        loadKey = key
        this.previewCapMs = previewCapMs
        terminal = HeroTerminal.NONE
        muted = true
        autoResumeOnGateOn = false
        resumeAvailable = false
        return if (attached && renderingEnabled) {
            hasPendingLoad = false
            isLoaded = false
            null
        } else {
            // Gate-off before first frame must not burn the preview:
            // nothing reaches the engine until gate-on flushes this.
            hasPendingLoad = true
            isLoaded = false
            "deferred"
        }
    }

    fun markLoadAccepted() {
        hasPendingLoad = false
        isLoaded = true
        terminal = HeroTerminal.NONE
        muted = true
    }

    fun markLoadRejected() {
        hasPendingLoad = false
        isLoaded = false
        terminal = HeroTerminal.ERROR
        muted = true
        autoResumeOnGateOn = false
        resumeAvailable = false
    }

    /** Gate-on for the live generation: flush, resume, or nothing. */
    fun onGateOn(): HeroGateOnAction = when {
        hasPendingLoad -> {
            hasPendingLoad = false
            HeroGateOnAction.FLUSH_PENDING_LOAD
        }
        isLoaded && terminal == HeroTerminal.NONE && autoResumeOnGateOn -> {
            autoResumeOnGateOn = false
            resumeAvailable = false
            HeroGateOnAction.RESUME
        }
        else -> HeroGateOnAction.NONE
    }

    /** Gate-off / detach: remember a playing hero for gate-on resume. */
    fun onGateOffOrDetach(wasPlaying: Boolean) {
        if (isLoaded && terminal == HeroTerminal.NONE && wasPlaying) {
            autoResumeOnGateOn = true
        }
    }

    /** Coordinator/background pause: explicit resumeHero() only. */
    fun onPauseHero(wasPlaying: Boolean) {
        if (isLoaded && terminal == HeroTerminal.NONE && wasPlaying) {
            resumeAvailable = true
        }
        // A paused hero never resumes unmuted (existing contract).
        if (isLoaded && terminal == HeroTerminal.NONE) muted = true
    }

    /** Consume a pending resume; true when the caller must play(). */
    fun consumeResume(): Boolean {
        if (!canResume) return false
        autoResumeOnGateOn = false
        resumeAvailable = false
        return true
    }

    /** New muted value, or null when the toggle is a guarded no-op. */
    fun toggleMute(): Boolean? {
        if (!canToggleMute) return null
        muted = !muted
        return muted
    }

    /** True when the caller must forward this to the engine. */
    fun setMuted(value: Boolean): Boolean {
        if (!canToggleMute) return false
        muted = value
        return true
    }

    /**
     * Fold an engine snapshot into terminal state. On the transition
     * to error / preview-cap / ended: mute resets true and any resume
     * is cancelled, so Swift polling status/first-frame restores
     * artwork and can deactivate the audio session (finding 8).
     */
    fun observe(phase: PlaybackPhase, positionMs: Long, hasError: Boolean) {
        if (!isLoaded || terminal != HeroTerminal.NONE) return
        val cap = previewCapMs
        terminal = when {
            hasError || phase == PlaybackPhase.ERROR -> HeroTerminal.ERROR
            phase == PlaybackPhase.ENDED -> HeroTerminal.ENDED
            cap != null && positionMs >= cap &&
                (phase == PlaybackPhase.PAUSED || phase == PlaybackPhase.PLAYING ||
                    phase == PlaybackPhase.BUFFERING) -> HeroTerminal.PREVIEW_CAP
            else -> HeroTerminal.NONE
        }
        if (terminal != HeroTerminal.NONE) {
            muted = true
            autoResumeOnGateOn = false
            resumeAvailable = false
        }
    }

    /** stop()/release(): back to the pre-load, muted, idle state. */
    fun reset() {
        hasPendingLoad = false
        isLoaded = false
        terminal = HeroTerminal.NONE
        muted = true
        loadKey = null
        previewCapMs = null
        autoResumeOnGateOn = false
        resumeAvailable = false
    }
}

/**
 * Swift-facing hero proof bridge: one HERO_DETAILS player + its surface.
 * Swift sees only this class (plus UIView/generation/strings/bools);
 * TavroPlayer, PlaybackRequest and CAMetalLayer stay in Kotlin.
 *
 * State is exposed as polled properties for the proof only — Kotlin
 * StateFlow/SharedFlow are not Swift-observable and a callback bridge
 * is a separate decision. Do not grow this into the real UI API;
 * CMP collects state/events in common code when it lands. Terminal
 * (error/cap/ended) detection therefore happens on poll/call, via
 * [status], [phaseName], [previewCapReached], [isFirstFrameRendered],
 * [isMuted] and [stateSummary] (the Swift adapter polls
 * previewCapReached first, then phaseName — PlayerEngineAdapter.swift
 * refreshFromBridge()).
 *
 * UNVERIFIED at compile: Kotlin/Native ObjC export names seen from
 * Swift (e.g. attach(view:generation:) argument labels; new in this
 * patch: status, canResume, resumeHero, phaseName,
 * previewCapReached). First CI compile of
 * PlayerEngineAdapter.swift is the check; fix labels there, not by
 * renaming Kotlin casually (CMP actual will call this too).
 */
class IosHeroPlayerBridge {

    private val player = IosTavroPlayer(PlaybackMode.HERO_DETAILS)
    private val surface = IosPlayerSurface(player)
    private val logic = HeroBridgeLogic()
    private var pendingRequest: PlaybackRequest? = null

    var lastLoadError: String? = null
        private set

    /** True from construction (pre-load label must read muted). */
    val isMuted: Boolean
        get() {
            refreshDerivedState()
            return logic.muted
        }

    /**
     * Engine first-frame, cleared by the bridge on a new load and on
     * error / preview-cap / ended so Swift restores artwork instead
     * of leaving a dead frame up (finding 8).
     */
    val isFirstFrameRendered: Boolean
        get() {
            refreshDerivedState()
            return logic.isLoaded && logic.terminal == HeroTerminal.NONE &&
                player.state.value.firstFrameRendered
        }

    val lastFirstFrameMs: Long? get() = player.lastFirstFrameMs

    /** True when resumeHero() would resume a paused, loaded hero. */
    val canResume: Boolean
        get() {
            refreshDerivedState()
            return logic.canResume
        }

    /**
     * Coarse status for Swift UI/session reset: "idle",
     * "deferred-pending-load", "loading"/"buffering"/"paused"/
     * "playing" while live, or "error" / "preview-cap" / "ended"
     * once terminal. On any terminal value Swift should restore
     * artwork and deactivate/duck-reset the audio session; isMuted
     * already reads true again by then.
     */
    val status: String
        get() {
            refreshDerivedState()
            return when {
                logic.hasPendingLoad -> "deferred-pending-load"
                logic.terminal == HeroTerminal.ERROR -> "error"
                logic.terminal == HeroTerminal.PREVIEW_CAP -> "preview-cap"
                logic.terminal == HeroTerminal.ENDED -> "ended"
                !logic.isLoaded -> "idle"
                else -> player.state.value.phase.name.lowercase()
            }
        }

    /**
     * Raw engine phase for the Swift adapter (`bridge.phaseName`):
     * the [PlaybackPhase] name, uppercase — "IDLE" / "LOADING" /
     * "BUFFERING" / "PAUSED" / "PLAYING" / "ENDED" / "ERROR".
     * Unlike [status] this is not bridge-adjusted (a preview-capped
     * hero reads "PAUSED" here; Swift checks [previewCapReached]
     * first). Refreshes derived terminal state before reading, like
     * the other polled properties.
     */
    val phaseName: String
        get() {
            refreshDerivedState()
            return player.state.value.phase.name
        }

    /**
     * Latched preview-cap outcome (`bridge.previewCapReached`):
     * true once the loaded hero reaches its preview cap, until the
     * next load (new key or retry of the capped one) or stop/release
     * clears it. Refreshes derived terminal state first, so the poll
     * that first sees position >= cap already reads true.
     */
    val previewCapReached: Boolean
        get() {
            refreshDerivedState()
            return logic.previewCapReached
        }

    private fun refreshDerivedState() {
        val s = player.state.value
        logic.observe(s.phase, s.positionMs, s.error != null)
    }

    private fun wasPlaying(): Boolean {
        val s = player.state.value
        return s.playWhenReady || s.phase == PlaybackPhase.PLAYING ||
            s.phase == PlaybackPhase.BUFFERING || s.phase == PlaybackPhase.LOADING
    }

    /**
     * Forwarded from Swift PlayerSurfaceEngine.attach. Attach alone
     * must NOT load or resume (finding 4): rendering starts disabled
     * for every generation and the host's applyRenderingGate() /
     * setRenderingEnabled(true) is what flushes a deferred load or
     * resumes a paused hero. Stale generations are ignored.
     */
    fun attach(view: UIView, generation: Long) {
        surface.attach(view, generation)
    }

    /**
     * Live-generation detach pauses a loaded hero (position/preview
     * cap must not advance unseen) and arms resume on the next
     * attach + gate-on. Stale detach is a no-op.
     */
    fun detach(generation: Long) {
        refreshDerivedState()
        if (!surface.detach(generation)) return
        logic.onGateOffOrDetach(wasPlaying())
        if (logic.isLoaded && logic.terminal == HeroTerminal.NONE) player.pause()
    }

    /**
     * Rendering gate for the live generation; stale calls are no-ops.
     * Gate-on flushes a deferred load (first load for this hero) or
     * resumes a hero paused by gate-off/detach, without reload.
     * Gate-off pauses a loaded hero so nothing burns unseen. A
     * repeated gate-on with no surface change still runs the
     * flush/resume decision.
     */
    fun setRenderingEnabled(enabled: Boolean, generation: Long) {
        refreshDerivedState()
        val effective = surface.setRenderingEnabled(enabled, generation) ?: return
        if (effective) {
            when (logic.onGateOn()) {
                HeroGateOnAction.FLUSH_PENDING_LOAD ->
                    pendingRequest?.let { request ->
                        pendingRequest = null
                        applyLoad(request)
                    }
                HeroGateOnAction.RESUME -> player.play()
                HeroGateOnAction.NONE -> Unit
            }
        } else {
            logic.onGateOffOrDetach(wasPlaying())
            if (logic.isLoaded && logic.terminal == HeroTerminal.NONE) player.pause()
        }
    }

    /**
     * Muted-autoplay hero load (PlaybackRequest.heroTrailer: FAST_START,
     * adaptive audioUrl pair, optional preview cap). Returns "accepted",
     * "deferred" (waiting for attach + first gate-on; attach alone does
     * not load), "already-loaded" (same load live/pending, no reload)
     * or "rejected: <kind>" — sync DRM rejection included, so failover
     * stays instant.
     * No 720p/height-cap field exists on PlaybackRequest (PlayerModels.kt);
     * cap stays selection-side until sascio decides (see REPORT.md).
     */
    fun loadHero(url: String, audioUrl: String?, previewCapMs: Long?): String {
        refreshDerivedState()
        val request = PlaybackRequest.heroTrailer(
            url = url,
            audioUrl = audioUrl,
            startMuted = true,
            previewCapMs = previewCapMs,
        )
        val decision = logic.requestLoad(
            key = "$url|${audioUrl ?: ""}|${previewCapMs ?: -1L}",
            previewCapMs = previewCapMs,
            attached = surface.isAttached,
            renderingEnabled = surface.isRenderingEnabled,
        )
        return when (decision) {
            "deferred" -> {
                pendingRequest = request
                lastLoadError = null
                "deferred"
            }
            "already-loaded" -> "already-loaded"
            else -> {
                pendingRequest = null
                applyLoad(request)
            }
        }
    }

    private fun applyLoad(request: PlaybackRequest): String {
        // Explicit mute BEFORE load (finding 7): the engine honours a
        // pre-load explicitMute over startMuted, so forcing true here
        // makes any earlier tap-unmute / stale explicit value harmless
        // and the hero always starts muted. Also clears the exposed
        // first-frame flag until this load renders (logic.isLoaded).
        player.setMuted(true)
        return when (val outcome = player.load(request)) {
            is PlayerLoadOutcome.Accepted -> {
                logic.markLoadAccepted()
                lastLoadError = null
                "accepted"
            }
            is PlayerLoadOutcome.Rejected -> {
                logic.markLoadRejected()
                lastLoadError = "${outcome.error.kind}: ${outcome.error.message}"
                "rejected: ${outcome.error.kind}"
            }
        }
    }

    /**
     * Tap-to-mute. No-op (returns current muted, true pre-load and
     * after error/cap/ended) before a live load exists, so a tap can
     * never unmute a not-yet-loaded or finished hero or activate the
     * audio session with nothing playing (finding 7). Returns the
     * muted value for coordinator wiring.
     */
    fun toggleMuted(): Boolean {
        refreshDerivedState()
        val next = logic.toggleMute() ?: return logic.muted
        player.setMuted(next)
        return next
    }

    /** Guarded like [toggleMuted]: ignored before load / after terminal. */
    fun setMuted(muted: Boolean) {
        refreshDerivedState()
        if (logic.setMuted(muted)) player.setMuted(muted)
    }

    /**
     * Coordinator onHeroShouldPause / route-loss / background: pause +
     * re-mute so a hero never resumes unmuted. Arms explicit
     * [resumeHero] for the return path (finding 5); a gate cycle alone
     * does not undo a coordinator pause. No-op before load / terminal.
     */
    fun pauseHero() {
        refreshDerivedState()
        if (!logic.isLoaded || logic.terminal != HeroTerminal.NONE) return
        logic.onPauseHero(wasPlaying())
        player.pause()
        player.setMuted(true)
    }

    /**
     * Resume-on-return (foreground / re-appear after pauseHero, or
     * after gate-off/detach): play() the already-loaded hero, no
     * reload. Returns false when there is nothing resumable (never
     * loaded, still deferred, or error/cap/ended). Swift must call
     * this on foreground return; gate-on already auto-resumes the
     * gate-off/detach case.
     */
    fun resumeHero(): Boolean {
        refreshDerivedState()
        if (!logic.consumeResume()) return false
        player.play()
        return true
    }

    fun stop() {
        pendingRequest = null
        logic.reset()
        lastLoadError = null
        player.stop()
    }

    /** Terminal; Swift adapter calls once on teardown. */
    fun release() {
        pendingRequest = null
        logic.reset()
        lastLoadError = null
        player.release()
    }

    /**
     * One-line proof readout. status/firstFrame/muted are the bridge
     * (reset-aware) values Swift should drive UI/session from;
     * engineFirstFrame is the raw engine flag for diagnosis.
     */
    fun stateSummary(): String {
        val s = player.state.value
        return "status=$status phase=${s.phase} muted=$isMuted" +
            " firstFrame=$isFirstFrameRendered" +
            " engineFirstFrame=${s.firstFrameRendered}" +
            " pending=${logic.hasPendingLoad} canResume=$canResume" +
            " previewCap=$previewCapReached" +
            " posMs=${s.positionMs} durMs=${s.durationMs}" +
            " video=${s.videoWidth}x${s.videoHeight}" +
            " firstFrameMs=${player.lastFirstFrameMs}" +
            (s.error?.let { " error=${it.kind}:${it.message}" } ?: "") +
            (lastLoadError?.let { " loadError=$it" } ?: "")
    }
}
