import SwiftUI

@main
struct iOSApp: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .preferredColorScheme(.dark)
                // The tavro:// URL scheme is reserved in Info.plist from day
                // one. Deep-link routing lands with the Compose Multiplatform
                // UI; until then incoming URLs are accepted and ignored so
                // the scheme never dead-ends in a system error.
                .onOpenURL { _ in }
                // Scene phase drives the shell playback policy: rendering
                // stops when not active, hero pauses in the background,
                // main audio continues under the background-audio mode.
                // See PlaybackSessionCoordinator.
                .onChange(of: scenePhase) { phase in
                    switch phase {
                    case .active:
                        PlaybackSessionCoordinator.shared.handleScenePhase(.active)
                    case .inactive:
                        PlaybackSessionCoordinator.shared.handleScenePhase(.inactive)
                    case .background:
                        PlaybackSessionCoordinator.shared.handleScenePhase(.background)
                    @unknown default:
                        PlaybackSessionCoordinator.shared.handleScenePhase(.inactive)
                    }
                }
        }
    }
}
