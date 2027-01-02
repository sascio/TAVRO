# Playlist detail + add-to-playlist contract (expert GC, round47, sascio)

Head b8e3e73 per task, plain-reading local tree (purana checkout,
read-only). Compile UNVERIFIED. Unwired: nothing composes these
until a caller does; shell/entry/DI/LibrarySlotAssembly untouched.
FZ census slice #3: shipped PlaylistDetailView 657L +
AddToPlaylistSheet 51L = 708L.

## Binding

- `PlaylistDetailView(playlist, historyMap, onBack, onResumeAll,
  onDownloadAll, onPlayItem, onDeletePlaylist?, onRemoveItem?, ...)`
  — shipped shape, except history is the projection below and
  `onPlayItem` hands that projection back. Caller (LibraryScreen
  equivalent) owns selection state, resume/download/play routing,
  delete/remove execution and last-played bookkeeping, exactly as
  shipped :app LibraryScreen does today.
- `AddToPlaylistSheet(<shipped params>, onDismiss, onPlaylistAction?,
  host)` — builds `AddToPlaylistSheetInput(request, onDismiss,
  onPlaylistAction)` with `request.initialScreen =
  SheetScreen.ADD_TO_PLAYLIST` and calls the caller `host(input,
  modifier, hazeState)`. Shipped delegate target
  MediaDetailsActionSheet host is held/absent in commonMain (it
  resolves the playlist repository internally); when that host lands
  with caller-resolved playlist callbacks, bind it as `host` with no
  call-site change beyond supplying it.

## Caller seams (no repository / getInstance)

| Seam | Caller supplies |
|---|---|
| historyMap | `Map<mediaId, PlaylistHistoryInfo>` (completed/position/duration/season/episode only; no row id, profile, provider, episode data read) |
| resume/download/play | callbacks; first-unfinished pick, media routing, snackbar stay caller-side |
| delete/remove | optional callbacks by playlist id / item uniqueKey; null or system playlist hides overflow/long-press (pure gates `playlistCanDelete/playlistCanRemoveItem`) |
| add-to-playlist host | whole sheet host composable; playlist list/mutations/create stay caller-side |
| haze/backdrop | optional pass-through, as shipped |

## Derivations (pure, tested)

`playlistPosters` (backdrop-or-poster, first 4),
`playlistTotalRemainingMinutes` + `formatPlaylistRemainingTime`
(50m series / duration-or-110m movie fallback, completed excluded,
overrun clamped), `playlistAllCompleted`/`playlistResumeLabel`
(Resume all vs Replay all), `playlistRowState` (progress, shipped
>5s or >2% in-progress threshold, remaining label, Continue/
Completed/Not started sub-line), `addToPlaylistRequest/Input`
builders.

## Strings (shared composeResources values/strings.xml verified)

Bound via Res.string, present 7/7: `library_delete_playlist_title`,
`library_delete_playlist_message`, `library_action_delete`,
`library_action_remove`, `action_cancel`, `library_titles_one`,
`library_titles_many`. Delta: resource delete-message ends "cannot
be recovered" (PlaylistsTab precedent); shipped detail hardcoded
"cannot be undone".
Shipped literals kept verbatim, no shared key yet (i18n follow-up,
do not invent keys in this slice): Resume all / Replay all /
Download all (`details_download_all` is "Download All", case
differs), Remove from Playlist? + message, Delete playlist,
This playlist is empty + subtitle, Finished / Continue /
Completed / Not started, "Xm left" / "Xh Ym left" formats,
Go back / Back / More options labels.

## Deltas vs shipped

- BackHandler -> landed `PlatformBackHandler` expect.
- LibraryGlassBack/OverflowButton still absent in commonMain
  (Expert H held extraction); private wrappers reproduce shipped
  bodies over landed HeaderGlassActionButton +
  liquidButtonIconMotion. Delete wrappers when extraction lands —
  do not land both as public.
- `durationMinutes` on AddToPlaylistSheet: shipped accepts and
  drops it; request carries it, host may ignore.
- Unused shipped imports pruned; layout/motion/tokens verbatim.

Held throughout: gifts, stream models, entry install/DI, secret
side, draft_* never bound. Name: sascio only.
