#!/usr/bin/env python3
"""Licence evidence inventory for the iOS IPA (Expert DC, round 26).

Offline, read-only. Cross-checks every licence claim the repo makes
against the files that would actually ship, and lists what still
blocks distribution. It never fills a licence from memory and never
declares the bundle distribution-ready: --strict exits 1 while any
blocker below is open, which is the expected state until sascio
settles the LGPL relink route and the 28-row enumeration is verified
from upstream manifests.

Checks:
- shared/mpvkit-lgpl.properties: exactly 28 pinned targets, no GPL
  target / Libsmbclient, every row present exactly once in
  Licences/COMPONENT-LICENCES.txt and named in OpenSourceLicences.txt.
- Licences/ bundle contents vs the required set (LGPL/GPL texts,
  Inter/Oswald OFL, COMPONENT-LICENCES) and the still-owed set
  (Apache-2.0.txt, JetBrainsSans-OFL.txt).
- Bundled fonts: app/src/main/res/font/*.ttf are synced into the app
  (shared/build.gradle.kts), so each family needs a licence text.
  The TTF name table is read directly: a family whose font files
  carry no licence record (name IDs 13/14) is flagged, because its
  licence then cannot be inferred from the font itself.
- Stale claims: dynamic-relink wording in docs/ios-player/
  LICENCE-NOTICES.md (the build is static), shipped TODO markers,
  "not ship-complete" markers (honest, but a distribution blocker).
- iOS-relevant library pins from gradle/libs.versions.toml are
  listed so the non-MPVKit enumeration rows can be checked against
  them; licence names are NOT asserted here.

Usage: collect-licence-evidence.py [--strict] [--json]
Exit: 0 normally; with --strict, 1 while any blocker is open.
"""
import json
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LICENCES = ROOT / "iosApp/iosApp/Licences"
REQUIRED = ("OpenSourceLicences.txt", "COMPONENT-LICENCES.txt",
            "LGPL-3.0.txt", "GPL-3.0.txt", "Inter-OFL.txt", "Oswald-OFL.txt")
OWED = ("Apache-2.0.txt", "JetBrainsSans-OFL.txt")
# Font family prefix in app/src/main/res/font -> licence text in Licences/.
FONT_LICENCE = {"inter": "Inter-OFL.txt", "oswald": "Oswald-OFL.txt",
                "jetbrains_sans": "JetBrainsSans-OFL.txt"}
# Version-catalog keys for libraries that reach the iOS binary via
# :shared commonMain/iosMain (see shared/build.gradle.kts). Android-only
# dependencies are deliberately excluded; this list is for enumeration
# cross-checking only and asserts no licence.
IOS_CATALOG_KEYS = ("kotlin", "compose-multiplatform", "coroutines",
                    "serialization", "ktor", "coil-shared", "haze-shared",
                    "room", "sqlite")


def ttf_name_records(path: Path) -> dict:
    """Name-table strings by ID (0 copyright, 13 licence, 14 licence URL)."""
    data = path.read_bytes()
    if len(data) < 12:
        return {}
    tables = {}
    for i in range(struct.unpack(">H", data[4:6])[0]):
        rec = 12 + i * 16
        tag = data[rec:rec + 4].decode("latin1")
        tables[tag] = struct.unpack(">II", data[rec + 8:rec + 16])
    if "name" not in tables:
        return {}
    off, _ = tables["name"]
    _, count, storage = struct.unpack(">HHH", data[off:off + 6])
    out = {}
    for i in range(count):
        rec = off + 6 + i * 12
        platform, _, _, name_id, length, rel = struct.unpack(
            ">HHHHHH", data[rec:rec + 12])
        if name_id in out:
            continue
        raw = data[off + storage + rel:off + storage + rel + length]
        try:
            out[name_id] = (raw.decode("utf-16-be") if platform in (0, 3)
                            else raw.decode("mac_roman")).strip()
        except UnicodeDecodeError:
            continue
    return out


