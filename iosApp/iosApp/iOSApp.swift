import SwiftUI

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                .preferredColorScheme(.dark)
                // The tavro:// URL scheme is reserved in Info.plist from day
                // one. Deep-link routing lands with the Compose Multiplatform
                // UI; until then incoming URLs are accepted and ignored so
                // the scheme never dead-ends in a system error.
                .onOpenURL { _ in }
        }
    }
}
