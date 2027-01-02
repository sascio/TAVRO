#!/usr/bin/env python3
"""Fill store.json's version entry from a real published IPA release.

store.json (repo root) is the AltStore/SideStore source. It deliberately
ships with an empty "versions" list: a placeholder entry (invented
downloadURL, size 0, made-up date) would make AltStore offer an install
that 404s, so there is no entry at all until a GitHub Release actually
carries the unsigned IPA asset. This script is the only supported way to
add one -- it takes the values from the real release asset and refuses
placeholder-looking input.

Usage (after publishing the release that carries the IPA):

    python3 scripts/update-store-json.py \\
        --version 1.0.0 --build 1 \\
        --ipa path/to/TAVRO-1.0.0-iOS-unsigned.ipa \\
        --download-url https://github.com/sascio/TAVRO/releases/download/v1.0.0/TAVRO-1.0.0-iOS-unsigned.ipa \\
        --date 2026-12-29T00:00:00+05:30 \\
        [--min-os 16.1] [--notes "What changed"]

Hardened in Expert R round 4 (Expert N gaps 5+7). Previously: the
version-in-URL mismatch was only a warning, the date was never parsed,
and re-running with the same version silently replaced the entry --
which can hide an update from AltStore. Now every check below FAILS
(exit 1, store.json untouched) instead of warning:

- --version is strict semver and matches MARKETING_VERSION, and
  --build matches CURRENT_PROJECT_VERSION in Version.xcconfig (bump
  first with scripts/bump-ios-version.py; the IPA, xcconfig and
  store.json must agree).
- --version/--build strictly exceed every entry already in store.json
  (no same-version replacement; publish a new build instead).
- --date parses as ISO 8601 with a UTC offset and is not in the future.
- --download-url is exactly the sascio/TAVRO GitHub release asset URL
  for tag v<version> carrying TAVRO-<version>-iOS-unsigned.ipa.
- The IPA file exists, is non-empty, and its sha256 is recorded in the
  entry alongside the exact byte size AltStore requires.
"""
import argparse
import hashlib
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
STORE = ROOT / "store.json"
VERSION_FILE = ROOT / "iosApp/Configuration/Version.xcconfig"
SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def fail(message: str) -> int:
    print(message, file=sys.stderr)
    return 1


def parse_semver(value: str):
    match = SEMVER.match(value or "")
    return tuple(int(p) for p in match.groups()) if match else None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True, help="marketing version, e.g. 1.0.0")
    parser.add_argument("--build", required=True, help="build number (CURRENT_PROJECT_VERSION)")
    parser.add_argument("--ipa", required=True, type=Path, help="local IPA file, read for exact size")
    parser.add_argument("--download-url", required=True, help="published release asset URL")
    parser.add_argument("--date", required=True, help="release date, ISO 8601 with offset")
    parser.add_argument("--min-os", default="16.1", help="minimum iOS version (deployment target)")
    parser.add_argument("--notes", default="", help="release notes shown in AltStore")
    args = parser.parse_args()

    version = parse_semver(args.version)
    if version is None or version[1] >= 1000 or version[2] >= 1000:
        return fail(f"--version must be strict MAJOR.MINOR.PATCH semver (minor/patch < 1000): {args.version!r}")
    if not str(args.build).isdigit() or int(args.build) <= 0:
        return fail(f"--build must be a positive integer: {args.build!r}")
    build = int(args.build)
    if not re.match(r"^\d+\.\d+$", args.min_os):
        return fail(f"--min-os must look like 16.1: {args.min_os!r}")

    # xcconfig is the version source of truth; store.json must not drift.
    xcconfig = VERSION_FILE.read_text()
    marketing = re.search(r"^MARKETING_VERSION\s*=\s*(\S+)", xcconfig, re.M)
    current = re.search(r"^CURRENT_PROJECT_VERSION\s*=\s*(\S+)", xcconfig, re.M)
    if not marketing or not current:
        return fail(f"MARKETING_VERSION/CURRENT_PROJECT_VERSION missing in {VERSION_FILE}")
    if (marketing.group(1), current.group(1)) != (args.version, str(build)):
        return fail(
            f"xcconfig is {marketing.group(1)} ({current.group(1)}), not "
            f"{args.version} ({build}); bump with scripts/bump-ios-version.py first"
        )

    try:
        released = datetime.fromisoformat(args.date)
    except ValueError:
        return fail(f"--date is not ISO 8601: {args.date!r}")
    if released.tzinfo is None:
        return fail("--date must carry a UTC offset, e.g. 2026-12-29T00:00:00+05:30")
    if released > datetime.now(timezone.utc):
        return fail(f"--date is in the future: {args.date!r}")

    expected_url = (
        f"https://github.com/sascio/TAVRO/releases/download/"
        f"v{args.version}/TAVRO-{args.version}-iOS-unsigned.ipa"
    )
    if args.download_url != expected_url:
        return fail(f"--download-url must be the published release asset:\n  {expected_url}")

    if not args.ipa.is_file():
        return fail(f"IPA not found: {args.ipa}")
    size = args.ipa.stat().st_size
    if size <= 0:
        return fail("IPA is empty; refusing to publish a placeholder entry")
    sha256 = hashlib.sha256(args.ipa.read_bytes()).hexdigest()

    store = json.loads(STORE.read_text())
    app = store["apps"][0]
    existing = app.get("versions", [])
    for entry in existing:
        if version <= (parse_semver(str(entry.get("version", ""))) or (0, 0, 0)):
            return fail(f"--version {args.version} must exceed published {entry.get('version')}; "
                        "same-version replacement is refused")
        if build <= int(entry.get("buildVersion", 0)):
            return fail(f"--build {build} must exceed published build {entry.get('buildVersion')}")

    entry = {
        "buildVersion": str(build),
        "date": args.date,
        "downloadURL": args.download_url,
        "localizedDescription": args.notes
        or "Unsigned TAVRO IPA. AltStore or SideStore signs it with your Apple ID at install time.",
        "minOSVersion": args.min_os,
        "sha256": sha256,
        "size": size,
        "version": args.version,
    }
    app["versions"] = [entry] + existing
    tmp = STORE.with_suffix(".json.tmp")
    tmp.write_text(json.dumps(store, indent=2, sort_keys=True) + "\n")
    tmp.replace(STORE)
    print(f"store.json: TAVRO {args.version} ({build}), {size} bytes, sha256 {sha256}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
