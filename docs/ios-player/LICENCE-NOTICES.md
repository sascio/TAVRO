# Licence Notices — DRAFT for sascio approval

TAVRO's rule: no credit to anyone anywhere except open-source licences.
These notices are that allowed exception. Presentation (in-app About /
licences screen) needs sascio's approval before shipping.

## Current state (corrected round 26, head d8ccd1a)
The shipped notice is `iosApp/iosApp/Licences/OpenSourceLicences.txt`
with `LGPL-3.0.txt` + `GPL-3.0.txt` (the terms LGPL incorporates),
`COMPONENT-LICENCES.txt`, and the Inter/Oswald OFL texts in the same
folder; `scripts/build-ios-ipa.sh` fails the build if any of those six
files is missing from the built app. It is **not ship-complete** and
says so. Inventory/blocker list: `scripts/collect-licence-evidence.py`
(`--strict` fails while any blocker is open);
`scripts/verify-ipa-gate.py --strict-licences` is the distribution gate.

## Relinkability — static linking, sascio decision required
MPVKit 1.1.1 (LGPL product) ships all 28 targets as static archives;
they are absorbed into the app executable at link time via
OTHER_LDFLAGS and **no framework is embedded in the IPA** (the build
gate rejects embedded frameworks). There is therefore no framework
file a user can replace and re-sign: any earlier wording describing
dynamic XCFrameworks or replace-and-re-sign relinking is stale and
must not be used. Before any distribution sascio must pick and
document one route:
- ship the relink materials LGPL static linking requires (the app's
  object files / a relink kit plus corresponding source for the LGPL
  components at the pinned versions), or
- switch MPVKit integration to genuinely dynamic frameworks, or
- a documented legal acceptance of another compliance route.
The GPL product of MPVKit must never be used (it would impose GPL on
TAVRO); the pinned properties, fetch task, build script and IPA gate
all reject `-GPL` targets and Libsmbclient.

## Enumeration still owed (do not fill from memory)
- 28 MPVKit rows in COMPONENT-LICENCES.txt are UNVERIFIED: licence +
  verbatim copyright notice per component from the upstream MPVKit
  manifest / each component's licence file at the pinned release
  (pinned release URL is cited per row). Sub-licences differ per
  component (LGPL/MIT/BSD/ISC/Apache family); the LGPL-3.0 text alone
  does not cover all of them, and LGPL-2.1 text may also be owed
  depending on the verified rows.
- Non-MPVKit iOS libraries (Kotlin, Compose Multiplatform, kotlinx,
  Ktor, Coil, Haze, Room, AndroidX SQLite incl. bundled SQLite) are
  enumerated with catalog pins, also UNVERIFIED; the Apache License
  2.0 full text does not exist anywhere in the repository yet and
  must be added as `Licences/Apache-2.0.txt` from the canonical
  upstream text.
- Fonts: Inter + Oswald OFL texts are bundled. JetBrains Sans TTFs
  are synced into the app but carry only a copyright line in their
  name table — no licence record — and no licence text exists in the
  repo. Do not assume the JetBrains Mono OFL covers JetBrains Sans:
  obtain the upstream JetBrains Sans licence
  (`Licences/JetBrainsSans-OFL.txt`) or stop bundling the font.
