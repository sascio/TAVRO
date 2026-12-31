#!/usr/bin/env python3
"""Standalone real-app IPA gate verifier (Expert N staging, not wired to CI).

Checks an unsigned .ipa + store.json consistency without macOS tools:
Licences bundle (incl. no shipped TODO / false dynamic-relink claim),
no embedded .framework (MPVKit is static), icon present in bundle,
Info.plist version/build vs Version.xcconfig + store.json entry.
Usage: verify-ipa-gate.py TAVRO-x.y.z-iOS-unsigned.ipa [--strict-licences]
Exit 1 on any failure. Workflow wiring is a separate browser-route change.
"""
import plistlib, re, sys, zipfile
from pathlib import Path

def main() -> int:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    strict = "--strict-licences" in sys.argv
    if len(args) != 1:
        print(__doc__); return 2
    ipa = Path(args[0]); root = Path(__file__).resolve().parent.parent
    fails = []
    with zipfile.ZipFile(ipa) as z:
        names = z.namelist()
        app = next((n.split("/")[1] for n in names
                    if n.startswith("Payload/") and n.endswith(".app/Info.plist")), None)
        if not app:
            print("FAIL no Payload/*.app/Info.plist"); return 1
        base = f"Payload/{app}/"
        info = plistlib.loads(z.read(base + "Info.plist"))
        for f in ("OpenSourceLicences.txt", "LGPL-3.0.txt", "GPL-3.0.txt"):
            if base + f"Licences/{f}" not in names:
                fails.append(f"Licences/{f} missing")
        notice = z.read(base + "Licences/OpenSourceLicences.txt").decode("utf-8", "replace") \
            if base + "Licences/OpenSourceLicences.txt" in names else ""
        if "not yet the complete ship notice" in notice or "TODO" in notice:
            fails.append("shipped licence notice still carries TODO/draft marker")
        if "ship as dynamic frameworks" in notice or "can be replaced" in notice:
            fails.append("licence notice claims dynamic relinking; build is static")
        if strict:
            comp = base + "Licences/COMPONENT-LICENCES.txt"
            if comp not in names or b"UNVERIFIED" in z.read(comp):
                fails.append("per-component licences incomplete (UNVERIFIED rows)")
        embedded = [n for n in names if re.match(re.escape(base) + r"Frameworks/[^/]+\.framework/", n)]
        if embedded:
            fails.append(f"embedded frameworks present (static gate): {sorted(set(embedded))[:3]}")
        if not any(re.search(r"(AppIcon|app-icon)[^/]*\.png$", n) for n in names if n.startswith(base)):
            fails.append("no app icon png in bundle")
        if base + "PrivacyInfo.xcprivacy" not in names:
            fails.append("PrivacyInfo.xcprivacy missing")
    ver, build = info.get("CFBundleShortVersionString"), info.get("CFBundleVersion")
    xc = (root / "iosApp/Configuration/Version.xcconfig").read_text()
    mv = re.search(r"MARKETING_VERSION\s*=\s*(\S+)", xc).group(1)
    cv = re.search(r"CURRENT_PROJECT_VERSION\s*=\s*(\S+)", xc).group(1)
    if (ver, str(build)) != (mv, cv):
        fails.append(f"plist {ver}({build}) != Version.xcconfig {mv}({cv})")
    if info.get("CFBundleIdentifier") != "com.tavro.app":
        fails.append(f"bundle id {info.get('CFBundleIdentifier')}")
    import json
    store = json.loads((root / "store.json").read_text())
    for v in store["apps"][0].get("versions", []):
        if v.get("version") == ver and str(v.get("buildVersion")) != str(build):
            fails.append("store.json buildVersion != IPA build")
        if v.get("size", 0) <= 0 or not str(v.get("downloadURL", "")).startswith("https://"):
            fails.append("store.json placeholder version entry")
    for f in fails:
        print("FAIL", f)
    print("IPA gate:", "FAIL" if fails else f"PASS {ver}({build})")
    return 1 if fails else 0

if __name__ == "__main__":
    raise SystemExit(main())
