#!/usr/bin/env python3
"""Repo-source preflight for the TAVRO real-app IPA gate (sascio).

Expert DG round 27. The existing scripts each guard one slice AFTER a
decision or a build exists: bump-ios-version.py (version bump),
update-store-json.py (published-release entry), generate-ios-app-icon.py
(icon generation/check), verify-ipa-gate.py (built .ipa),
collect-licence-evidence.py (licence inventory). Nothing checked the
repo sources together BEFORE a build, so version/store/icon/entry drift
was only visible inside a finished IPA -- or on a device.

This script is read-only and stdlib-only. It checks, from sources:

- Version: MARKETING_VERSION/CURRENT_PROJECT_VERSION (Version.xcconfig)
  are strict semver / positive int, Info.plist expands them (not a
  hard-coded copy), and they match the Android lineage literals
  (versionName/versionCode in app/build.gradle.kts) until the release
  process injects a tag version on both sides.
- Store: store.json bundleIdentifier == PRODUCT_BUNDLE_IDENTIFIER base
  (Config.xcconfig, $(TEAM_ID) stripped) == Android applicationId;
  privacy usage strings match Info.plist verbatim; iconURL points at
  the committed Android icon; every versions[] entry (empty is honest
  pre-release) is semver/unique/newest-first and none exceeds the
  xcconfig version/build.
- Icon: AppIcon Contents.json declares exactly one universal iOS
  1024x1024 slot; a committed app-icon-1024.png, if present, is really
  1024x1024 with no alpha colour type; if absent (current state), the
  Android source icon exists, is square, and is the file build-ios-ipa.sh
  derives the 1024 from. Absence is reported, not hidden.
- Entry placeholder state: whether ContentView.swift still carries the
  HeroProof toggle/placeholder, whether TavroApp is still the
  entry-proof tab shell, and whether the licences sheet is reachable
  only through the placeholder. These are real-app BLOCKERS, reported
  as such; they do not fail the default run because the placeholder is
  deliberately kept until sascio confirms/retires the hero proof on
  device and licences move into CMP (see docs/ios-player/
  REAL-APP-IPA-GATE.md).

Usage:
    python3 scripts/check-real-app-ipa-preflight.py
    python3 scripts/check-real-app-ipa-preflight.py --strict-real-app

Default: exit 1 only on source inconsistency (drift/corruption).
--strict-real-app: also exit 1 while any real-app blocker is open
(placeholder toggle present, entry-proof shell, licences only in the
placeholder, store.json versions empty). Neither mode claims the app
is distributable: licence blockers stay with
collect-licence-evidence.py --strict / verify-ipa-gate.py
--strict-licences, and device proof stays with sascio.
"""
import json
import plistlib
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def semver(value):
    m = SEMVER.match(value or "")
    return tuple(int(p) for p in m.groups()) if m else None


def png_ihdr(path):
    data = path.read_bytes()[:33]
    if len(data) < 33 or data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    w, h = struct.unpack(">II", data[16:24])
    return w, h, data[25]  # colour type: 0/2 = no alpha, 4/6 = alpha


