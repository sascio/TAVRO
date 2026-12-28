# TAVRO iOS shell (skeleton)

SwiftUI shell that embeds the static `TavroShared` Kotlin framework from
`:shared` and shows a placeholder screen rendered from common Kotlin
(`TavroShell`). This exists to prove the unsigned IPA pipeline end to end
while the real UI conversion is still ahead — it is not the iOS app yet.
The shell chrome around that placeholder (icon, launch screen,
permissions, sideload source) is being prepared for the real app now so
the UI conversion lands into a finished shell.

## Layout

- `iosApp/` — SwiftUI app target (host only; no feature UI in Swift).
- `Configuration/Config.xcconfig` — product name and bundle identifier
  (`com.tavro.app`, matching Android). `TEAM_ID` stays empty: CI builds
  unsigned and sideload tools re-sign with the user's Apple ID.
- `Configuration/Version.xcconfig` — marketing version / build number.
- The Xcode Run Script phase runs
  `./gradlew :shared:embedAndSignAppleFrameworkForXcode`, which builds the
  Kotlin framework for the active configuration/SDK and embeds it.

## App icon

The asset catalog expects `AppIcon.appiconset/app-icon-1024.png`
(1024×1024, opaque). No 1024px master artwork exists yet — the
highest-resolution source in the repo is the 512px Android Play Store
icon (`app/src/main/ic_launcher-playstore.png`) — and binary files cannot
currently be pushed through the GitHub connector route. So
`scripts/build-ios-ipa.sh` derives the 1024px icon from the real Android
artwork at build time (`scripts/generate-ios-app-icon.py`, Pillow;
macOS `sips` upscale as fallback) and fails the build if the result is
not exactly 1024×1024. The mark is flat red-on-black, so the generator
reconstructs it from a coverage mask and the edges stay crisp instead of
going soft like a plain 2× upscale.

When real master artwork (or a binary push route) exists: generate or
drop the file at the path above, commit it, and the build script will
prefer the committed icon automatically; the generator can then be
deleted.

## Launch screen

Colour-only `UILaunchScreen` in velvet-black (`LaunchBackground` =
Android `@color/velvet_black` `#0A0C0F`, the Android splash background),
and the placeholder screen uses the same colour, so launch → first frame
does not flash. A centred logo (`UIImageName` in the launch-screen dict)
needs a transparent logo asset committed — same binary-push blocker as
the icon — and the current Android splash is blank velvet too, so
colour-only is parity for now.

## Permissions (Info.plist)

Audited against the Android manifest/features; only what a real feature
needs is declared, nothing speculative:

| iOS declaration | Why (Android equivalent) |
|---|---|
| `NSLocalNetworkUsageDescription` | Media servers/devices on the same Wi-Fi (`ACCESS_WIFI_STATE` / multicast) |
| `NSPhotoLibraryUsageDescription` | Custom profile photo picking (`GetContent` in onboarding/profile). Read-only; no add-to-library key, TAVRO never saves into Photos |
| `UIBackgroundModes: audio` | Playback continuing backgrounded/locked (foreground media-playback service + PiP). No fetch/processing: downloads are parked for the iOS MVP |
| `NSAppTransportSecurity` arbitrary loads | User/plugin-supplied media sources stream over plain HTTP (Android `usesCleartextTraffic=true`); per-domain exceptions are impossible for arbitrary sources |
| `ITSAppUsesNonExemptEncryption: false` | Standard HTTPS only; avoids the export-compliance prompt on every future upload |
| `tavro://` URL scheme | Reserved from day one for auth/deep links; routing lands with the real UI |

Deliberately not declared: camera, microphone, location, contacts,
Bluetooth (no such Android feature), notifications (runtime permission,
no plist key), file sharing/document browser (with the downloads
feature, if ever), Live Activities (parked). Still open: if local-network
discovery uses Bonjour, `NSBonjourServices` needs the exact service types
from the discovery implementation — do not invent them here. A
`PrivacyInfo.xcprivacy` manifest is also still owed before any App Store
submission (required-reason APIs depend on the storage layer's final
shape); sideloading does not need it.

## Building an unsigned IPA

On macOS with Xcode and JDK 17:

```sh
bash scripts/build-ios-ipa.sh          # Release, version from Version.xcconfig
IOS_CONFIGURATION=Debug bash scripts/build-ios-ipa.sh
```

Output lands in `build/ios-ipa/TAVRO-<version>-iOS-unsigned.ipa`. The
script verifies the built version, bundle identifier, nested-framework
bundle ids, the 1024px icon, and that the app is genuinely unsigned
before packaging.

## CI

`.github/workflows/ios-ipa.yml` is the single source of truth for the IPA
workflow (path-filtered to iOS-touching changes, plus manual dispatch).
The old `docs/ios-ipa-workflow.yml` copy was deleted so the two cannot
drift; edit the workflow in place (browser route — the connected GitHub
App cannot write under `.github/workflows/`). It has two jobs: the
unsigned IPA build and the shared iOS simulator tests, with a gate job
requiring both. The unsigned IPA pipeline has produced an IPA artifact;
the simulator-tests job still needs a green rerun before it counts as
verified, and nothing here is device-verified until the IPA is sideloaded
and opened on a real iPhone.

## Sideload source (draft, no version yet)

`store.json` at the repo root is the AltStore/SideStore source draft. Its
`versions` list is intentionally empty: no GitHub Release carries the IPA
yet, and a placeholder entry (invented URL, size 0) would make AltStore
offer an install that fails. When the first release with the IPA asset
is published, add the real entry with:

```sh
python3 scripts/update-store-json.py \
    --version 1.0.0 --build 1 \
    --ipa TAVRO-1.0.0-iOS-unsigned.ipa \
    --download-url https://github.com/sascio/TAVRO/releases/download/v1.0.0/TAVRO-1.0.0-iOS-unsigned.ipa \
    --date <release-date-ISO-8601>
```

The script reads the exact byte size from the IPA and refuses
placeholder-looking input. `iconURL` points at the real Android icon on
`main` (the only icon file that exists there today); switch it to the
committed 1024px iOS icon once that lands on `main`. Until a version
entry exists, install test IPAs directly from the CI artifact through
AltStore/SideStore instead of adding the source.

## Deliberately not here yet

Compose Multiplatform UI, player bridge, widget/Live Activity targets,
signed builds, entitlements/capabilities, committed icon/launch-logo
artwork (build-time derivation above covers the icon), and the privacy
manifest. Each lands with the phase that needs it.
