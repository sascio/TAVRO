#!/usr/bin/env python3
"""Standalone real-app IPA gate verifier (not wired to CI by this file).

Checks an unsigned .ipa + store.json consistency without macOS tools:
Licences bundle (incl. no shipped TODO / false dynamic-relink claim,
font OFL texts, COMPONENT-LICENCES), no embedded .framework
(MPVKit is static), icon
present in bundle and opaque, Info.plist version/build vs
Version.xcconfig + store.json entry.
Usage: verify-ipa-gate.py TAVRO-x.y.z-iOS-unsigned.ipa [--strict-licences]
Exit 1 on any failure. Workflow wiring is a separate browser-route change.
Expert GY round 58: embedded-framework regex was double-escaped
(\\.framework matched a literal backslash), so an embedded
.framework passed the static gate; fixed to a single-escaped dot.

Expert R round 4 additions over the Expert N version (gaps 4-7):
- Icon: parse the bundled PNG's IHDR -- must be square, >= 180px (the
  @3x home-screen size actool emits), and carry no alpha colour type
  (2/0 only; 4/6 fail). Previously any *icon*.png name passed.
- Licences: Inter-OFL.txt + Oswald-OFL.txt must ship in Licences/
  (fonts are synced into the app; their OFL texts were repo-only).
- GPL/drift hole: pbxproj OTHER_LDFLAGS framework list cross-checked
  against shared/mpvkit-lgpl.properties (28 targets, 27 -framework +
  -lMoltenVK). A GPL flag added only to the pbxproj now fails here.
- store.json: entries unique, newest build first, strict semver,
  ISO-8601-with-offset dates, downloadURL on the sascio/TAVRO release
  route for its own version; an entry matching the IPA must match its
  build and exact byte size.
"""
import json
import plistlib
import re
import struct
import sys
import zipfile
from datetime import datetime
from pathlib import Path

SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def png_ihdr(data: bytes):
    """(width, height, colour_type) from a PNG header, or None."""
    if len(data) < 33 or data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    width, height = struct.unpack(">II", data[16:24])
    return width, height, data[25]


