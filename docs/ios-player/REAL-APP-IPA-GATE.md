# Real-App IPA Gate — placeholder replace prep (sascio)

Expert DG round 27, head e285e93 (PR #40 draft). Compile/device
UNVERIFIED. **No distribution claim: distribution remains NO-GO**
(licence blockers in `LICENCE-NOTICES.md` /
`scripts/collect-licence-evidence.py --strict` are unchanged by this
doc). This gate is only about when the IPA stops being a shell/proof
build and becomes the real app.

## State at e285e93 (plain-read)

- CMP entry is landed: `ContentView` hosts
  `TavroIosEntry.shared.mainViewController()` full-screen.
- The placeholder is **not** gone: `HeroProofView` + the
  "Hero proof / CMP entry" toggle still sit on top of it, with
  `HeroProofConfig.videoUrl = ""` (empty, correct for repo sources).
- `TavroApp` is still the entry-proof tab shell (`EmptyState`,
  "TAVRO entry proof", local `remember` tab state). No real
  nav/home composition, no DI install — entry install is HELD
  (duplicate `tavro_settings` delegate; Keychain device check) and
  stays a separate gate. Nothing here binds it.
- The licences sheet (`LicenceView`: OpenSourceLicences + LGPL-3.0 +
  GPL-3.0 from `Licences/`) is reachable **only** through the
  placeholder. The CMP About page has its own licences dialog, but
  its list is Android-shaped (Compose/Media3/Haze/Coil/coroutines/
  OkHttp) and does **not** carry the MPVKit LGPL notice — swapping
  to it as-is would drop a required notice. Licences must move into
  CMP complete (all six shipped `Licences/` texts, or a CMP screen
  reading the same bundled files) before the placeholder goes.
- Version/store/icon sources are consistent: iOS 1.0.0 (1) =
  Android lineage 1.0.0 / versionCode 1; bundle `com.tavro.app`
  everywhere; store.json privacy strings match Info.plist verbatim;
  `versions: []` (no published IPA — honest, not a placeholder
  entry). AppIcon declares one universal 1024 slot; the PNG itself
  is not committed and is derived at build time from the 512px
  Android icon by `scripts/generate-ios-app-icon.py`.

## Placeholder-replace sequence (order matters)

Do not land the replacement until every gate above it is green:

1. **Device hero proof decided by sascio** — proof confirmed on a
   real device (checklist: `DEVICE-CHECKLIST.md`) or explicitly
   retired. Until then the toggle is the only Swift-to-player proof
   surface; deleting it deletes the evidence path.
2. **Licences reachable inside CMP** without the placeholder,
   including MPVKit LGPL/GPL + COMPONENT-LICENCES + font OFL texts
   (not only the About dialog's current list). Verify on device
   that the CMP route opens the bundled texts.
3. **TavroApp is the real composition** (nav + home), not the
   entry-proof shell — otherwise the "real-app" IPA is a tab shell
   with the proof removed, which is worse than today.
4. **Entry install gate decided separately** (held items:
   entry install, DI S6a, secret migration, GiftModels,
   StreamModels, `draft_*`). Placeholder removal must not smuggle
   any of these in.
5. Then swap `ContentView.swift` for the prepared replacement in
   `docs/ios-player/prep/ContentView.real-app.swift.txt` (pure CMP
   host, no toggle, no proof, no DI). In the same change, decide
   the fate of `PlayerHost/PlayerEngineAdapter.swift` +
   `PlayerSurfaceHost.swift`: they become Swift-side unused unless
   the real player surface hosts through them — keep or remove
   explicitly, do not leave silent dead code. `PlaybackSession
   Coordinator` stays (scene-phase policy, used by `iOSApp`).
6. Exact-head CI green (incl. Unsigned IPA) + device checklist
   pass on that exact IPA before anyone calls it the real app.

## Checks (who guards what)

| Slice | Check | When |
|---|---|---|
| Version/store/icon/entry sources together | `scripts/check-real-app-ipa-preflight.py` (new, read-only) | any PR touching iosApp/store.json/entry; `--strict-real-app` for a release candidate |
| Version bump | `scripts/bump-ios-version.py --check` / bump | release only, strictly increasing |
| store.json entry | `scripts/update-store-json.py` | only after a real published IPA asset exists |
| Icon generation | `scripts/generate-ios-app-icon.py --check` | committed 1024 master, when one exists |
| Built IPA | `scripts/verify-ipa-gate.py [--strict-licences]` | on the exact .ipa artifact |
| Licence inventory | `scripts/collect-licence-evidence.py --strict` | release path; blockers = distribution NO-GO |
| Device behaviour | `docs/ios-player/DEVICE-CHECKLIST.md` | sascio, on the exact IPA |

`--strict-real-app` currently fails by design (4 blockers: hero
toggle, entry-proof shell, licences only in placeholder, empty
store versions). It passing is necessary, never sufficient: licence
strict gates + device proof + sascio's release decision still apply.

## CI wiring (expert GY round 58, head a652b47 audit)

Until now neither gate script ran in CI: the `iOS IPA gate` job only
echoed, and because it `needs` the IPA job, an IPA failure left it
**skipped** — a skipped required check counts as passing in branch
protection, so the gate could read green over a red IPA. Staged fix
(`.github/workflows/ios-ipa.yml`, needs the browser/workflows route):
preflight (default mode) before the MPVKit fetch, `verify-ipa-gate.py`
(non-strict) on the built IPA before upload, gate job `if: always()`
asserting both need results, path filters extended to the two gate
scripts + `store.json`, DerivedData cache keyed by configuration.
Strict modes (`--strict-real-app`, `--strict-licences`,
`collect-licence-evidence.py --strict`) stay release-only and fail by
design; wiring them into PR CI or weakening them is explicitly not
the fix. Distribution remains NO-GO (LGPL/licence decision separate).
