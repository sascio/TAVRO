# TavroApp Shell Swap — GATED prep (sascio)

Expert DK round 28, head d390a7a (PR #40 draft). Compile/device
UNVERIFIED. **Nothing here is wired**: `TavroApp()` is still the
entry-proof tab shell, `ContentView` still carries the HeroProof
placeholder + toggle, and the Swift `LicenceView` is still the only
reachable licences surface. Distribution remains NO-GO.

## What landed-prep exists now (unwired)

- `shared/.../ui/TavroAppShell.kt` — real shell with caller-resolved
  slots (`home/search/discover/library/profile/overlay`), hoisted
  tab + navbar-visibility state, landed `PRIMARY_PILL_TABS` pill bar,
  honest "Not wired yet" EmptyState for a null slot. No entry
  install, no DI (S6a held), no secret access, no
  GiftModels/StreamModels/`draft_*`.
- `shared/.../ui/licences/LicenceSheetCommon.kt` — commonMain
  licences sheet + catalogue. MPVKit LGPL notice is an explicit
  first entry (the CMP About dialog drops it); all six required
  bundled `Licences/` texts are covered; full text is
  caller-resolved (`loadLicenceText`) so it cannot drift from the
  shipped files, and unverified entries stay marked unverified.
- `TavroAppShellTest` pins slot resolution + catalogue coverage.

## Swap sequence (do not reorder; DG gate steps still govern)

1. sascio device hero-proof decision (confirm or retire) — until
   then the toggle stays; this prep does not touch it.
2. Wire `loadLicenceText` to the bundled `Licences/` texts and prove
   on device that the CMP sheet opens all six (DG step 2). About
   page row should then open this sheet instead of its
   Android-shaped dialog list.
3. Compose real screens into the shell slots (caller owns nav/state;
   settings via `SettingsRootAssembly` slots, profile slot reaches
   settings/About/licences). Null slots must be gone for every
   primary tab before calling it the real app.
4. Entry-install gate decided separately (held: entry install,
   DI S6a, secret migration, GiftModels, StreamModels, `draft_*`).
   The shell swap must not smuggle any of these in.
5. Only then: `TavroApp()` becomes a thin wrapper over
   `TavroAppShell` (delete entry-proof body + duplicated colour
   scheme), and `ContentView.swift` swaps to the prepared
   placeholder-free host (`ContentView.real-app.swift.txt`),
   deciding PlayerHost/PlayerSurfaceHost fate in the same change.
6. Exact-head CI green (incl. Unsigned IPA) + device checklist on
   that exact IPA. `--strict-real-app` preflight must stop listing
   the entry-proof-shell / licences-only-in-placeholder blockers;
   licence strict gates + sascio release decision still apply.
