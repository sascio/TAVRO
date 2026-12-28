# TAVRO iOS shell (skeleton)

SwiftUI shell that embeds the static `TavroShared` Kotlin framework from
`:shared` and shows a placeholder screen rendered from common Kotlin
(`TavroShell`). This exists to prove the unsigned IPA pipeline end to end
while the real UI conversion is still ahead — it is not the iOS app yet.

## Layout

- `iosApp/` — SwiftUI app target (host only; no feature UI in Swift).
- `Configuration/Config.xcconfig` — product name and bundle identifier
  (`com.tavro.app`, matching Android). `TEAM_ID` stays empty: CI builds
  unsigned and sideload tools re-sign with the user's Apple ID.
- `Configuration/Version.xcconfig` — marketing version / build number.
- The Xcode Run Script phase runs
  `./gradlew :shared:embedAndSignAppleFrameworkForXcode`, which builds the
  Kotlin framework for the active configuration/SDK and embeds it.

## Building an unsigned IPA

On macOS with Xcode and JDK 17:

```sh
bash scripts/build-ios-ipa.sh          # Release, version from Version.xcconfig
IOS_CONFIGURATION=Debug bash scripts/build-ios-ipa.sh
```

Output lands in `build/ios-ipa/TAVRO-<version>-iOS-unsigned.ipa`. The
script verifies the built version, bundle identifier, nested-framework
bundle ids, and that the app is genuinely unsigned before packaging.

## CI

The workflow that runs this on a macOS runner is prepared at
`docs/ios-ipa-workflow.yml`. It is inert there: it must be moved to
`.github/workflows/ios-ipa.yml` (the connected GitHub App cannot write
workflow files) before any IPA proof exists. Until a macOS run is green,
nothing about the IPA is verified — local checks only cover the Kotlin
common code, script syntax, and file formats.

## Deliberately not here yet

Compose Multiplatform UI, player bridge, widget/Live Activity targets,
signed builds, entitlements/capabilities, real icon artwork (the build
script generates a placeholder 1024px icon when none is present), and the
sideload store source. Each lands with the phase that needs it.
