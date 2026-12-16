# Search & Source Selection Parity — TAVRO vs Euthopiar `e5dbeeb` (v1.8.1)

Rebuilt 2026-12-09 from byte-level evidence (the original parity doc was lost in a prior
workspace reset; every claim below was re-proven against the trees in this checkout).

- **Baseline**: upstream `TheARCreactorGUY/Euthopiar` @ `e5dbeeb` — the v1.8.1 tag, zero newer
  commits upstream. Ref paths resolve through `git ls-tree -r --name-only e5dbeeb`
  (`com/euthopiar/…`); TAVRO uses `com/tavro/…`.
- **Method**: full function bodies extracted from both trees with a python brace matcher and
  compared byte-for-byte. "IDENTICAL" = the extracted strings are byte-equal.

## 1. Search pipeline — capability table

| Capability | TAVRO site | Evidence vs `e5dbeeb` | Verdict |
|---|---|---|---|
| Query normalization + result dedup | `deduplicateSearchResults`, `normalizeSearchTitle` | extracted bodies byte-equal | IDENTICAL |
| One-shot search | `ProviderRepository.search` :250 | byte-equal | IDENTICAL |
| Two-phase progressive refinement | `searchGlobalProgressive` :273, `launchTmdbGlobalSearch` :299, `launchSecondaryGlobalSearches` :311 | byte-equal (mock seam `metadataClientFactory()` preserved in both) | IDENTICAL |
| Debounce / cancellation | `SearchViewModel` | 11/11 behavior checks (debounce window, cancel-on-retype, cancel-on-dispose, retry, cancel-on-new-submit) | IDENTICAL |
| Global ranking | `SearchRanking.kt` | 56-line TAVRO-only superset (stable ordering + dedup keys) | TAVRO superset |
| Alternate titles / diacritics | `MediaItem.altTitles` :42, `SearchRanking` | ref has no alt-title search path (grep EMPTY) | TAVRO superset |
| Recent-search suggestions | per-profile `recentSearches`, case-insensitive dedup, cap 10 | same semantics both trees | IDENTICAL |
| Pagination | — | `loadMore\|nextPage\|hasMore\|perPage` greps EMPTY in both trees; the only `skip=` (`HomeCatalogDefinitions.kt:27`) is never invoked by search | IDENTICAL — neither tree paginates |
| Search error isolation | provider-throw path + `globalSearch_oneProviderThrowingDoesNotKillTheOthers` | same isolation design both trees | IDENTICAL |
| Profile isolation | recent searches & settings keyed per profile | identical keying | IDENTICAL |
| Details navigation | `getDetails` :402/:944 | ref has no anilist/mal branch | TAVRO superset (D4) |

## 2. Source selection — capability table

| Capability | Evidence | Verdict |
|---|---|---|
| Provider set | `OFFICIAL_TAVRO_REPO_URL` (`PluginModels.kt:43`) byte-equals ref's `OFFICIAL_EUTHOPIAR_REPO_URL` = `https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json`; `PluginRegistry`, `PluginRepositoryService` byte-equal; `defaultPlugins()` = `emptyList()` both | IDENTICAL |
| Streaming parser | `StreamParserAndSortingTest` 19/19 funs, bodies identical | IDENTICAL |
| Stream sorting / dedup | `getStreamLinks` extracted body byte-equal | IDENTICAL |
| Quality filters | same quality-band code both trees | IDENTICAL |
| Badges | TAVRO dynamic `BadgeConfigRepository` + `QualityBadges` (ref has only static `MetadataBadges.kt`/`OfflineBadge.kt`) | TAVRO superset — see `docs/BADGE_CONFIG.md` |
| Playback handoff | `ExternalPlaybackHelper.kt` normalized diff 0 vs `e5dbeeb` | IDENTICAL |
| Timeouts | 6,000 ms TMDB / 3,500 ms plugin / 4,000 ms addon / 4,500 ms global secondary cap — constants byte-equal (`ProviderRepository.kt:20-23`) | IDENTICAL |
| Official-repo pin | value byte-equal to ref (both point at TheARCreactorGUY/Plugins) | IDENTICAL |

