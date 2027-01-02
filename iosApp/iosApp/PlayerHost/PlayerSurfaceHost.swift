import SwiftUI
import UIKit

/// Shell-side player surface host skeleton.
///
/// Ownership split, agreed for the player work: the engine (built by the
/// player team) owns decoding/rendering and implements
/// `PlayerSurfaceEngine`; the shell owns the view, its lifecycle, the audio
/// session and scene-phase behaviour. This file is only the host half — it
/// renders nothing by itself and must not grow engine logic.
///
/// Contract the engine side relies on:
/// - Every attach carries a fresh, monotonically increasing generation
///   token. Callbacks/detaches quoting an older generation are stale (a
///   recycled or scrolled-off view) and must be ignored by the engine.
/// - `detach` is synchronous and idempotent: when it returns, the engine
///   must have stopped rendering into that view. The view may dealloc
///   immediately afterwards; rendering into a dead view is a crash.
/// - Detach is not release. Scrolling a hero off screen detaches its
///   surface; the player instance itself is released by its owner, on its
///   own schedule.
/// - Rendering is gated by the host: no window, or app not active, means
///   rendering off. iOS can kill an app doing GPU work in the background,
///   so this gate is not optional polish.

/// Which playback role a surface serves. Hero and main have opposite
/// background/audio rules, so the role is explicit at the host, never
/// inferred from view position.
enum PlayerSurfaceRole {
    /// Muted-autoplay trailer surface (home/details hero). Never plays in
    /// the background, never touches the audio session while muted, never
    /// appears in now-playing.
    case hero
    /// The full player. The only role allowed background audio (the
    /// `audio` background mode in Info.plist exists for this role alone).
    case main
}

/// Shell capability decisions for the iOS MVP, in one place so UI and
/// engine read the same truth. Field naming matches the shared player
/// capability model (`pictureInPicture`).
struct PlayerShellCapabilities {
    /// Parked for the MVP: the engine renders to its own layer, which
    /// cannot feed `AVPictureInPictureController` (that needs an
    /// `AVPlayerLayer` or a sample-buffer content source). Declaring this
    /// false means the UI must hide/disable any PiP affordance rather than
    /// show a button that does nothing. Revisit only with a rendering
    /// pipeline change, not as a small add-on.
    let pictureInPicture = false
    /// Main-player audio continues backgrounded/locked.
    let backgroundAudioMain = true
    /// A hero trailer never continues in the background; scene background
    /// pauses it (see `PlaybackSessionCoordinator`).
    let backgroundAudioHero = false

    static let current = PlayerShellCapabilities()
}

/// The engine half of the surface contract, implemented by the player
/// team. All methods are called on the main thread.
protocol PlayerSurfaceEngine: AnyObject {
    /// Attach to `view`. `generation` identifies this attach; remember it
    /// and ignore later calls quoting an older one. Rendering starts
    /// disabled: do not draw until `setRenderingEnabled(true)` for this
    /// generation (the host may attach off-window or while inactive).
    func attach(to view: UIView, generation: UInt64)
    /// Stop rendering into the surface identified by `generation`,
    /// synchronously, before returning. Idempotent; a stale generation is
    /// a no-op.
    func detach(generation: UInt64)
    /// Rendering gate from the host (window visibility / scene phase).
    /// Playback position and audio policy are separate concerns; this only
    /// says whether frames may be drawn.
    func setRenderingEnabled(_ enabled: Bool, generation: UInt64)
}

/// UIKit host view for one player surface. Compose/SwiftUI interop wraps
/// this view; neither owns the engine.
final class PlayerSurfaceHostView: UIView {
    let role: PlayerSurfaceRole

    /// Token for the current attach. Bumped on every attach and detach so
    /// any callback still holding the old value is recognisably stale.
    private(set) var generation: UInt64 = 0
    private(set) var isAttached = false
    private(set) var isRenderingEnabled = false

    private weak var engine: PlayerSurfaceEngine?
    private var engineIdentity: ObjectIdentifier?

    init(role: PlayerSurfaceRole) {
        self.role = role
        super.init(frame: .zero)
        // Video surface: opaque black until the first frame, matching the
        // launch/placeholder colour so a hero never flashes white.
        backgroundColor = UIColor(red: 10 / 255, green: 12 / 255, blue: 15 / 255, alpha: 1)
        isOpaque = true
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("PlayerSurfaceHostView is created in code only")
    }

    deinit {
        // Last-resort detach: the engine must stop touching this view
        // before it deallocs. Normal flow detaches explicitly long before
        // this; deinit detach exists so a missed path is a stopped
        // surface, not a render-thread crash.
        if isAttached {
            engine?.detach(generation: generation)
        }
    }

    /// Attach an engine's surface. Attaching the same engine again is a
    /// no-op; attaching a different one detaches the old surface first.
    func attach(engine newEngine: PlayerSurfaceEngine) {
        let identity = ObjectIdentifier(newEngine)
        if isAttached, engineIdentity == identity {
            return
        }
        if isAttached {
            detach()
        }
        generation &+= 1
        engine = newEngine
        engineIdentity = identity
        isAttached = true
        PlaybackSessionCoordinator.shared.register(self)
        newEngine.attach(to: self, generation: generation)
        applyRenderingGate()
    }

    /// Detach the current surface, if any. Idempotent. Does not release
    /// the player instance — that stays the owner's decision.
    func detach() {
        guard isAttached else { return }
        let staleGeneration = generation
        isAttached = false
        isRenderingEnabled = false
        generation &+= 1
        PlaybackSessionCoordinator.shared.unregister(self)
        engine?.detach(generation: staleGeneration)
        engine = nil
        engineIdentity = nil
    }

    /// Host-side rendering gate, driven by window visibility and scene
    /// phase (through the coordinator). Only forwarded on change.
    func setRenderingEnabled(_ enabled: Bool) {
        let effective = enabled && isAttached && window != nil
        guard effective != isRenderingEnabled else { return }
        isRenderingEnabled = effective
        engine?.setRenderingEnabled(effective, generation: generation)
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        // Scrolled off / recycled / removed: stop drawing immediately.
        // Back in a window: resume only if the scene is active.
        applyRenderingGate()
    }

    private func applyRenderingGate() {
        let sceneActive = PlaybackSessionCoordinator.shared.isSceneActive
        setRenderingEnabled(sceneActive && window != nil)
    }
}

/// SwiftUI wrapper for the host view, for the placeholder shell and any
/// SwiftUI-hosted surface. The Compose UI will wrap the same
/// `PlayerSurfaceHostView` through UIKit interop; the contract above does
/// not change.
struct PlayerSurfaceHost: UIViewRepresentable {
    let role: PlayerSurfaceRole
    /// The engine to attach, or nil for an empty (black) surface. Owned by
    /// the caller; the host keeps only a weak reference.
    let engine: PlayerSurfaceEngine?

    func makeUIView(context: Context) -> PlayerSurfaceHostView {
        PlayerSurfaceHostView(role: role)
    }

    func updateUIView(_ view: PlayerSurfaceHostView, context: Context) {
        if let engine {
            view.attach(engine: engine)
        } else {
            view.detach()
        }
    }

    static func dismantleUIView(_ view: PlayerSurfaceHostView, coordinator: ()) {
        view.detach()
    }
}
