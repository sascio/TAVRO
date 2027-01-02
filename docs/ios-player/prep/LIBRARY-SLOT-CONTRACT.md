# Library slot contract (expert DQ, round30, sascio)

Head 8e76417 (PR #40 kmp/shared-integration, draft), plain-reading.
Compile UNVERIFIED. Entry install NOT bound; the feed is
caller-resolved and unwired until the gated shell swap.

## Landed feeders (commonMain)

| Section | Landed UI | Contract in LibrarySlotAssembly |
|---|---|---|
| Downloads | DownloadsLedgerTab (1236L) | LibraryDownloadsContract: list/storage/selection state + play/pause/resume/select/explore/media callbacks, optional clear-selection back binding, optional hoisted LazyListState |
| Saved | none — models only (LibraryItem/LibraryFilter/LibrarySortOrder in LibraryModels) | LibrarySavedContract: items/filter/sort + caller savedSlot (receives items pre-sorted by librarySortSavedItems); null slot = honest EmptyState placeholder |
| Playlist | PlaylistsTab (352L) + CreatePlaylistDialog | LibraryPlaylistsContract: playlists + select/delete callbacks, optional hoisted LazyGridState; onConfirmCreatePlaylist composes the landed create dialog, otherwise create taps pass through |

Section state is hoisted (selectedSection/onSectionSelected);
librarySectionForRoute maps downloads/library/<section> deep links
(unknown = null, caller keeps current section). Selector pills use
the landed LibrarySection labels + LibraryGlassPill. Header/footer
chrome is caller slots. libraryShellSlot(...) feeds
TavroAppShellSlots.library; constructing slots/shell stays caller-side.

## Still caller-owned at the gated swap

- Real download list/storage stats/selection persistence and every
  play/pause/resume action (rows pass through opaquely; no
  DownloadItem field is read by the assembly).
- Playlist persistence (create/delete/select destination).
- Saved tab UI itself, plus filter state changes; when SavedWallTab
  lands it binds through savedSlot with no assembly change.
- Identity/account chrome via headerSlot if wanted; nothing
  identity- or secret-bearing is read here.

Held throughout: GiftModels, StreamModels, entry install, DI S6a,
secret migration, draft_* never bound. Name: sascio only.
Next slot order (DN census): search, then home, then discover.
