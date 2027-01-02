import Combine
import Foundation
import TavroShared
import UIKit

/// Swift conformer for the existing `PlayerSurfaceEngine` protocol.
/// Naming: sascio. Compile/device UNVERIFIED (staged 2026-12-30, no push).
///
/// Thin by design: engine/surface logic lives in Kotlin
/// (`IosHeroPlayerBridge` / `IosPlayerSurface`, iosMain). This adapter
/// owns only the Swift-side lifecycle policy the audit (Slice C findings
/// 4, 5, 7, 8 + port list) found missing:
/// - Load is deferred until the rendering gate first turns ON for the
///   live generation. Attach alone never loads: the host forwards the
///   gate only on change, so an off-window/inactive attach forwards
///   nothing and the protocol's "rendering starts disabled" is the
///   initial state. The initial gate-off is forwarded to the bridge
///   explicitly on attach so both sides agree.
/// - Return (re-attach + gate-on, onAppear, foreground) RESUMES a
///   lifecycle-paused hero; it never reloads. Disappear/background/
///   detach/gate-off pause + re-mute, so position/preview-cap never
///   advance unseen and a hero never resumes unmuted.
/// - Mute label/intent starts muted (engine `PlayerState.muted`
///   defaults false pre-load and must not be read for the label).
///   Toggle is honoured only while loaded and playing/buffering:
///   no audio-session activation pre-load, while paused, or after
///   error/cap/ended. Load forces `setMuted(true)` into the engine
///   first, because an explicit pre-load mute wins over `startMuted`.
/// - Error / preview-cap / ended (polled from the bridge) restore
///   artwork + status, clear the displayed first-frame, re-mute and
///   reset the coordinator audio session exactly once per load.
///
/// Ownership: exactly one hero adapter, owned by ContentView via
/// `@StateObject` (evaluated once; a `@State` initial value would
/// construct throwaway adapters whose deinit clears wiring). The host
/// holds the engine weakly. Coordinator callbacks are single-assignee:
/// `release()`/deinit clear them. A second hero needs the coordinator
/// registry extended first.
///
/// Assumed Kotlin bridge API (coordinate with the Kotlin slice):
/// existing — `attach(view:generation:)`, `detach(generation:)`,
/// `setRenderingEnabled(enabled:generation:)`,
/// `loadHero(url:audioUrl:previewCapMs:) -> String`, `toggleMuted() ->
/// Bool`, `setMuted(muted:)`, `pauseHero()`, `release()`, `isMuted`,
/// `isFirstFrameRendered`, `stateSummary()`.
/// NEW, required by this patch — `resumeHero()` (play without reload,
/// muted state preserved), `phaseName: String` (PlaybackPhase name:
/// IDLE/LOADING/BUFFERING/PAUSED/PLAYING/ENDED/ERROR),
/// `previewCapReached: Bool` (latched until next load/stop).
/// Kotlin/Native ObjC export labels remain UNVERIFIED until iOS CI.
final class PlayerEngineAdapter: ObservableObject, PlayerSurfaceEngine {

    // MARK: - Published proof/UI state (main thread only)

    /// Displayed mute intent. Starts muted; never seeded from the
    /// engine's pre-load `muted == false`.
    @Published private(set) var isMuted = true
    /// Displayed first-frame. Cleared locally on error/cap/ended even
    /// though the engine state keeps `firstFrameRendered == true`, so
    /// artwork is restored.
    @Published private(set) var isFirstFrameRendered = false
    @Published private(set) var statusLine = "hero proof: not loaded"
    /// True only while a tap may toggle mute (loaded + playing).
    @Published private(set) var canToggleMute = false
    /// Non-nil after error/cap/ended; UI shows artwork + retry.
    @Published private(set) var terminalReason: String?

    private(set) var lastAudioSessionError: String?

    // MARK: - Private state

    private let bridge = IosHeroPlayerBridge()
    private var released = false
    private var callbacksInstalled = false

    private var attachedGeneration: UInt64?
    private var gateEnabled = false
    private var isVisible = false
    private var isForeground = true