def main() -> int:
    strict = "--strict" in sys.argv
    blockers, notes = [], []

    properties = (ROOT / "shared/mpvkit-lgpl.properties").read_text()
    pinned = re.findall(r"^([A-Za-z][A-Za-z0-9_-]*)=(\S+)\|", properties, re.M)
    names = [name for name, _ in pinned]
    if len(pinned) != 28:
        blockers.append(f"mpvkit-lgpl.properties pins {len(pinned)} targets, expected 28")
    for name in names:
        if "GPL" in name or name == "Libsmbclient":
            blockers.append(f"GPL MPVKit target pinned: {name}")

    component = (LICENCES / "COMPONENT-LICENCES.txt").read_text() \
        if (LICENCES / "COMPONENT-LICENCES.txt").exists() else ""
    notice = (LICENCES / "OpenSourceLicences.txt").read_text() \
        if (LICENCES / "OpenSourceLicences.txt").exists() else ""
    for name, url in pinned:
        rows = len(re.findall(rf"^{re.escape(name)}\b", component, re.M))
        if rows != 1:
            blockers.append(f"COMPONENT-LICENCES.txt has {rows} rows for {name}, expected 1")
        if name not in notice:
            blockers.append(f"OpenSourceLicences.txt does not name {name}")
        release = url.rsplit("/", 1)[0]
        if release not in component and release not in notice:
            notes.append(f"{name}: pinned release URL not cited in shipped notices")
    unverified = sum(1 for line in component.splitlines()
                     if "UNVERIFIED" in line and not line.startswith(("The ", "Rule:")))
    if unverified:
        blockers.append(f"COMPONENT-LICENCES.txt: {unverified} UNVERIFIED row(s) "
                        "(fill only from upstream manifests)")

    for filename in REQUIRED:
        path = LICENCES / filename
        if not path.exists() or path.stat().st_size == 0:
            blockers.append(f"Licences/{filename} missing or empty")
    for filename in OWED:
        if not (LICENCES / filename).exists():
            blockers.append(f"Licences/{filename} still owed (not in repo; "
                            "copy from upstream, do not write from memory)")
    if "TODO" in notice:
        blockers.append("OpenSourceLicences.txt carries a TODO marker")
    if "not ship-complete" in notice:
        blockers.append("OpenSourceLicences.txt declares itself not ship-complete")
    if "ship as dynamic" in notice or "can be replaced" in notice:
        blockers.append("OpenSourceLicences.txt claims dynamic relinking; build is static")

    fonts = {}
    font_dir = ROOT / "app/src/main/res/font"
    for ttf in sorted(font_dir.glob("*.ttf")):
        family = next((k for k in FONT_LICENCE if ttf.stem.startswith(k)), ttf.stem)
        records = ttf_name_records(ttf)
        entry = fonts.setdefault(family, {"files": [], "copyright": records.get(0, ""),
                                          "licence_record": records.get(13, "")})
        entry["files"].append(ttf.name)
    for family, entry in sorted(fonts.items()):
        licence_file = FONT_LICENCE.get(family)
        if licence_file is None:
            blockers.append(f"font family {family!r} has no licence-text mapping")
        elif not (LICENCES / licence_file).exists():
            blockers.append(f"font family {family!r} ships without Licences/{licence_file}")
        if not entry["licence_record"]:
            blockers.append(f"font family {family!r}: TTF name table has no licence "
                            f"record (copyright only: {entry['copyright']!r}); "
                            "licence must come from the upstream release, not inference")

    doc = ROOT / "docs/ios-player/LICENCE-NOTICES.md"
    if doc.exists():
        text = doc.read_text()
        if "separate\ndynamic XCFrameworks" in text or "replacing a framework" in text:
            blockers.append("docs/ios-player/LICENCE-NOTICES.md still describes dynamic "
                            "frameworks; the build static-links all 28 targets")

    catalog = (ROOT / "gradle/libs.versions.toml").read_text()
    pins = {}
    for key in IOS_CATALOG_KEYS:
        match = re.search(rf'^{re.escape(key)}\s*=\s*"([^"]+)"', catalog, re.M)
        pins[key] = match.group(1) if match else None
        if match is None:
            notes.append(f"version catalog key {key!r} not found (renamed?)")

    report = {"pinned_targets": len(pinned), "unverified_rows": unverified,
              "fonts": fonts, "ios_catalog_pins": pins,
              "blockers": blockers, "notes": notes}
    if "--json" in sys.argv:
        print(json.dumps(report, indent=2))
    else:
        print(f"MPVKit pinned targets: {len(pinned)}; UNVERIFIED rows: {unverified}")
        for family, entry in sorted(fonts.items()):
            print(f"font {family}: {len(entry['files'])} file(s), "
                  f"licence record: {entry['licence_record'][:60] or 'NONE'}")
        print("iOS catalog pins:", ", ".join(f"{k}={v}" for k, v in pins.items()))
        for note in notes:
            print("NOTE", note)
        for blocker in blockers:
            print("BLOCKER", blocker)
        print("Licence evidence:", "BLOCKED (distribution not ready)" if blockers
              else "no blockers found by this script (not a distribution claim)")
    return 1 if (strict and blockers) else 0


if __name__ == "__main__":
    raise SystemExit(main())
