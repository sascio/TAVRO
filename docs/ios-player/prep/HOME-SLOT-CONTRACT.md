# Home Slot Contract (expert DY round31, sascio)

Head 93772d2, PR #40 draft. Staged unwired; compile UNVERIFIED.
Feeder: `TavroAppShellSlots(home = homeShellSlot(...))` — shell/entry
construction stays caller-side at the gated swap.

| Seam | Landed piece | Caller resolves |
|---|---|---|
| Rows | `ContentRow` (+ its `SectionHeader` + `rememberLocalizedCatalogHeader`) | `HomeRowEntry(key, row, onSeeAllClick)` list, already deduped (`HomeCatalogDedupe` caller-side); keys are caller's, assembly reads no row/item identity |
| Header | `TavroStickyHeaderBar` (glass fraction from feed scroll) | `headerContent` chrome, haze/liquid controllers, pixel banner key/content (default empty) |
| States | `EmptyState` / `ErrorState` / progress indicator | `isLoading`, `errorMessage`, `onRetry`, `emptyMessage`, optional `loadingSlot` |
| Clicks | `ContentRow` callbacks | `onItemClick`, `onItemLongClick`, `sectionLabelStyle` |
| Unlanded pieces | — | `heroSlot` (hero/continue-watching/top-10), `footerSlot` |

Feed precedence: content (rows or hero) > error > loading > empty,
so refresh/partial failure never blanks a populated home. Duplicate
caller keys: first wins, rest dropped (LazyColumn key safety).

Caller-owned remainder at swap: catalog fetch/VM binding, dedupe,
hero composition, header chrome (search/profile entry), navbar
clearance for the feed bottom, entry install. Held untouched:
GiftModels, StreamModels, entry install, DI S6a, secret, draft_*.