## 3. The four documented differences — locked verdicts

### D1 — Progressive refinement vs page cursors → **identical, no gap**

Byte-proof: `search`, `searchGlobalProgressive`, `launchTmdbGlobalSearch`,
`launchSecondaryGlobalSearches`, `buildCatalogUrl`, `deduplicateSearchResults` are all
byte-equal. Pagination greps (`loadMore`, `nextPage`, `hasMore`, `perPage`) are EMPTY in both
trees; the sole `skip=` occurrence (`HomeCatalogDefinitions.kt:27`) is never called by the
search path. Both trees therefore implement the same two-phase `isRefining` snapshot flow and
neither has page cursors. Nothing to implement, no gap to close.
Regression: **`ProgressiveSearchEmissionTest`** (new) pins first emission `isRefining=true`
(TMDB-only) and final emission `isRefining=false` (merged with slow-provider results).

### D2 — Provider set / official repository → **identical, no gap**

`OFFICIAL_TAVRO_REPO_URL` is byte-identical to ref's `OFFICIAL_EUTHOPIAR_REPO_URL` (the const
was renamed, not its value — both pin the same shared community repo manifest).
`PluginRegistry`, `defaultPlugins()` (= `emptyList()`), and `PluginRepositoryService` are
byte-equal; no alias constants exist elsewhere (grep exit 1).
Regression: **`OfficialRepoIdentityTest`** (new) pins the exact URL string, the
case-insensitive `isOfficialTavroRepo` predicate, and the empty default plugin set.

### D3 — Stale-results notice → **TAVRO superset, keep**

`StaleResultsNotice`/`StaleDataTracker` have no counterpart in `e5dbeeb` (grep EMPTY in the
ref tree). TAVRO call sites: `SearchViewModel` :116/:303/:307, `MediaDetailsViewModel`
:226-238/:316/:319, `TmdbBridge` marks :2823/:2940/:3701/:3769 with disk-fallback reads in
`searchMulti`. Tests: `StaleDataTrackerTest` (5 funs) + `SearchViewModelTest`
`staleQueryDoesNotOverwriteNewerResults` (:558, 500 ms delay-driven).
Behavior: when a global search partially fails or lands after a newer query, TAVRO serves the
last good memory/disk results behind a "stale" notice instead of an empty or clobbered list.
Classification: intentional TAVRO-only resilience feature — no ref behavior is lost.

### D4 — AniList rec-rail + honest details fallback → **TAVRO superset, keep (+ defect fix)**

- Ref `getDetails` has **no** anilist/mal branch (the only `anilist:` occurrence in ref
  `ProviderRepository.kt` is the shared `knownPrefixes` check at :391).
- Ref `MediaDetail` has no `anilistScore`/`anilistBanner`/`anilistDescription`/
  `anilistRecommendations` fields (only `matchScore`).
- Ref `TmdbBridge` **does** contain the AniZip pre-resolve block and `inputAnilistId` parsing
  (10 occurrences) — byte-equal to TAVRO's — but no ref caller ever passes an `anilist:`/
  `mal:` id into `fetchEnrichedDetails`, so that code is dead upstream.
- TAVRO adds: `buildDetailRecommendations` (`MediaDetailsScreen.kt` :4309, `anilist:<id>`
  items at :4318), the `getDetails` anilist probe + honest fallback (:583-591), score chip
  (:2522), banner/backdrop plumbing, `en,ja,null` logo variants (P2), and the `EnrichedMetadata`
  anilist fields.

**Defect found & fixed in this mission (divergence vs ref):** `fetchEnrichedDetails`'s
`numericTmdbId` when-chain fell through `cleanBase.all { it.isDigit() } -> cleanBase` for
`anilist:<digits>`/`mal:<digits>` ids whenever the AniZip pre-resolve returned no TMDB
mapping — treating the *source* id as a TMDB id and opening an unrelated TMDB details page
(reachable from the rec-rail). Ref never reaches this branch because it passes no anilist ids.
Fix: guard inserted after the mapping branch — `inputMalId != null || inputAnilistId != null ->
return@withContext null` (plus `isNotBlank()` on the mapping branch) so an unmapped AniList/MAL
id falls through to the honest fallback instead of a wrong-entity TMDB page.
Regression: **`AniListDetailsFallbackTest`** (3 funs: unmapped → null + zero TMDB requests;
mapped → normal TMDB enrichment via the AniZip id; `getDetails` end-to-end honest page with
correct id/title/url/poster/year/synopsis and zero TMDB entity requests).

