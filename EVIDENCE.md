# TAVRO — Verification Evidence

All evidence below comes from real runs on GitHub Actions in
[`sascio/TAVRO`](https://github.com/sascio/TAVRO). Nothing here is assumed or
simulated; environment-blocked items are listed explicitly at the end and are
tracked in `BLOCKERS.md`.

## 1. Debug build + full test suite

| Item | Value |
|---|---|
| CI run | [`48328366828`](https://github.com/sascio/TAVRO/actions/runs/48328366828) (pull request), repeated green on `main`: `48330672257`, `48333373993` |
| Result | **112 test suites · 762 tests · 0 failures · 0 errors** (evidence annotation emitted by the workflow from the JUnit XML files) |
| Coverage split | `core` 37 suites / 266 tests · `app` 75 suites / 496 tests (incl. Robolectric + Compose simulations of API 26–36) |
| Artifact | `tavro-debug-apk` (APK built by `assembleDebug` after tests pass) |
| Workflow | `.github/workflows/ci.yml` — runs `testDebugUnitTest` **and** `test` (core), fails the job on any test failure, emits per-suite failure annotations, uploads the debug APK |

## 2. Release build (R8 / minified / resource-shrunk)

| Item | Value |
|---|---|
| Release runs | `48335716062` (workflow_dispatch) ✅ and `48338146802` (tag `v1.0.0`) ✅ |
| Result | unit tests green + **`assembleRelease` green** (R8 keep-rules, resource shrinking, signed-with-debug release build pass) |
| Artifact | `tavro-release-apk` |
| GitHub Release | **TAVRO v1.0.0** with `app-release.apk` attached — consumed by the in-app updater (any `.apk` asset) |

## 3. Structural parity (`python3 verify_migration.py`)

- **458** Kotlin files: package declaration matches path for `com.tavro.*`
- **2,874** `com.tavro.*` imports checked — all file-path imports resolve;
  remaining script warnings are top-level members, generated `R`/`BuildConfig`,
  and wildcard imports (cross-checked separately with a receiver-aware checker:
  all accounted for)
- **65** XML + **3** JSON files parse
- **0** non-allowlisted `Euthopiar`/`euthopiar` branding lines (allowlist =
  preserved external hosts, `agent=Euthopiar` API requirement, and upstream
  license/attribution names)
- **0** occurrences of `tavro-vault`/`tavro-gifts` (all13 original
  `euthopiar-vault` fragments restored, including the `TmdbBridge.isVaultUrl`
  runtime matcher and `FetchBridge` regexes)

## 4. Identity spot-checks (from the green runs)

- `applicationId com.tavro.app`, versionCode 1 / versionName 1.0.0
- Splash/ignition wordmark "TAVRO" renders without crash (the
  `Android10CompatibilityTest` ignition test — which was failing on the
  upstream 9-letter hardcoded path slicing — now passes on API 29)
- Trakt redirect URI `https://sascio.github.io/TAVRO/auth/trakt/` asserted in
  `TraktAndDebridTest`
- Engine base64 assertion `SGVsbG8gVEFWUk8gRW5naW5lIQ==` ("Hello TAVRO
  Engine!") asserted in `JsBindingsPolyfillTest`

## 5. Honest skips (inherited upstream environment dependencies)

These tests are **skipped via JUnit assumptions** when their upstream
environmental prerequisites are missing (documented in `BLOCKERS.md` §8) —
they are not counted as failures and not counted as verified:

- `StreamingPlaybackRegressionTest` (2 tests) — reads a `scratch/` fixture that
  upstream never committed (git-ignored, absolute Windows path).
- `SequentialStreamManagerTest.readAt_…WithoutContentLength` — requires
  `cdn.example.com` to resolve (upstream's DNS environment).

## 6. NOT yet verified (requires environment not available here)

- Physical Android device/emulator install + tap-through (`BLOCKERS.md` §Device verification)
- Android TV two-device pairing (`BLOCKERS.md` §TV verification)
- Live Trakt/Simkl OAuth round-trips (needs real client registrations, `BLOCKERS.md` §1)
- Play Store assetlinks.json for gift worker (`BLOCKERS.md` §3)