    private struct PendingLoad {
        let url: String
        let audioUrl: String?
        let previewCapMs: Int64?
    }
    private var pendingLoad: PendingLoad?
    private var loadedUrl: String?
    private var pausedByLifecycle = false
    /// True while the coordinator believes this hero is unmuted and
    /// may hold the ducking session; gates every `heroDidMute()` so
    /// the session is reset once, and never deactivated spuriously.
    private var coordinatorUnmuted = false

    init() {
        let coordinator = PlaybackSessionCoordinator.shared
        // Scene background: pause + re-mute, never resume unmuted.
        // (Coordinator also calls heroDidMute() after this if it
        // still believes the hero unmuted; our reset makes that a
        // no-op check, not a double deactivate.)
        coordinator.onHeroShouldPause = { [weak self] in
            self?.pauseForLifecycle(reason: "background")
        }
        // Headphones unplugged: pause + re-mute AND tell the
        // coordinator, or its isHeroUnmuted stays true and the
        // ducking session stays active (audit port-list bug).
        coordinator.onOutputDeviceUnavailable = { [weak self] in
            guard let self else { return }
            self.pauseForLifecycle(reason: "output device lost")
            // pauseForLifecycle already reset via heroDidMute() when
            // unmuted; keep the explicit coordinator reset visible:
            self.resetCoordinatorAudioSession()
        }
        coordinator.onAudioSessionError = { [weak self] error in
            self?.lastAudioSessionError = String(describing: error)
        }
        // onMainInterruption intentionally unset: no main surface yet.
        callbacksInstalled = true
    }

    deinit {
        // No @Published mutation here: object is going away.
        clearCoordinatorCallbacks()
        if !released {
            bridge.release()
        }
    }

    /// Terminal, idempotent. Clears coordinator callbacks so a
    /// released adapter is never called back, drops any pending
    /// load, and releases the bridge. Normal proof teardown is
    /// deinit; this exists for explicit owner teardown.
    func release() {
        assertMainThread()
        guard !released else { return }
        released = true
        clearCoordinatorCallbacks()
        pendingLoad = nil
        loadedUrl = nil
        pausedByLifecycle = false
        canToggleMute = false
        resetCoordinatorAudioSession()
        bridge.release()
    }

    private func clearCoordinatorCallbacks() {
        // Only clear wiring this adapter installed and has not
        // already cleared, so a released adapter's deinit cannot
        // wipe a successor adapter's callbacks.
        guard callbacksInstalled else { return }
        callbacksInstalled = false
        let coordinator = PlaybackSessionCoordinator.shared
        coordinator.onHeroShouldPause = nil
        coordinator.onOutputDeviceUnavailable = nil
        coordinator.onAudioSessionError = nil
    }

    // MARK: - PlayerSurfaceEngine (main thread, per protocol contract)

    func attach(to view: UIView, generation: UInt64) {
        assertMainThread()
        guard !released else { return }
        attachedGeneration = generation
        // Protocol: rendering starts disabled for every generation.
        // Host forwards gate only on change, so gate-off attach
        // forwards nothing — assume off, and forward that initial
        // state to the bridge explicitly. Do NOT load/resume here.
        gateEnabled = false
        bridge.attach(view: view, generation: Int64(bitPattern: generation))
        bridge.setRenderingEnabled(
            enabled: false, generation: Int64(bitPattern: generation))
    }

    func detach(generation: UInt64) {
        assertMainThread()
        guard !released, generation == attachedGeneration else { return }
        attachedGeneration = nil
        gateEnabled = false
        // Scroll-off/recycle: pause + re-mute so nothing advances
        // unseen. Pending load is kept for the next attach+gate-on;
        // a loaded hero resumes there, never reloads.
        pauseForLifecycle(reason: "detached")
        bridge.detach(generation: Int64(bitPattern: generation))
    }

    func setRenderingEnabled(_ enabled: Bool, generation: UInt64) {
        assertMainThread()
        guard !released, generation == attachedGeneration else { return }
        gateEnabled = enabled
        bridge.setRenderingEnabled(
            enabled: enabled, generation: Int64(bitPattern: generation))
        if enabled {
            // First gate-on for the live generation is the load
            // trigger; later gate-ons resume a suspended hero.
            dispatchPendingLoadIfReady()
            maybeResume()
        } else {
            // Gate-off (off-window/inactive/background): frames stop
            // AND playback suspends — position, audio and preview
            // cap must not burn unseen (finding 4).
            pauseForLifecycle(reason: "rendering gate off")
        }
    }

