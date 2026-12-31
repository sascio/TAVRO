#!/usr/bin/env python3
"""Bump / check the iOS version in iosApp/Configuration/Version.xcconfig.

Expert R (round 4) staging. The version was previously a hand edit with
no enforcement (Expert N gap 5): build-ios-ipa.sh checked the marketing
version only, never CURRENT_PROJECT_VERSION, and nothing stopped a
reused or lower build number reaching store.json, where sideload
sources would then never offer the update.

This script is the only supported way to change the iOS version:

    # Validate current state (xcconfig vs store.json), change nothing:
    python3 scripts/bump-ios-version.py --check

    # Bump for a real release (both values strictly increase):
    python3 scripts/bump-ios-version.py --version 1.1.0 --build 2

Rules enforced on bump:
- --version is strict semver MAJOR.MINOR.PATCH (minor/patch < 1000,
  same bound Android versionCode derivation uses) and greater than the
  current MARKETING_VERSION.
- --build is a positive integer strictly greater than the current
  CURRENT_PROJECT_VERSION and greater than every buildVersion already
  published in store.json.
- The new version is also greater than every version in store.json.
No bump is performed by --check, and nothing here invents a release:
bumping without a real published IPA is still wrong (store.json entry
comes only from scripts/update-store-json.py after the release).
"""
import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION_FILE = ROOT / "iosApp/Configuration/Version.xcconfig"
STORE = ROOT / "store.json"
SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def parse_semver(value: str, label: str) -> tuple:
    match = SEMVER.match(value or "")
    if not match:
        raise SystemExit(f"{label} is not strict MAJOR.MINOR.PATCH semver: {value!r}")
    parts = tuple(int(p) for p in match.groups())
    if parts[1] >= 1000 or parts[2] >= 1000:
        raise SystemExit(f"{label} minor/patch must stay below 1000: {value!r}")
    return parts


def read_xcconfig() -> tuple:
    text = VERSION_FILE.read_text()
    marketing = re.search(r"^MARKETING_VERSION\s*=\s*(\S+)", text, re.M)
    build = re.search(r"^CURRENT_PROJECT_VERSION\s*=\s*(\S+)", text, re.M)
    if not marketing or not build:
        raise SystemExit(f"MARKETING_VERSION/CURRENT_PROJECT_VERSION missing in {VERSION_FILE}")
    if not build.group(1).isdigit() or int(build.group(1)) <= 0:
        raise SystemExit(f"CURRENT_PROJECT_VERSION must be a positive integer: {build.group(1)!r}")
    parse_semver(marketing.group(1), "MARKETING_VERSION")
    return marketing.group(1), int(build.group(1)), text


def store_versions() -> list:
    store = json.loads(STORE.read_text())
    return store["apps"][0].get("versions", [])


def check() -> int:
    marketing, build, _ = read_xcconfig()
    versions = store_versions()
    fails = []
    seen_builds = []
    for entry in versions:
        try:
            parse_semver(str(entry.get("version", "")), "store.json version")
            seen_builds.append(int(entry["buildVersion"]))
        except (SystemExit, KeyError, ValueError) as exc:
            fails.append(f"store.json entry invalid: {entry!r} ({exc})")
    if seen_builds != sorted(seen_builds, reverse=True) or len(set(seen_builds)) != len(seen_builds):
        fails.append("store.json versions must be unique and newest-build first")
    if versions:
        latest = versions[0]
        if parse_semver(marketing, "MARKETING_VERSION") < parse_semver(str(latest["version"]), "store.json version"):
            fails.append(f"xcconfig {marketing} is behind published store.json {latest['version']}")
        if build < int(latest["buildVersion"]):
            fails.append(f"xcconfig build {build} is behind published store.json build {latest['buildVersion']}")
    for fail in fails:
        print("FAIL", fail)
    print(f"iOS version check: {'FAIL' if fails else 'PASS'} {marketing} ({build}), "
          f"{len(versions)} published store.json entr{'y' if len(versions) == 1 else 'ies'}")
    return 1 if fails else 0


def bump(new_version: str, new_build: int) -> int:
    marketing, build, text = read_xcconfig()
    if parse_semver(new_version, "--version") <= parse_semver(marketing, "MARKETING_VERSION"):
        print(f"--version {new_version} must be greater than current {marketing}", file=sys.stderr)
        return 1
    if new_build <= build:
        print(f"--build {new_build} must be greater than current CURRENT_PROJECT_VERSION {build}",
              file=sys.stderr)
        return 1
    for entry in store_versions():
        if parse_semver(new_version, "--version") <= parse_semver(str(entry["version"]), "store.json version"):
            print(f"--version {new_version} must exceed published {entry['version']}", file=sys.stderr)
            return 1
        if new_build <= int(entry["buildVersion"]):
            print(f"--build {new_build} must exceed published build {entry['buildVersion']}",
                  file=sys.stderr)
            return 1
    text = re.sub(r"^MARKETING_VERSION\s*=.*$", f"MARKETING_VERSION={new_version}", text, flags=re.M)
    text = re.sub(r"^CURRENT_PROJECT_VERSION\s*=.*$", f"CURRENT_PROJECT_VERSION={new_build}",
                  text, flags=re.M)
    tmp = VERSION_FILE.with_suffix(".xcconfig.tmp")
    tmp.write_text(text)
    tmp.replace(VERSION_FILE)
    print(f"Version.xcconfig: {marketing} ({build}) -> {new_version} ({new_build})")
    print("Next: build the IPA, publish the release, then run update-store-json.py "
          "with the same --version/--build. Do not add a store.json entry before that.")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="validate only, change nothing")
    parser.add_argument("--version", help="new marketing version, e.g. 1.1.0")
    parser.add_argument("--build", type=int, help="new CURRENT_PROJECT_VERSION, strictly increasing")
    args = parser.parse_args()
    if args.check:
        if args.version or args.build is not None:
            parser.error("--check takes no --version/--build")
        return check()
    if not args.version or args.build is None:
        parser.error("either --check or both --version and --build are required")
    return bump(args.version, args.build)


if __name__ == "__main__":
    raise SystemExit(main())
