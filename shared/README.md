# TAVRO :shared (iOS KMP spike)

This module is a **spike**, not the finished iOS port. It proves one thing:
TAVRO's pure core logic compiles and tests as Kotlin Multiplatform common
code on iOS (`iosArm64`, `iosSimulatorArm64`) and Android, on the project's
existing Kotlin version, without touching the Android app.

## What is in here

Copies of the pure files, with `java.*` usages replaced by common-Kotlin
equivalents (each file notes its change):

| Shared file | Android original | Change |
|---|---|---|
| `core/model/MediaModels.kt` (subset) | `core/.../model/MediaModels.kt` | Compose `@Immutable` dropped; `MediaType`, `ReleaseStatus`, `MediaItem`, `MediaTrailer` only |
| `core/trailer/HeroTrailerSelector.kt` | same path in `:core` | none, already pure |
| `core/trailer/TrailerPreviewPolicy.kt` | same path in `:core` | `java.net.URI` replaced by a strict hand-rolled https URL parser with the same rules |
| `core/trailer/HeroTrailerAudioState.kt` | same path in `:core` | none, coroutines StateFlow is multiplatform |
| `core/util/FuzzySearchMatcher.kt` | same path in `:core` | `java.text.Normalizer` replaced by a Latin fold table + combining-mark stripping |
| `ui/search/SearchRanking.kt` | `app/.../ui/search/` | diacritic fold delegates to the shared fold table |
| `ui/search/SearchFilters.kt` | `app/.../ui/search/` | none, already pure |
| `ui/search/SearchGroups.kt` | `app/.../ui/search/` | none, already pure |

Tests in `commonTest` mirror the Android unit-test cases for trailer
selection/policy, fuzzy matching, and search filters/ranking/groups, and
run on both the iOS simulator and Android unit-test targets.

## Player API design (`com.tavro.player`)

`commonMain/kotlin/com/tavro/player/` holds the common player contract
(`TavroPlayer`, request/state/event models, capabilities, the DRM support
gate) plus a deterministic `FakeTavroPlayer`/`NoOpTavroPlayer` and contract
tests. It is design-only: no engine implementation lives here yet, and the
Android app does not consume it. The point is that home/details/player
screens can later convert once against this API while the Android engine
and the future iOS engine implement it behind platform surface bindings.
A plain `jvm()` target exists so the common code compiles and tests on the
JVM (`./gradlew :shared:jvmTest`) without an Android SDK or a Mac.

## What is deliberately not here

Everything Android-bound stays out of the spike: Media3 player, OkHttp
networking, Room/DataStore, Compose UI, downloads, Cast, Google sign-in,
the in-app updater, QuickJS/plugin engine wiring. The Android `:app` and
`:core` modules do not depend on `:shared` yet, so the Android build is
unaffected.

## Known spike shortcuts (fix in the conversion phase)

1. **Copies, not single source of truth.** The conversion must delete the
   `:core`/`app` originals and have Android consume `:shared`, or the two
   will drift.
2. **Diacritic folding is a table, not full Unicode NFD.** Replace with
   expect/actual platform decomposition for exact parity.
3. **URL parsing is hand-rolled.** Replace with a proper KMP URL type when
   the networking layer moves to Ktor.

## CI

`.github/workflows/ios-spike.yml` (prepared alongside this spike) runs on a
macOS runner: `:shared:iosSimulatorArm64Test` and
`:shared:compileKotlinIosArm64`, plus an Ubuntu job for
`:shared:testDebugUnitTest`. If that workflow file is not yet in the repo,
it is because the connected GitHub App cannot write under
`.github/workflows/`; the prepared file then lives at
`docs/ios-kmp-spike-workflow.yml` and needs to be moved into
`.github/workflows/ios-spike.yml` by hand (or via the signed-in browser)
before the iOS job can run.