    // MARK: - Hero proof controls (called by ContentView proof only)

    /// Muted-autoplay hero load, idempotent for the proof lifecycle:
    /// first call queues until attach + gate-on (returns
    /// "deferred: rendering gate"); repeat calls for the loaded URL
    /// resume instead of reloading; after error/cap/ended it does
    /// nothing (explicit `retryHero` reloads, so onAppear cannot
    /// loop a failing/capped hero). Returns bridge outcome when
    /// dispatched: "accepted" / "rejected: …".
    @discardableResult
    func loadHero(url: String, audioUrl: String?, previewCapMs: Int64?) -> String {
        assertMainThread()
        guard !released else { return "rejected: released" }
        if let terminalReason {
            return "terminal: \(terminalReason)"
        }
        if loadedUrl == url || pendingLoad?.url == url {
            maybeResume()
            return pausedByLifecycle ? "paused: awaiting return" : "already-loaded"
        }
        pendingLoad = PendingLoad(url: url, audioUrl: audioUrl, previewCapMs: previewCapMs)
        statusLine = "hero proof: load deferred until rendering gate on"
        return dispatchPendingLoadIfReady() ?? "deferred: rendering gate"
    }

    /// Explicit reload after error/cap/ended (retry button only).
    @discardableResult
    func retryHero(url: String, audioUrl: String?, previewCapMs: Int64?) -> String {
        assertMainThread()
        guard !released else { return "rejected: released" }
        terminalReason = nil
        loadedUrl = nil
        pausedByLifecycle = false
        isFirstFrameRendered = false
        pendingLoad = PendingLoad(url: url, audioUrl: audioUrl, previewCapMs: previewCapMs)
        statusLine = "hero proof: retry deferred until rendering gate on"
        return dispatchPendingLoadIfReady() ?? "deferred: rendering gate"
    }

    func heroDidAppear() {
        assertMainThread()
        isVisible = true
        dispatchPendingLoadIfReady()
        maybeResume()
    }

    func heroDidDisappear() {
        assertMainThread()
        isVisible = false
        pauseForLifecycle(reason: "disappeared")
    }

    func heroDidEnterBackground() {
        assertMainThread()
        isForeground = false
        pauseForLifecycle(reason: "background")
    }

    func heroDidEnterForeground() {
        assertMainThread()
        isForeground = true
        // Gate-on may arrive before/after scenePhase; maybeResume
        // requires both, and gate-on also calls it. Muted resume
        // only — backgrounding re-muted, tap re-unmutes.
        dispatchPendingLoadIfReady()
        maybeResume()
    }

    /// Tap-to-mute, guarded: only while loaded and playing/buffering
    /// with a first frame. Pre-load, paused, error, cap and ended
    /// taps are ignored, so the audio session is never activated
    /// with nothing playing. Engine first, then coordinator policy.
    func toggleMute() {
        assertMainThread()
        refreshFromBridge()
        guard !released, canToggleMute, terminalReason == nil else { return }
        let muted = bridge.toggleMuted()
        isMuted = muted
        if muted {
            resetCoordinatorAudioSession()
        } else {
            coordinatorUnmuted = true
            PlaybackSessionCoordinator.shared.heroDidUnmute()
        }
    }

    /// Poll bridge state (ContentView timer). Detects first frame,
    /// error, preview-cap and ended; terminal transitions reset UI
    /// + audio session once per load.
    func refreshFromBridge() {
        assertMainThread()
        guard !released, loadedUrl != nil, terminalReason == nil else {
            canToggleMute = false
            return
        }
        if bridge.previewCapReached {
            enterTerminal(reason: "preview cap reached")
            return
        }
        switch bridge.phaseName {
        case "ERROR":
            enterTerminal(reason: "playback error")
        case "ENDED":
            enterTerminal(reason: "ended")
        case "PLAYING", "BUFFERING":
            if bridge.isFirstFrameRendered {
                isFirstFrameRendered = true
            }
            // Mute intent is adapter-owned; only sync the label
            // from the engine while actually playing.
            if !pausedByLifecycle {
                isMuted = bridge.isMuted
            }
            canToggleMute = isFirstFrameRendered && !pausedByLifecycle
            if isFirstFrameRendered {
                statusLine = "hero proof: playing"
            }
        case "LOADING":
            canToggleMute = false
            statusLine = "hero proof: loading"
        default: // IDLE / PAUSED / unknown
            canToggleMute = false
        }
    }

