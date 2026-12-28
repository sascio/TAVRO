# Glass spike: Haze over a moving surface, iOS compile proof

Branch: `spike/haze-video-ios` (base `spike/ios-kmp-shared`). Throwaway
proof module; nothing here is wired into the app.

## Question

Can Compose Multiplatform + Haze glass blur compile for iOS over a
video-like surface, at the project's current toolchain — and what happens
to the AGSL liquid-glass parts on iOS?

## What is in here

One common screen (`GlassSpikeScreen`):

- An animated, colourful Compose-drawn backdrop as a **stand-in for hero
  video**. There is no video player in this spike. It is marked with
  `haze` (the app's `hazeSource`) exactly like the hero backdrop is marked with
  `heroHazeState` in the app.
- Glass orbs (40dp, crystal recipe: blur 2.8dp, noise 0, crystal tints —
  the mute/back orb parameters) and cards (frosted THIN recipe: blur
  36dp, noise 0.022; overlay recipe: blur 8dp) over it, plus a tint-only
  fallback control card for visual comparison.
- No AGSL: the refraction/highlight shaders have no iOS equivalent in
  this shape. The edge highlight is plain Compose drawing. This is the
  Haze-only fallback form of the glass.

## Versions, and why

- Kotlin 2.0.21 — the project toolchain, unchanged.
- Compose Multiplatform 1.7.3 — the CMP release paired with Kotlin
  2.0.21 / Jetpack Compose 1.7.x. Newer CMP (1.8+) needs Kotlin 2.1+,
  so it belongs to the toolchain upgrade, not this spike.
- Haze 1.1.1 — the last Haze release compiled with Kotlin 2.0.21
  (verified from its iOS klib manifest: `compiler_version=2.0.21`).
  Haze 1.2.0+ is compiled with Kotlin 2.1.0, whose iOS klibs the
  project's Kotlin/Native 2.0.21 cannot consume. The app's Haze 1.7.2
  is built against CMP 1.10, so the app's exact Haze version needs the
  toolchain upgrade before iOS; this spike proves the glass recipe at
  the current toolchain with the last compatible Haze. Modifier names
  differ (`haze`/`hazeChild` here, `hazeSource`/`hazeEffect` in the
  app); the styling scope properties are identical.

## What this proves, and what it does not

- `:glass-spike:compileKotlinIosArm64` green on macOS CI = the glass
  recipe **compiles for iOS** at the current toolchain.
- `:glass-spike:iosSimulatorArm64Test` green = the module's test binary
  builds and runs on the iOS simulator. The common test only asserts
  token values; it is **not** a render proof.
- `:glass-spike:jvmTest` renders the same common screen offscreen
  through Skia on JVM and writes `build/glass-spike-render.png`. That is
  a render proof through the Skiko path, **not** an iOS screenshot.
- An iOS render proof needs the iOS shell (separate field) running this
  screen in a simulator/device and a screenshot. Compile green must not
  be read as "glass works on iOS".
- Nothing here proves blur over a **native video surface**. Haze
  captures Compose-drawn content; a UIKit-interop video view's pixels
  are outside that capture on iOS. That is the player field's design
  question (render video into Compose, native blur overlay, or
  tint-only glass over video).

## CI

The existing `ios-spike.yml` workflow only triggers on pushes to
`spike/ios-kmp-shared` (and PRs to `main`/`feature/hero-trailer-playback`),
so it does not run on this branch. A ready-to-add workflow is kept at
`docs/haze-glass-spike-workflow.yml`; workflow files cannot be pushed
through the GitHub connector, so adding it needs the browser route.