def main() -> int:
    strict = "--strict-real-app" in sys.argv
    fails, blockers, notes = [], [], []

    def read(rel):
        p = ROOT / rel
        if not p.is_file():
            fails.append(f"missing source file: {rel}")
            return ""
        return p.read_text(errors="replace")

    # ---- version -----------------------------------------------------
    vtext = read("iosApp/Configuration/Version.xcconfig")
    mv = re.search(r"^MARKETING_VERSION\s*=\s*(\S+)", vtext, re.M)
    cv = re.search(r"^CURRENT_PROJECT_VERSION\s*=\s*(\S+)", vtext, re.M)
    marketing = mv.group(1) if mv else ""
    build = cv.group(1) if cv else ""
    if semver(marketing) is None:
        fails.append(f"MARKETING_VERSION not strict semver: {marketing!r}")
    if not build.isdigit() or int(build) <= 0:
        fails.append(f"CURRENT_PROJECT_VERSION not a positive int: {build!r}")
    notes.append(f"version: iOS {marketing} ({build})")

    gradle = read("app/build.gradle.kts")
    av = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', gradle, re.M)
    ac = re.search(r"^\s*versionCode\s*=\s*(\d+)", gradle, re.M)
    app_id = re.search(r'applicationId\s*=\s*"([^"]+)"', gradle)
    if av and semver(marketing) and av.group(1) != marketing:
        fails.append(f"Android versionName {av.group(1)} != iOS MARKETING_VERSION {marketing}")
    if ac and build.isdigit() and int(ac.group(1)) != int(build):
        fails.append(f"Android versionCode {ac.group(1)} != iOS CURRENT_PROJECT_VERSION {build}")

    plist_path = ROOT / "iosApp/iosApp/Info.plist"
    plist = {}
    if plist_path.is_file():
        try:
            plist = plistlib.loads(plist_path.read_bytes())
        except Exception as exc:  # corrupt plist must fail, not crash-skip
            fails.append(f"Info.plist does not parse: {exc}")
    else:
        fails.append("missing source file: iosApp/iosApp/Info.plist")
    if plist.get("CFBundleShortVersionString") != "$(MARKETING_VERSION)":
        fails.append("Info.plist CFBundleShortVersionString must expand $(MARKETING_VERSION), "
                     f"got {plist.get('CFBundleShortVersionString')!r}")
    if plist.get("CFBundleVersion") != "$(CURRENT_PROJECT_VERSION)":
        fails.append("Info.plist CFBundleVersion must expand $(CURRENT_PROJECT_VERSION), "
                     f"got {plist.get('CFBundleVersion')!r}")
    if plist.get("CFBundleDisplayName") != "TAVRO":
        fails.append(f"CFBundleDisplayName != TAVRO: {plist.get('CFBundleDisplayName')!r}")

    # ---- bundle id + store -------------------------------------------
    config = read("iosApp/Configuration/Config.xcconfig")
    bid = re.search(r"^PRODUCT_BUNDLE_IDENTIFIER\s*=\s*(\S+)", config, re.M)
    bundle_id = bid.group(1).replace("$(TEAM_ID)", "") if bid else ""
    if app_id and bundle_id != app_id.group(1):
        fails.append(f"iOS bundle id {bundle_id!r} != Android applicationId {app_id.group(1)!r}")

    store = {}
    try:
        store = json.loads(read("store.json") or "{}")
    except json.JSONDecodeError as exc:
        fails.append(f"store.json does not parse: {exc}")
    apps = store.get("apps") or []
    if len(apps) != 1:
        fails.append(f"store.json must carry exactly one app, got {len(apps)}")
        app = {}
    else:
        app = apps[0]
    if app.get("bundleIdentifier") != bundle_id:
        fails.append(f"store.json bundleIdentifier {app.get('bundleIdentifier')!r} != {bundle_id!r}")
    if store.get("featuredApps") != [bundle_id]:
        fails.append("store.json featuredApps must be exactly [bundleIdentifier]")
    for url in (store.get("iconURL"), app.get("iconURL")):
        if not (url or "").endswith("/app/src/main/ic_launcher-playstore.png"):
            fails.append(f"store.json iconURL does not point at the committed Android icon: {url!r}")
    privacy = ((app.get("appPermissions") or {}).get("privacy") or {})
    for key, value in privacy.items():
        if plist.get(key) != value:
            fails.append(f"store.json privacy {key} != Info.plist value (drift)")
    for key in ("NSLocalNetworkUsageDescription", "NSPhotoLibraryUsageDescription"):
        if key in plist and key not in privacy:
            fails.append(f"Info.plist {key} missing from store.json privacy (drift)")

    versions = app.get("versions")
    if not isinstance(versions, list):
        fails.append("store.json versions must be a list")
        versions = []
    if not versions:
        blockers.append("store.json versions[] empty: no published IPA release yet "
                        "(honest pre-release; entry only via update-store-json.py)")
    seen = set()
    prev_build = None
    for entry in versions:
        v, b = entry.get("version"), entry.get("buildVersion")
        if semver(v) is None:
            fails.append(f"store.json entry version not semver: {v!r}")
        elif semver(marketing) and semver(v) > semver(marketing):
            fails.append(f"store.json entry {v} exceeds xcconfig {marketing} (bump first)")
        if not str(b).isdigit() or int(b) <= 0:
            fails.append(f"store.json entry buildVersion not a positive int: {b!r}")
        else:
            if build.isdigit() and int(b) > int(build):
                fails.append(f"store.json build {b} exceeds xcconfig build {build}")
            if prev_build is not None and int(b) >= prev_build:
                fails.append("store.json versions must be newest build first, unique")
            prev_build = int(b)
        if (v, b) in seen:
            fails.append(f"duplicate store.json entry {v} ({b})")
        seen.add((v, b))

    # ---- icon ----------------------------------------------------------
    contents_rel = "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/Contents.json"
    try:
        contents = json.loads(read(contents_rel) or "{}")
    except json.JSONDecodeError as exc:
        contents = {}
        fails.append(f"AppIcon Contents.json does not parse: {exc}")
    images = contents.get("images") or []
    if len(images) != 1 or images[0].get("size") != "1024x1024" \
            or images[0].get("idiom") != "universal" or images[0].get("platform") != "ios":
        fails.append(f"AppIcon must declare one universal iOS 1024x1024 slot, got {images!r}")
    icon_name = (images[0].get("filename") if images else None) or "app-icon-1024.png"
    icon_path = ROOT / "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset" / icon_name
    if icon_path.is_file():
        ihdr = png_ihdr(icon_path)
        if ihdr is None or ihdr[:2] != (1024, 1024) or ihdr[2] not in (0, 2):
            fails.append(f"committed {icon_name} must be opaque 1024x1024 PNG, IHDR={ihdr}")
        else:
            notes.append(f"icon: committed {icon_name} opaque 1024x1024")
    else:
        source = ROOT / "app/src/main/ic_launcher-playstore.png"
        ihdr = png_ihdr(source) if source.is_file() else None
        if ihdr is None or ihdr[0] != ihdr[1]:
            fails.append(f"no committed {icon_name} and Android source icon missing/non-square: {ihdr}")
        else:
            notes.append(f"icon: {icon_name} not committed; build derives 1024 from "
                         f"Android source {ihdr[0]}x{ihdr[1]} (generate-ios-app-icon.py)")

    # ---- entry placeholder state ---------------------------------------
    content_view = read("iosApp/iosApp/ContentView.swift")
    if "TavroIosEntry.shared.mainViewController()" not in content_view:
        fails.append("ContentView does not host TavroIosEntry CMP entry")
    if "HeroProofView" in content_view or "showHeroProof" in content_view:
        blockers.append("ContentView still carries HeroProof placeholder + toggle "
                        "(remove only after sascio device-confirms/retires hero proof)")
    if 'videoUrl = ""' not in content_view and "HeroProofConfig" in content_view:
        fails.append("HeroProofConfig.videoUrl is non-empty in repo sources: "
                     "proof URL must never ship / be committed")
    tavro_app = read("shared/src/commonMain/kotlin/com/tavro/ui/TavroApp.kt")
    if "entry proof" in tavro_app.lower():
        blockers.append("TavroApp is still the entry-proof tab shell, not the real "
                        "nav/home composition (entry install/DI remains HELD, separate gate)")
    if "LicenceView" in content_view:
        blockers.append("licences sheet reachable only via placeholder LicenceView; "
                        "move into CMP (incl. MPVKit LGPL texts) before placeholder removal")

    for note in notes:
        print(f"note: {note}")
    for blocker in blockers:
        print(f"real-app blocker: {blocker}")
    for fail in fails:
        print(f"FAIL: {fail}", file=sys.stderr)
    if fails:
        return 1
    if strict and blockers:
        print(f"--strict-real-app: {len(blockers)} blocker(s) open; real-app IPA gate NOT passed",
              file=sys.stderr)
        return 1
    print("preflight: sources consistent"
          + ("" if not blockers else f"; {len(blockers)} real-app blocker(s) open (not a distribution claim)"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
