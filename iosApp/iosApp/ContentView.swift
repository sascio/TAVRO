import Combine
import SwiftUI
import TavroShared

/// TAVRO CMP entry host (sascio) — compile/device UNVERIFIED until the
/// exact-head iOS CI + device proof pass. Thinnest entry slice: SwiftUI
/// hosts the Compose tab shell
/// (TavroIosEntry.shared.mainViewController() -> TavroApp) full-screen.
/// The previous placeholder + hero-trailer proof is preserved below as
/// HeroProofView (body verbatim, renamed only), reachable via the
/// top-trailing toggle, so the Swift-to-player device proof (empty
/// HeroProofConfig URL) and the licences sheet are NOT deleted by the
/// entry swap. Remove the toggle + HeroProofView only after sascio
/// confirms the hero proof on device or decides to retire it, and move
/// the licences sheet into CMP first.
/// No DI install here: entry install is HELD (duplicate tavro_settings
/// delegate on Android; Keychain entitlement/device check on iOS).
struct ContentView: View {
    @State private var showHeroProof = false

    var body: some View {
        ZStack(alignment: .topTrailing) {
            // Host stays mounted under the proof overlay: an if/else
            // swap would deallocate the Compose controller and lose
            // TavroApp tab state on every toggle round-trip. The proof
            // view is created only while shown, so its adapter load /
            // onDisappear pause+re-mute lifecycle is unchanged.
            TavroComposeHost()
                .ignoresSafeArea()
                .allowsHitTesting(!showHeroProof)
                .accessibilityHidden(showHeroProof)
            if showHeroProof {
                HeroProofView()
            }
            Button(showHeroProof ? "CMP entry" : "Hero proof") {
                showHeroProof.toggle()
            }
            .font(.footnote)
            .foregroundStyle(.white.opacity(0.7))
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(Color.black.opacity(0.35), in: Capsule())
            .padding(12)
        }
    }
}

/// UIViewControllerRepresentable around the Kotlin CMP host. The
/// controller is created exactly once in makeUIViewController; update
/// is a no-op so SwiftUI re-renders never recreate the Compose scene
/// (tab state lives in TavroApp remember).
private struct TavroComposeHost: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        TavroIosEntry.shared.mainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        // Intentionally empty: Compose owns its state/insets.
    }
}

/// Placeholder screen + TEMPORARY hero-trailer proof surface, kept
/// reachable behind the ContentView toggle after the CMP entry swap.
/// Naming: sascio. Compile/device UNVERIFIED until device proof.
///
/// Base is the step5 ContentView (placeholder + licences sheet, kept
/// intact below). The proof block adds ONE HERO_DETAILS surface through
/// the existing PlayerSurfaceHost + PlayerEngineAdapter -> Kotlin
/// IosHeroPlayerBridge path: muted autoplay, tap-to-mute, first-frame /
/// state readout for the device report. This is not UI work: once
/// sascio confirms/retires the proof, the whole placeholder (proof
/// included) goes away and the licences sheet moves into CMP first.
///
/// Lifecycle (audit findings 4, 5, 7, 8): onAppear loads once (adapter
/// defers to rendering-gate-on and resumes instead of reloading on
/// return); onDisappear/background pause + re-mute; foreground resumes
/// muted. Mute label starts "muted" and tap is honoured only while
/// playing (adapter guard). Error/preview-cap/ended restore the
/// artwork overlay + status and offer explicit retry — onAppear never
/// auto-reloads a terminal hero.
///
/// PROOF URL: intentionally empty in staging. Before the device build,
/// sascio/coordinator sets one clear (non-DRM) trailer URL (+ separate
/// audio URL if testing the adaptive pair) here, and it MUST be removed
/// again before any release build. No URL is invented in staging.
private enum HeroProofConfig {
    static let videoUrl = ""
    static let audioUrl: String? = nil
    static let previewCapMs: Int64? = nil

    static var hasUsableUrl: Bool {
        !videoUrl.isEmpty && !videoUrl.hasPrefix("<")
    }
}