## 4. Test parity

| Check | Result |
|---|---|
| Missing ref test FILES | 0 — every `e5dbeeb` test file exists under the `com/tavro` tree |
| Missing ref test FUNS | only the P4 donation trio (popup removed with its tests); `testSupportTavroSettingsSearchIndexing` PRESENT (`PreferencesKeyMappingTest.kt` :242) |
| `SearchViewModelTest` | TAVRO 19 funs vs ref 12 (superset) |
| `StreamParserAndSortingTest` | 19/19, body-identical |
| Trakt/Simkl/OAuth | P4 (`4dc0987`) touched zero sync/oauth files; `TraktClient.REDIRECT_URI` anchor unchanged; `TraktAndDebridTest`, `OAuthCallbackTest`, `TrackerSyncOverlapTest`, `test_oauth_wiring.py` (22 funs) all present and covered by CI |
| Protected (untouched) | `GlobalSearchSpeedAndDedupTest` (3 funs), `PluginRegistryTest` (5 funs), `TmdbQuotaOptimizationTest` |
| Test files | 121 before this mission → 126 after (+5 new files below) |

### New regression tests added by this mission

| File | Module | Pins |
|---|---|---|
| `ProgressiveSearchEmissionTest.kt` | core | two-phase emission contract (D1) |
| `OfficialRepoIdentityTest.kt` | core | official-repo URL + predicate + empty default plugin set (D2) |
| `AniListDetailsFallbackTest.kt` | core | D4 defect fix + honest fallback end-to-end |
| `BadgeConfigRepositoryTest.kt` | app | badge override/reload/prime/fallback (see `BADGE_CONFIG.md`) |
| `PlayerSubtitleModeTest.kt` | app | subtitle auto/manual preference resolution |

## 5. Byte-proof appendix (extraction results)

| Function / file | Verdict | Detail |
|---|---|---|
| `search` :250 | IDENTICAL | byte-equal |
| `searchGlobalProgressive` :273 | IDENTICAL | byte-equal, including the `isRefining` emission order |
| `launchTmdbGlobalSearch` :299 | IDENTICAL | mock seam `metadataClientFactory()` preserved both |
| `launchSecondaryGlobalSearches` :311 | IDENTICAL | byte-equal |
| `buildCatalogUrl`, `deduplicateSearchResults` | IDENTICAL | byte-equal |
| `getStreamLinks` | IDENTICAL | byte-equal |
| `getProgressiveHomeRails` | IDENTICAL | byte-equal |
| `getHomeCatalog` :73 | IDENTICAL* | ref lacks only the `open` modifier |
| `searchMulti` :3671 | DIVERGES (superset) | + stale mark + stale-on-failure disk read |
| `fetchEnrichedDetails` | DIVERGES (superset + fix) | 33,548 → 32,093 chars; 59 diff lines all TAVRO supersets (`en,ja,null` ×2, `anilistIdSource`, animeEnrich hoist → 4 anilist fields, stale-on-failure disk read); `numericTmdbId` block byte-identical pre-fix → source-id guard added (D4) |
| `getDetails` :402/:944 | DIVERGES (superset) | 50-line anilist probe + honest fallback + tt-only addon fallthrough |
| `fetchAniListGraphQL` :1869 | TAVRO-only | shared transport into `AniListClient` (rate-limit / Retry-After / disk cache / stale fallback) |
| `SearchViewModel` | DIVERGES (superset) | 357 vs 346 lines, 11/11 behavior parity |
| `ExternalPlaybackHelper.kt` | IDENTICAL | normalized diff 0 |
| `OFFICIAL_*_REPO_URL` | IDENTICAL value | const renamed only |
