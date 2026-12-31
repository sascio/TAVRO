# Saved tab contract (expert ES, round35, sascio)

Head 001caa6 (PR #40 kmp/shared-integration, draft), plain-reading.
Compile UNVERIFIED. Unwired: binds the DQ savedSlot only when a caller
composes it; shell/entry/DI untouched.

## Binding

`librarySavedTabContract(items, filter, sortOrder, caller)` returns a
DQ `LibrarySavedContract` with `savedSlot = savedTabSlot(caller)`.
DQ pre-sorts items (`librarySortSavedItems`); the wall does not
re-sort. Category filtering stays caller/VM-side (filter value is
hoisted); the wall owns only the shipped offline-only display filter.

## Caller seams (no identity)

| Seam | Caller supplies |
|---|---|
| offlineByKey | `Map<String, SavedOfflineInfo>` projection (state + bytes, keyed mediaId then id); no stream URL/headers/path/account |
| sort/filter/offline/selection | hoisted state + callbacks, plain ids |
| continueWatchingSlot | caller's own card composable; history/profile never read here; `continueWatchingOfflineOk` is its offline gate |
| explore/item click | callbacks; removal visual states by id; optional hoisted LazyGridState |

## Deltas vs shipped :app SavedWallTab

- Artwork recede: landed `QuietRecedeFrame` alpha/scale via
  graphicsLayer; held android `quietRecedeArtworkEffect`
  (blur/luma/saturation) NOT bound — merge it in its own slice.
- Offline badge re-rendered over the projection (same states/icons),
  instead of taking a full download row.
- `String.format` -> landed `formatOneDecimal`; `R.string` ->
  `Res.string` (all 17 strings present in composeResources).

Held throughout: GiftModels, StreamModels, entry install, DI S6a,
secret migration, draft_* never bound. Name: sascio only.