struct HeroProofView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var showLicences = false
    // @StateObject, not @State: the adapter owns coordinator wiring,
    // so it must be constructed exactly once. A @State initial value
    // is re-evaluated on view init and throwaway adapters would
    // clear the live adapter's callbacks on deinit.
    @StateObject private var adapter = PlayerEngineAdapter()
    @State private var summary = "hero proof: not loaded"
    @State private var loadOutcome = ""

    private let poll = Timer.publish(every: 0.5, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            Color(red: 10 / 255, green: 12 / 255, blue: 15 / 255)
                .ignoresSafeArea()

            VStack(spacing: 12) {
                Text(TavroShell.shared.title())
                    .font(.system(size: 44, weight: .bold))
                    .foregroundStyle(.white)

                Text(TavroShell.shared.statusLine())
                    .font(.subheadline)
                    .foregroundStyle(.white.opacity(0.7))
                    .multilineTextAlignment(.center)

                // Hero proof surface: 16:9, tap toggles mute while
                // playing only. Artwork overlay covers the surface
                // until first frame and again after error/cap/ended.
                PlayerSurfaceHost(role: .hero, engine: adapter)
                    .aspectRatio(16 / 9, contentMode: .fit)
                    .background(Color.black)
                    .overlay {
                        if !adapter.isFirstFrameRendered {
                            ZStack {
                                Color(red: 24 / 255, green: 28 / 255, blue: 36 / 255)
                                VStack(spacing: 6) {
                                    Text("TAVRO hero artwork")
                                        .font(.headline)
                                        .foregroundStyle(.white.opacity(0.85))
                                    Text(adapter.statusLine)
                                        .font(.footnote)
                                        .foregroundStyle(.white.opacity(0.6))
                                        .multilineTextAlignment(.center)
                                }
                                .padding(12)
                            }
                        }
                    }
                    .overlay(alignment: .bottomLeading) {
                        // Initial label is muted (adapter intent),
                        // never the engine's pre-load muted=false.
                        Text(muteLabel)
                            .font(.footnote)
                            .foregroundStyle(.white.opacity(adapter.canToggleMute ? 0.85 : 0.45))
                            .padding(8)
                    }
                    .onTapGesture { adapter.toggleMute() }

                Text(summary)
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.7))
                    .multilineTextAlignment(.center)
                if !loadOutcome.isEmpty {
                    Text("load: \(loadOutcome)")
                        .font(.footnote)
                        .foregroundStyle(.white.opacity(0.45))
                }

                if adapter.terminalReason != nil, HeroProofConfig.hasUsableUrl {
                    Button("Retry hero proof") {
                        loadOutcome = adapter.retryHero(
                            url: HeroProofConfig.videoUrl,
                            audioUrl: HeroProofConfig.audioUrl,
                            previewCapMs: HeroProofConfig.previewCapMs
                        )
                    }
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.85))
                }

                Text("Shared areas linked: \(TavroShell.shared.sharedAreaCount())")
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.45))

                Button("Open-source licences") { showLicences = true }
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.7))
            }
            .padding(24)
        }
        .onAppear {
            adapter.heroDidAppear()
            guard HeroProofConfig.hasUsableUrl else {
                summary = "hero proof: no URL set (HeroProofConfig)"
                return
            }
            // Idempotent in the adapter: first appearance queues the
            // load until attach + rendering-gate-on; return visits
            // resume a paused hero instead of reloading; a terminal
            // (error/cap/ended) hero stays on artwork until Retry.
            loadOutcome = adapter.loadHero(
                url: HeroProofConfig.videoUrl,
                audioUrl: HeroProofConfig.audioUrl,
                previewCapMs: HeroProofConfig.previewCapMs
            )
        }
        .onDisappear {
            adapter.heroDidDisappear()
        }
        .onChange(of: scenePhase) { phase in
            switch phase {
            case .background:
                adapter.heroDidEnterBackground()
            case .active:
                adapter.heroDidEnterForeground()
            case .inactive:
                // Transient: host gate stops drawing (adapter
                // suspends on gate-off); no extra pause/mute here.
                break
            @unknown default:
                break
            }
        }
        .onReceive(poll) { _ in
            adapter.refreshFromBridge()
            summary = adapter.stateSummary
        }
        .sheet(isPresented: $showLicences) {
            LicenceView()
        }
    }

    private var muteLabel: String {
        if adapter.terminalReason != nil {
            return "muted — \(adapter.terminalReason ?? "stopped")"
        }
        if !adapter.canToggleMute {
            return adapter.isMuted ? "muted" : "unmuted"
        }
        return adapter.isMuted ? "muted — tap to unmute" : "unmuted — tap to mute"
    }
}

/// Bundled open-source licence notices (MPVKit LGPL v3.0). Unchanged
/// from the step5 placeholder.
private struct LicenceView: View {
    var body: some View {
        ScrollView {
            Text(Self.licenceText())
                .font(.footnote)
                .padding(24)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private static func licenceText() -> String {
        let names = ["OpenSourceLicences", "LGPL-3.0", "GPL-3.0"]
        let parts = names.compactMap { name -> String? in
            guard let url = Bundle.main.url(
                forResource: name, withExtension: "txt", subdirectory: "Licences"),
                let text = try? String(contentsOf: url, encoding: .utf8)
            else { return nil }
            return text
        }
        return parts.isEmpty ? "Licence notices unavailable." : parts.joined(separator: "\n\n---\n\n")
    }
}
