#!/usr/bin/env python3
"""Prepend one released IPA version to the AltStore/SideStore source.

store.json is the iOS update feed: sideload tools poll it, compare
``buildVersion`` against the installed build, and offer the newest entry.
The Android in-app updater does not read this file (it uses GitHub
Releases directly); store.json exists only for iOS sideloading.

This script is deliberately a plain file edit, not a release action: it
never creates tags, releases, or commits. The release process runs it
after the GitHub Release asset exists, then the result goes through a
normal reviewed commit to main, because the raw store.json URL users add
points at main.

Usage:
    scripts/update-store-json.py \
        --store store.json \
        --version 1.2.0 \
        --build-version 1002000 \
        --download-url https://github.com/sascio/TAVRO/releases/download/v1.2.0/TAVRO-1.2.0-iOS-unsigned.ipa \
        --size 12345678 \
        --notes "What changed" \
        [--date 2026-12-29T00:00:00+05:30]

Rules enforced here so a release cannot silently break updates:
- buildVersion must be a positive integer, strictly greater than every
  existing entry (sideload tools key update detection on it).
- A version string may appear only once; re-running for the same release
  is an error, not a duplicate entry.
- downloadURL must be an https GitHub Releases asset URL for this repo.
- Entries stay newest-first; older entries are kept so users on old
  builds still see a valid source.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

RELEASE_ASSET_RE = re.compile(
    r"^https://github\.com/sascio/TAVRO/releases/download/"
    r"v(?P<tag_version>[0-9A-Za-z][0-9A-Za-z._-]*)/"
    r"TAVRO-(?P<file_version>[0-9A-Za-z][0-9A-Za-z._-]*)-iOS-unsigned\.ipa$"
)
VERSION_RE = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?$")


def fail(message: str) -> "SystemExit":
    return SystemExit(f"update-store-json: {message}")


def load_store(path: Path) -> dict:
    if not path.exists():
        raise fail(
            f"{path} does not exist yet. Create the initial source file "
            "as its own reviewed change before the first public IPA; "
            "this script only prepends versions to an existing source."
        )
    try:
        store = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise fail(f"{path} is not valid JSON: {exc}") from exc
    apps = store.get("apps")
    if not isinstance(apps, list) or len(apps) != 1:
        raise fail("store.json must contain exactly one app entry")
    app = apps[0]
    if app.get("bundleIdentifier") != "com.tavro.app":
        raise fail(
            "store.json app bundleIdentifier must be com.tavro.app, "
            f"got {app.get('bundleIdentifier')!r}"
        )
    if not isinstance(app.get("versions"), list):
        raise fail("store.json app entry has no versions list")
    return store


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--store", default="store.json")
    parser.add_argument("--version", required=True)
    parser.add_argument("--build-version", required=True, type=int)
    parser.add_argument("--download-url", required=True)
    parser.add_argument("--size", required=True, type=int, help="IPA size in bytes")
    parser.add_argument("--notes", required=True, help="Release notes shown by sideload tools")
    parser.add_argument(
        "--date",
        default=None,
        help="ISO 8601 release date; defaults to now (UTC)",
    )
    args = parser.parse_args(argv)

    version = args.version.removeprefix("v")
    if not VERSION_RE.match(version):
        raise fail(f"version {args.version!r} is not semantic (expected MAJOR.MINOR.PATCH)")
    if args.build_version <= 0:
        raise fail("build-version must be a positive integer")
    if args.size <= 0:
        raise fail("size must be a positive byte count")
    if not args.notes.strip():
        raise fail("notes must not be empty")

    match = RELEASE_ASSET_RE.match(args.download_url)
    if not match:
        raise fail(
            "download-url must be the GitHub Releases asset "
            "https://github.com/sascio/TAVRO/releases/download/"
            f"v{version}/TAVRO-{version}-iOS-unsigned.ipa"
        )
    if match.group("tag_version") != version or match.group("file_version") != version:
        raise fail("download-url tag/file version does not match --version")

    date = args.date or datetime.now(timezone.utc).isoformat(timespec="seconds")
    try:
        datetime.fromisoformat(date.replace("Z", "+00:00"))
    except ValueError as exc:
        raise fail(f"date {date!r} is not ISO 8601") from exc

    store_path = Path(args.store)
    store = load_store(store_path)
    versions = store["apps"][0]["versions"]

    for entry in versions:
        if entry.get("version") == version:
            raise fail(f"version {version} already exists in store.json; refusing to duplicate")
        try:
            existing_build = int(entry.get("buildVersion", 0))
        except (TypeError, ValueError):
            raise fail(f"existing entry {entry.get('version')!r} has a non-integer buildVersion")
        if existing_build >= args.build_version:
            raise fail(
                f"build-version {args.build_version} is not greater than existing "
                f"{existing_build} (version {entry.get('version')}); sideload tools "
                "would not offer this as an update"
            )

    versions.insert(
        0,
        {
            "version": version,
            "buildVersion": str(args.build_version),
            "date": date,
            "localizedDescription": args.notes.strip(),
            "downloadURL": args.download_url,
            "size": args.size,
        },
    )
    store_path.write_text(
        json.dumps(store, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    print(f"store.json: prepended {version} (build {args.build_version})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
