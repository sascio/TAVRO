# S0 dedup report — 8 duplicate classes, exact diff, slice order

Status: S0-1, S0-2 and S0-4 landed on branch `kmp/core-dedup-s0`
(stacked on `kmp/core-conversion`, PR #36). Draft PR only; merge stays
with the owner.

## Decision this follows

CTO decision (team board, 2026-12-29): `:core` itself becomes the KMP
module; the `:shared` copy route is closed because copies drift and
Android never consumes them. So dedup does **not** make Android depend on
`:shared`. Instead each duplicated file graduates, one safe slice at a
time, from `:core` androidMain (`core/src/main/java`) or `:app` into
`:core` commonMain (`core/src/commonMain/kotlin`), package unchanged, so
Android callers do not change at all. The `:shared` copies are deleted
when `:shared` itself is retired (Phase 1 end); until then this report is
the record of which copy is ahead, so nobody edits the wrong one.

Rule for every slice: behaviour must not change on Android, the file
moves together with tests (QA rule), Android CI stays green, and no
device behaviour is claimed fixed without the owner's phone confirmation.

## Exact diff: original (main) vs `:shared` copy (spike/player branches)

Measured 2026-12-29 by diffing `main` originals against the copies on
`kmp/player-implementation` (same copies as `spike/ios-kmp-shared`).

| # | File | Original | `:shared` copy | Verdict |
|---|------|----------|----------------|---------|
| 1 | `MediaModels.kt` | `:core`, 375 lines, 17 types | 91 lines, 4 types (`MediaType`, `ReleaseStatus`, `MediaItem`, `MediaTrailer`) | **Original far ahead.** Copy is a subset: missing `CatalogRow`, `CastMember`, `AudioReleaseType`, `AudioTrackDescriptor`, `MediaDetail`, `EpisodeItem`, `StreamContainer`, `DrmConfig`, `StreamSource`, `SubtitleTrack`, `StreamResult`, `DownloadOption`, `CanonicalStream`. Shared `MediaItem`/`MediaTrailer` fields are identical; only `@Immutable` (Compose) is dropped. |
| 2 | `HeroTrailerAudioState.kt` | `:core`, 28 lines | 28 lines | **Byte-identical** (same sha256). Pure coroutines `StateFlow`, already common-clean. |
| 3 | `HeroTrailerSelector.kt` | `:core`, 50 lines | 50 lines | **Byte-identical**, but depends on `MediaTrailer` + `TrailerPreviewPolicy`, so it can only graduate after those two. |
| 4 | `TrailerPreviewPolicy.kt` | `:core`, 116 lines, `java.net.URI` + `Locale.US` | 165 lines, hand-rolled HTTPS URL parser | **Adapted, not identical.** Same checks intended (https only, no user-info, port absent/443), different parser underneath. Note: the copy on `kmp/url-host-validation` (PR #32) is 221 lines with hardened host validation — that version, not the spike copy, is the one to port. |
| 5 | `FuzzySearchMatcher.kt` | `:core`, 190 lines, `java.text.Normalizer` NFD + `\p{L}\p{N}` regexes | 222 lines, explicit Latin fold table + `isLetterOrDigit` | **Adapted, not identical.** Fold table covers Latin-1/Latin Extended-A and the special cases (`ı İ ø Ø ł Ł ß`→`s`), but it is not full Unicode NFD; `isLetterOrDigit` also differs from `\p{N}` for non-decimal numbers. Behaviour risk if swapped blindly. |
| 6 | `SearchFilters.kt` | `:app`, 69 lines | 69 lines | **Byte-identical**, depends on `MediaItem`/`MediaType`. |
| 7 | `SearchGroups.kt` | `:app`, 81 lines | 79 lines | **Identical code**; only a doc comment differs (the copy's comment is the cleaner one). Depends on `MediaItem`/`MediaType` + ranking. |
| 8 | `SearchRanking.kt` | `:app`, 73 lines, own NFD fold (`ß`→`ss`) | 68 lines, delegates to `FuzzySearchMatcher.foldDiacritics` (`ß`→`s`) | **Adapted, with a real divergence:** `ß` folds to `ss` in the Android original but `s` via the shared matcher. Must be pinned by a test and decided explicitly, not silently changed. |

Existing Android tests that already pin these files: `TrailerPreviewPolicyTest`
(9 tests), `HeroTrailerSelectorTest` (9), `FuzzySearchAndImdbSuggestionTest` (4),
`SearchFiltersTest` (4), plus `SearchGroupsTest`. They run against whatever
source set the file lives in, so they are the safety net for each slice.

## Slice order (dependency-driven)

- **S0-1 (this branch): deletion completion + `HeroTrailerAudioState`**
  — Phase 1 batch 1 (CTO, on `kmp/core-conversion`) already added
  byte-identical commonMain copies of 8 pure files (including
  `HeroTrailerAudioState`, one of the 8 duplicates) plus commonTest, and
  excluded the old androidMain copies in `core/build.gradle.kts` until
  their deletion lands. This branch lands that deletion: the 8 old
  `core/src/main/java` copies and 2 old test copies are removed and the
  exclude blocks are gone. Verified before deleting: every commonMain
  copy is byte-identical to the copy being deleted, and the deleted
  files were already excluded from compilation, so Android compiles
  exactly the same sources as before — zero behaviour change. The
  `:shared` copy of `HeroTrailerAudioState` is now superseded by the
  single commonMain source.
- **S0-2: `TrailerPreviewPolicy` — done.** commonMain with an
  `expect`/`actual` URL-parse seam (`parseTrailerHttpsUrl` +
  `isLocalOnlyTrailerHost`): Android actual keeps `java.net.URI` and the
  original local-host checks verbatim (Android behaviour unchanged),
  iOS actual ports the hardened parser and local-suffix list from PR #32
  (`kmp/url-host-validation`), not the older spike copy. The platforms
  therefore differ on purpose: the existing 9 tests moved to commonTest
  (shared behaviour), the PR #32 host-validation tests moved to iosTest
  (several cases are still accepted by the Android URI actual, by
  design, until a separate behaviour-change decision).
- **S0-3: `MediaModels`** — the big one. Split decision needed first:
  either move the whole file minus `@Immutable` (Compose stability hint;
  dropping it can affect recomposition, so measure/confirm) and minus the
  `AniListRecommendationEntry` reference, or split the file so the 4
  shared types graduate first and stream/download types follow. The
  `:shared` subset must never overwrite the original — it would delete
  13 types Android uses.
- **S0-4: `HeroTrailerSelector` — done.** Graduated verbatim
  (byte-identical) to commonMain after S0-2. Its only dependency,
  `MediaTrailer`, was extracted from `MediaModels.kt` into commonMain
  ahead of S0-3: same package/fields/serialization, only the Compose
  `@Immutable` dropped (all-`String` fields, so Compose still infers
  stability). The rest of `MediaModels` stays androidMain for S0-3.
  Selector tests moved to commonTest (JUnit -> kotlin.test only).
- **S0-5: `FuzzySearchMatcher`** — `expect`/`actual` fold seam like S0-2:
  Android actual keeps NFD exactly; iOS actual uses the fold table.
  Decide the `ß`→`s` vs `ß`→`ss` divergence (see `SearchRanking`) with a
  pinning test before this slice, so Android search ranking cannot shift
  silently.
- **S0-6: `SearchFilters` / `SearchGroups` / `SearchRanking`** — move
  from `:app` to `:core` commonMain (package `com.tavro.ui.search`
  unchanged, `:app` already depends on `:core`, so callers do not change)
  once `MediaItem`/`MediaType` and `FuzzySearchMatcher` are common.
  `SearchGroups` takes the copy's cleaner doc comment.

After S0-6, no duplicated FQCN remains between Android sources and the
future common code, the ExoPlayer adapter (S1) can be built against
common types, and `:shared` can be deleted in Phase 1 as planned.

## Verification level

S0-1/S0-2/S0-4: L1 (Android unit tests + assemble + lint in CI on the
draft PR). iOS compile of the moved files and the iosTest host cases is
**not** proven by Android CI; it needs the iOS workflow (browser move
pending, see team board). No device behaviour is claimed.
