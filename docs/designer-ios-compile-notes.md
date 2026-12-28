# Designer notes: theme tokens + glass spike iOS compile status

Date: 2026-12-29. Branch: `kmp/designer-ui-conversion` (base
`kmp/theme-tokens`). Nothing merged. The UI, UX, features and functions
stay TAVRO's own; outside references are only for the underlying
structure, never for UI or branding.

## Theme tokens (`kmp/theme-tokens`, draft PR #33)

- The branch already carries `.github/workflows/ios-spike.yml`, but its
  triggers are push to `spike/ios-kmp-shared` and pull requests targeting
  `main` / `feature/hero-trailer-playback`. PR #33 targets
  `spike/ios-kmp-shared`, so it gets no iOS check (status checks: 0).
  The tokens therefore have no iOS compile proof yet.
- `docs/theme-tokens-ios-compile-workflow.yml` (this branch) is the same
  workflow with the push trigger widened to `kmp/theme-tokens` and
  `kmp/designer-ui-conversion` plus path filters. Job steps unchanged:
  `:shared:compileKotlinIosArm64` and `:shared:iosSimulatorArm64Test`
  on macOS, `:shared:testDebugUnitTest` on Ubuntu.
- Workflow files cannot be pushed through the connected GitHub App.
  Apply via a browser session by replacing
  `.github/workflows/ios-spike.yml` with that docs copy, then delete
  the docs copy so the two cannot drift.
- Verified so far: tokens compile on the JVM with the Kotlin 2.0.21
  compiler (re-run 2026-12-29, no platform imports in the token
  sources); the 15 token tests passed on the JVM in the previous
  round. iOS compile, simulator render and device behaviour are not
  verified.

## Glass spike (`spike/haze-video-ios`)

- JVM/Skia offscreen render proof exists from the earlier round; that
  is not an iOS screenshot.
- The workflow now present at `.github/workflows/haze-glass-spike.yml`
  on that branch does not match the spike module: it runs
  `scripts/build-haze-glass-spike.sh` for a standalone Swift app, and
  neither the script nor such an app exists on the branch. A run of
  that workflow would fail on the missing script — that is a workflow
  mismatch, not a code failure and not a runner failure.
- The correct workflow for the module is already on that branch at
  `docs/haze-glass-spike-workflow.yml`: macOS job
  `:glass-spike:compileKotlinIosArm64` +
  `:glass-spike:iosSimulatorArm64Test`, Ubuntu job
  `:glass-spike:jvmTest` render. Replace the `.github/workflows/`
  file with that copy via a browser session, then re-run. Until that
  macOS job is green, iOS compile of the glass spike is not proven.

## UI conversion order

The screen-by-screen conversion order for the MVP screens (Splash,
Settings root + Appearance, Library, Profile, Search, Home, Details),
the mechanical-move batches, the material-icons plan (82 files) and
the LocalContext seam plan (85 files) are recorded in the project
notes (`designer-ui-conversion-order.md`). Conversion starts only
after the Compose Multiplatform toolchain lands in the catalog; the
theme adapter is built on the tokens from `kmp/theme-tokens`.
