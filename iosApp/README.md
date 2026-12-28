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

`.github/workflows/ios-ipa.yml` runs this on a macOS runner (path-filtered
to iOS-touching changes, plus manual dispatch). It has two jobs: the
unsigned IPA build and the shared iOS simulator tests, with a gate job
requiring both. The unsigned IPA pipeline has produced an IPA artifact;
the simulator-tests job still needs a green rerun before it counts as
verified, and nothing here is device-verified until the IPA is sideloaded
and opened on a real iPhone.

## Sideload source (draft)

`store.json` at the repo root is the AltStore/SideStore source draft. It
is not publishable yet: the version entry's `downloadURL`, `size`, and
`date` must be filled from the first GitHub Release that carries the IPA
asset, and `iconURL` must point at the real 1024px icon once that artwork
is committed. Until then, install test IPAs directly from the CI artifact
through AltStore/SideStore instead of adding the source.

## Deliberately not here yet

Compose Multiplatform UI, player bridge, widget/Live Activity targets,
signed builds, entitlements/capabilities, and real icon artwork (the
build script generates a placeholder 1024px icon when none is present).
Each lands with the phase that needs it.