    var stateSummary: String {
        "\(bridge.stateSummary()) adapterMuted=\(isMuted)"
            + " gate=\(gateEnabled) attached=\(attachedGeneration != nil)"
            + " pending=\(pendingLoad != nil) paused=\(pausedByLifecycle)"
            + (terminalReason.map { " terminal=\($0)" } ?? "")
    }

    // MARK: - Internals

    /// Dispatch the queued load only when attached + gate on.
    /// Returns the bridge outcome, or nil if still deferred.
    @discardableResult
    private func dispatchPendingLoadIfReady() -> String? {
        guard !released, let pending = pendingLoad,
              attachedGeneration != nil, gateEnabled
        else { return nil }
        pendingLoad = nil
        // Force explicit mute BEFORE load: engine honours a pre-load
        // explicit mute over startMuted, so this closes the
        // tap-unmute-before-load desync (finding 7). Muted hero must
        // not activate the session; heroMutedWillPlay is a no-op
        // kept for visible intent.
        resetCoordinatorAudioSession()
        bridge.setMuted(muted: true)
        isMuted = true
        isFirstFrameRendered = false
        terminalReason = nil
        PlaybackSessionCoordinator.shared.heroMutedWillPlay()
        let outcome = bridge.loadHero(
            url: pending.url, audioUrl: pending.audioUrl,
            previewCapMs: pending.previewCapMs.map { KotlinLong(value: $0) })
        if outcome.hasPrefix("rejected") {
            loadedUrl = pending.url
            enterTerminal(reason: outcome)
        } else {
            loadedUrl = pending.url
            pausedByLifecycle = false
            statusLine = "hero proof: loading"
        }
        return outcome
    }

    private func maybeResume() {
        guard !released, loadedUrl != nil, terminalReason == nil,
              pausedByLifecycle, attachedGeneration != nil,
              gateEnabled, isVisible, isForeground
        else { return }
        pausedByLifecycle = false
        // Resume muted (pauseHero re-muted); no session activation.
        isMuted = true
        PlaybackSessionCoordinator.shared.heroMutedWillPlay()
        bridge.resumeHero()
        statusLine = "hero proof: resumed"
    }

    /// Pause + re-mute + coordinator reset, remembering that a
    /// return should resume (not reload). No-op before load / after
    /// terminal, so backgrounding an unloaded or capped hero does
    /// not touch the session.
    private func pauseForLifecycle(reason: String) {
        guard !released, loadedUrl != nil, terminalReason == nil else { return }
        if !pausedByLifecycle {
            bridge.pauseHero() // pause + setMuted(true) in Kotlin
            pausedByLifecycle = true
            statusLine = "hero proof: paused (\(reason))"
        }
        isMuted = true
        canToggleMute = false
        resetCoordinatorAudioSession()
    }

    /// Error/cap/ended: restore artwork (clear displayed first
    /// frame), status, mute intent and audio session. No resume
    /// from here; only explicit retry reloads.
    private func enterTerminal(reason: String) {
        guard terminalReason == nil else { return }
        terminalReason = reason
        pausedByLifecycle = false
        isFirstFrameRendered = false
        isMuted = true
        canToggleMute = false
        statusLine = "hero proof: \(reason) — artwork restored"
        bridge.setMuted(muted: true)
        resetCoordinatorAudioSession()
    }

    private func resetCoordinatorAudioSession() {
        guard coordinatorUnmuted else { return }
        coordinatorUnmuted = false
        PlaybackSessionCoordinator.shared.heroDidMute()
    }

    private func assertMainThread() {
        assert(Thread.isMainThread, "PlayerEngineAdapter is main-thread only")
    }
}
