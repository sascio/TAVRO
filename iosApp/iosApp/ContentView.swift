import SwiftUI
import TavroShared

/// Placeholder screen for the iOS shell skeleton.
///
/// Everything on screen comes from the shared Kotlin framework
/// (`TavroShell` in :shared commonMain), so a screenshot of this screen on a
/// device proves common Kotlin ran inside the iOS app. When the Compose
/// Multiplatform UI lands, this view becomes a thin host for the Compose
/// view controller and the placeholder goes away; the Swift side stays a
/// host, it does not grow its own UI.
struct ContentView: View {
    @State private var showLicences = false

    var body: some View {
        ZStack {
            // Same velvet-black as the launch screen (LaunchBackground,
            // Android @color/velvet_black #0A0C0F) so the handoff from
            // launch screen to first frame does not flash.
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

                Text("Shared areas linked: \(TavroShell.shared.sharedAreaCount())")
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.45))

                Button("Open-source licences") { showLicences = true }
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.7))
            }
            .padding(24)
        }
        .sheet(isPresented: $showLicences) {
            LicenceView()
        }
    }
}

/// Bundled open-source licence notices (MPVKit LGPL v3.0). Reads the
/// Licences folder copied into the app bundle as a resource; if a file
/// is missing the IPA build script fails before packaging, so the
/// fallback text here is only a defensive placeholder.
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
