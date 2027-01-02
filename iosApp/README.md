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
| `UIBackgroundModes: audio` | **Main-player** playback continuing backgrounded/locked (foreground media-playback service). Hero trailers never play in the background; PiP is parked for the MVP (below). No fetch/processing: downloads are parked for the iOS MVP |
| `NSAppTransportSecurity` arbitrary loads | User/plugin-supplied media sources stream over plain HTTP (Android `usesCleartextTraffic=true`); per-domain exceptions are impossible for arbitrary sources |
| `ITSAppUsesNonExemptEncryption: false` | Standard HTTPS only; avoids the export-compliance prompt on every future upload |
| `tavro://` URL scheme | Reserved from day one for auth/deep links; routing lands with the real UI |

Deliberately not declared: camera, microphone, location, contacts,
Bluetooth (no such Android feature), notifications (runtime permission,
no plist key), file sharing/document browser (with the downloads
feature, if ever), Live Activities (parked). Still open: if local-network
discovery uses Bonjour, `NSBonjourServices` needs the exact service types
from the discovery implementation — do not invent them here.

## Privacy manifest (draft)

`iosApp/PrivacyInfo.xcprivacy` is bundled as a draft: no tracking, no
collected data types (the shell collects nothing; the finished app's
source/account traffic needs a submission-time audit), and the two
required-reason categories the shell + shared layer are expected to touch
— UserDefaults `CA92.1` (own-app preferences) and file timestamp `C617.1`
(cache files in the app container). System-boot-time, disk-space and
active-keyboard categories are deliberately not declared until code uses
them. Sideloading does not need the manifest; before any App Store
submission it must be re-audited, including a manifest for every embedded
framework/SDK. The IPA build script verifies the file lands in the bundle.

## Player surface host (skeleton, engine is the player team's)

`iosApp/PlayerHost/` is the shell half of playback; the engine itself is
built separately and implements the `PlayerSurfaceEngine` protocol:

- `PlayerSurfaceHost.swift` — host view + SwiftUI wrapper. Every attach
  carries a generation token (stale callbacks are ignored), detach is
  synchronous and idempotent (rendering stops before the view can
  dealloc), detach is not player release, and rendering is gated on
  window visibility + scene activity (no GPU work in the background).
- `PlaybackSessionCoordinator.swift` — the single owner of the audio
  session and scene-phase policy. Muted hero never activates the session
  (other apps' audio untouched, no now-playing); unmuted hero ducks other
  audio; main player owns now-playing/background audio. Scene background
  stops rendering and pauses hero; main audio continues. Interruption and
  output-device-loss are forwarded to playback glue as callbacks.
- Capabilities in one place (`PlayerShellCapabilities`): PiP `false` for
  the MVP (the engine's own render layer cannot feed
  `AVPictureInPictureController`; UI must hide the affordance, not show a
  dead button), background audio main-only, hero background audio never.

Open owner decision recorded in the coordinator: whether an unmuted hero
should respect the silent switch (current skeleton uses `.playback`,
which ignores it).

## Building an unsigned IPA

On macOS with Xcode and JDK 17:

```sh
bash scripts/build-ios-ipa.sh          # Release, version from Version.xcconfig
IOS_CONFIGURATION=Debug bash scripts/build-ios-ipa.sh
```

Output lands in `build/ios-ipa/TAVRO-<version>-iOS-unsigned.ipa`. The
script verifies the built version, bundle identifier, nested-framework
bundle ids, the 1024px icon, the bundled privacy manifest, the
background-audio declaration, and that the app is genuinely unsigned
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

Compose Multiplatform UI, the player engine itself (only its host/lifecycle
skeleton is here), widget/Live Activity targets, signed builds,
entitlements/capabilities, and committed icon/launch-logo artwork
(build-time derivation above covers the icon). Each lands with the phase
that needs it.