def main() -> int:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    strict = "--strict-licences" in sys.argv
    if len(args) != 1:
        print(__doc__)
        return 2
    ipa = Path(args[0])
    root = Path(__file__).resolve().parent.parent
    fails = []
    with zipfile.ZipFile(ipa) as z:
        names = z.namelist()
        app = next((n.split("/")[1] for n in names
                    if n.startswith("Payload/") and n.endswith(".app/Info.plist")), None)
        if not app:
            print("FAIL no Payload/*.app/Info.plist")
            return 1
        base = f"Payload/{app}/"
        info = plistlib.loads(z.read(base + "Info.plist"))
        for f in ("OpenSourceLicences.txt", "COMPONENT-LICENCES.txt",
                  "LGPL-3.0.txt", "GPL-3.0.txt",
                  "Inter-OFL.txt", "Oswald-OFL.txt"):
            if base + f"Licences/{f}" not in names:
                fails.append(f"Licences/{f} missing")
        notice = z.read(base + "Licences/OpenSourceLicences.txt").decode("utf-8", "replace") \
            if base + "Licences/OpenSourceLicences.txt" in names else ""
        if "not yet the complete ship notice" in notice or "TODO" in notice:
            fails.append("shipped licence notice still carries TODO/draft marker")
        if "ship as dynamic frameworks" in notice or "can be replaced" in notice:
            fails.append("licence notice claims dynamic relinking; build is static")
        if strict:
            # Distribution gate: everything the build gate lets through
            # as known-owed must be present and verified here.
            comp = base + "Licences/COMPONENT-LICENCES.txt"
            comp_text = z.read(comp).decode("utf-8", "replace") if comp in names else ""
            if comp not in names or "UNVERIFIED" in comp_text:
                fails.append("per-component licences incomplete (UNVERIFIED rows)")
            for owed in ("Apache-2.0.txt", "JetBrainsSans-OFL.txt"):
                if base + f"Licences/{owed}" not in names:
                    fails.append(f"Licences/{owed} missing (distribution blocker)")
            if "not ship-complete" in notice:
                fails.append("licence notice declares itself not ship-complete")
            # Every pinned MPVKit target needs exactly one enumeration row.
            properties = (root / "shared/mpvkit-lgpl.properties").read_text()
            for target in re.findall(r"^([A-Za-z][A-Za-z0-9_-]*)=", properties, re.M):
                rows = len(re.findall(rf"^{re.escape(target)}\b", comp_text, re.M))
                if rows != 1:
                    fails.append(f"COMPONENT-LICENCES.txt has {rows} rows for {target}")
            # A bundled font family needs its licence text in Licences/.
            font_licence = {"inter": "Inter-OFL.txt", "oswald": "Oswald-OFL.txt",
                            "jetbrains_sans": "JetBrainsSans-OFL.txt"}
            bundled = {n.rsplit("/", 1)[-1] for n in names if n.endswith(".ttf")}
            for prefix, licence_file in font_licence.items():
                if any(f.startswith(prefix) for f in bundled) and \
                        base + f"Licences/{licence_file}" not in names:
                    fails.append(f"bundled {prefix} fonts ship without {licence_file}")
        embedded = [n for n in names if re.match(re.escape(base) + r"Frameworks/[^/]+\.framework/", n)]
        if embedded:
            fails.append(f"embedded frameworks present (static gate): {sorted(set(embedded))[:3]}")
        icons = [n for n in names
                 if n.startswith(base) and re.search(r"(AppIcon|app-icon)[^/]*\.png$", n)]
        if not icons:
            fails.append("no app icon png in bundle")
        for icon in icons:
            ihdr = png_ihdr(z.read(icon))
            if ihdr is None:
                fails.append(f"{icon} is not a readable PNG")
                continue
            width, height, colour_type = ihdr
            if width != height or width < 180:
                fails.append(f"{icon} must be square >=180px, got {width}x{height}")
            if colour_type in (4, 6):
                fails.append(f"{icon} has an alpha channel (colour type {colour_type}); "
                             "iOS app icons must be opaque")
        if base + "PrivacyInfo.xcprivacy" not in names:
            fails.append("PrivacyInfo.xcprivacy missing")

    ver, build = info.get("CFBundleShortVersionString"), info.get("CFBundleVersion")
    xc = (root / "iosApp/Configuration/Version.xcconfig").read_text()
    mv = re.search(r"MARKETING_VERSION\s*=\s*(\S+)", xc).group(1)
    cv = re.search(r"CURRENT_PROJECT_VERSION\s*=\s*(\S+)", xc).group(1)
    if (ver, str(build)) != (mv, cv):
        fails.append(f"plist {ver}({build}) != Version.xcconfig {mv}({cv})")
    if not SEMVER.match(str(ver)) or not str(build).isdigit() or int(build) <= 0:
        fails.append(f"plist version/build not strict semver/positive int: {ver}({build})")
    if info.get("CFBundleIdentifier") != "com.tavro.app":
        fails.append(f"bundle id {info.get('CFBundleIdentifier')}")

    # pbxproj link flags vs pinned properties: the GPL/drift cross-check.
    properties = (root / "shared/mpvkit-lgpl.properties").read_text()
    pinned = re.findall(r"^([A-Za-z][A-Za-z0-9_-]*)=", properties, re.M)
    pbxproj = (root / "iosApp/iosApp.xcodeproj/project.pbxproj").read_text()
    linked = set(re.findall(r'"-framework",\s*"([A-Za-z][A-Za-z0-9_-]*)"', pbxproj))
    linked |= set(re.findall(r'"-l([A-Za-z][A-Za-z0-9_-]*)"', pbxproj))
    # Apple system frameworks / system libs legitimately in OTHER_LDFLAGS;
    # everything else linked must be a pinned MPVKit target.
    system = {"AVFAudio", "AVFoundation", "AudioToolbox", "CoreAudio",
              "CoreFoundation",
              "CoreGraphics", "CoreMedia", "CoreText", "CoreVideo", "IOSurface",
              "Metal", "OpenGLES", "QuartzCore", "VideoToolbox",
              "bz2", "expat", "iconv", "resolv", "xml2", "z"}
    linked -= system
    if len(pinned) != 28:
        fails.append(f"mpvkit-lgpl.properties must pin 28 targets, got {len(pinned)}")
    if set(pinned) != linked:
        fails.append("pbxproj OTHER_LDFLAGS != mpvkit-lgpl.properties: "
                     f"only-in-pbxproj={sorted(linked - set(pinned))} "
                     f"only-in-properties={sorted(set(pinned) - linked)}")
    if any("GPL" in name or name == "Libsmbclient" for name in linked):
        fails.append("GPL MPVKit target present in pbxproj link flags")

    store = json.loads((root / "store.json").read_text())
    versions = store["apps"][0].get("versions", [])
    builds = []
    for v in versions:
        if not SEMVER.match(str(v.get("version", ""))):
            fails.append(f"store.json version not strict semver: {v.get('version')!r}")
        if not str(v.get("buildVersion", "")).isdigit():
            fails.append(f"store.json buildVersion not an integer: {v.get('buildVersion')!r}")
        else:
            builds.append(int(v["buildVersion"]))
        try:
            if datetime.fromisoformat(str(v.get("date", ""))).tzinfo is None:
                fails.append(f"store.json date lacks UTC offset: {v.get('date')!r}")
        except ValueError:
            fails.append(f"store.json date not ISO 8601: {v.get('date')!r}")
        expected = (f"https://github.com/sascio/TAVRO/releases/download/"
                    f"v{v.get('version')}/TAVRO-{v.get('version')}-iOS-unsigned.ipa")
        if v.get("downloadURL") != expected:
            fails.append(f"store.json downloadURL off the release route: {v.get('downloadURL')!r}")
        if v.get("size", 0) <= 0:
            fails.append("store.json placeholder version entry")
        if v.get("version") == ver:
            if str(v.get("buildVersion")) != str(build):
                fails.append("store.json buildVersion != IPA build")
            if v.get("size") != ipa.stat().st_size:
                fails.append("store.json size != IPA byte size")
    if builds != sorted(builds, reverse=True) or len(set(builds)) != len(builds):
        fails.append("store.json versions must be unique, newest build first")

    for f in fails:
        print("FAIL", f)
    print("IPA gate:", "FAIL" if fails else f"PASS {ver}({build})")
    return 1 if fails else 0


if __name__ == "__main__":
    raise SystemExit(main())
