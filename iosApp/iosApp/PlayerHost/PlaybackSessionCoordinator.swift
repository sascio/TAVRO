import AVFoundation
import Foundation
import MediaPlayer

/// Scene phase as the shell coordinator understands it, mapped from
/// SwiftUI's `ScenePhase` in the app entry point so this file stays free
/// of UI-framework types.
enum ShellScenePhase {
    case active
    case inactive
    case background
}

/// Single owner of the audio session and of scene-phase playback policy.
///
/// Why one coordinator: hero and main instances each configuring
/// `AVAudioSession` independently is how a muted trailer ends up stopping
/// another app's music. Every audio-session change in the app goes through
/// here; the engine reports intent (`heroDidUnmute`, `mainWillPlay`, ...)
/// and never touches the session itself.
///
/// Policy encoded here (MVP decisions):
/// - Muted hero: the session is never activated. Other apps' audio is
///   untouched, no now-playing entry, silent switch irrelevant.
/// - Unmuted hero: `.playback` with `.duckOthers` — the user explicitly
///   asked for trailer audio, so it ducks other audio instead of mixing
///   at full volume. Note `.playback` ignores the silent switch; whether
///   an unmuted hero should respect it is still an open owner decision,
///   and this is the one place that changes if the answer flips.
/// - Main player: `.playback`, no mixing, now-playing + remote commands
///   belong to this role only. Background audio (Info.plist `audio` mode)
///   exists for main alone; hero pauses on background, always.
/// - PiP: not supported in the MVP (`PlayerShellCapabilities`), so there
///   is deliberately no PiP controller or entitlement wiring here.
///
/// Main-thread only; every entry point asserts it in debug builds.
final class PlaybackSessionCoordinator {
    static let shared = PlaybackSessionCoordinator()

    /// Fired when every hero surface must pause (scene background).
    var onHeroShouldPause: (() -> Void)?
    /// Fired on audio interruption begin/end for the main player. The
    /// `shouldResume` flag mirrors the system's interruption option.
    var onMainInterruption: ((_ began: Bool, _ shouldResume: Bool) -> Void)?
    /// Fired when the current output device disappears (headphones
    /// unplugged): main playback should pause, per platform convention.
    var onOutputDeviceUnavailable: (() -> Void)?
    /// Audio-session configuration failures, surfaced instead of swallowed
    /// so playback glue can show/log a real error.
    var onAudioSessionError: ((Error) -> Void)?

    private(set) var isSceneActive = true
    private(set) var isMainPlaybackActive = false
    private var isHeroUnmuted = false

    private let hosts = NSHashTable<PlayerSurfaceHostView>.weakObjects()
    private var observers: [NSObjectProtocol] = []

    private init() {
        observeAudioSessionNotifications()
    }

    // MARK: - Surface registry (host lifecycle)

    func register(_ host: PlayerSurfaceHostView) {
        assertMainThread()
        hosts.add(host)
    }

    func unregister(_ host: PlayerSurfaceHostView) {
        assertMainThread()
        hosts.remove(host)
    }

    // MARK: - Scene phase

    func handleScenePhase(_ phase: ShellScenePhase) {
        assertMainThread()
        switch phase {
        case .active:
            isSceneActive = true
            for host in hosts.allObjects {
                host.setRenderingEnabled(true)
            }
        case .inactive:
            // Transient (control centre, incoming call banner): stop
            // drawing, but do not pause hero or touch audio yet.
            isSceneActive = false
            for host in hosts.allObjects {
                host.setRenderingEnabled(false)
            }
        case .background:
            // Rendering must stop before the app is fully backgrounded —
            // GPU work in the background can get the app killed. Hero
            // pauses unconditionally; main audio keeps playing under the
            // background-audio mode, so the session is left active while
            // main playback is running.
            isSceneActive = false
            for host in hosts.allObjects {
                host.setRenderingEnabled(false)
            }
            // Glue handling onHeroShouldPause must also reflect the
            // paused/muted state in UI: after backgrounding, a hero does
            // not silently resume unmuted on foreground.
            onHeroShouldPause?()
            if isHeroUnmuted {
                heroDidMute()
            }
        }
    }

    // MARK: - Hero audio intent

    /// A muted hero is about to play. Deliberately a no-op: activating the
    /// session here is exactly the bug this coordinator exists to prevent.
    /// Kept as an explicit call so the intent is visible at the call site.
    func heroMutedWillPlay() {
        assertMainThread()
    }

    func heroDidUnmute() {
        assertMainThread()
        isHeroUnmuted = true
        guard !isMainPlaybackActive else { return }
        configureSession(category: .playback, options: [.duckOthers])
    }

    func heroDidMute() {
        assertMainThread()
        isHeroUnmuted = false
        guard !isMainPlaybackActive else { return }
        deactivateSession()
    }

    // MARK: - Main audio intent

    func mainWillPlay() {
        assertMainThread()
        isMainPlaybackActive = true
        configureSession(category: .playback, options: [])
    }

    func mainDidStop() {
        assertMainThread()
        isMainPlaybackActive = false
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
        if isHeroUnmuted {
            // Fall back to the hero policy rather than deactivating under
            // a still-unmuted trailer.
            configureSession(category: .playback, options: [.duckOthers])
        } else {
            deactivateSession()
        }
    }

    // MARK: - Session plumbing

    private func configureSession(
        category: AVAudioSession.Category,
        options: AVAudioSession.CategoryOptions
    ) {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(category, mode: .moviePlayback, options: options)
            try session.setActive(true)
        } catch {
            onAudioSessionError?(error)
        }
    }

    private func deactivateSession() {
        do {
            // Notify others so ducked/paused audio in other apps resumes.
            try AVAudioSession.sharedInstance()
                .setActive(false, options: .notifyOthersOnDeactivation)
        } catch {
            onAudioSessionError?(error)
        }
    }

    private func observeAudioSessionNotifications() {
        let center = NotificationCenter.default
        observers.append(center.addObserver(
            forName: AVAudioSession.interruptionNotification,
            object: nil,
            queue: .main
        ) { [weak self] notification in
            guard let self,
                  let rawType = notification.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: rawType)
            else { return }
            switch type {
            case .began:
                self.onMainInterruption?(true, false)
            case .ended:
                let rawOptions = notification
                    .userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
                let shouldResume = AVAudioSession.InterruptionOptions(rawValue: rawOptions)
                    .contains(.shouldResume)
                if shouldResume, self.isMainPlaybackActive {
                    self.configureSession(category: .playback, options: [])
                }
                self.onMainInterruption?(false, shouldResume)
            @unknown default:
                break
            }
        })
        observers.append(center.addObserver(
            forName: AVAudioSession.routeChangeNotification,
            object: nil,
            queue: .main
        ) { [weak self] notification in
            guard let self,
                  let rawReason = notification.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
                  let reason = AVAudioSession.RouteChangeReason(rawValue: rawReason),
                  reason == .oldDeviceUnavailable
            else { return }
            self.onOutputDeviceUnavailable?()
        })
    }

    private func assertMainThread() {
        assert(Thread.isMainThread, "PlaybackSessionCoordinator is main-thread only")
    }
}
