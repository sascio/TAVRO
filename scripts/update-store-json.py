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

    python3 scripts/update-store-json.py \
        --version 1.0.0 --build 1 \
        --ipa path/to/TAVRO-1.0.0-iOS-unsigned.ipa \
        --download-url https://github.com/sascio/TAVRO/releases/download/v1.0.0/TAVRO-1.0.0-iOS-unsigned.ipa \
        --date 2026-12-29T00:00:00+05:30 \
        [--min-os 16.1] [--notes "What changed"]

--ipa is only read for its byte size (AltStore requires the exact size).
Re-running with the same version replaces that entry; newer versions are
prepended so AltStore sees the latest first.
"""

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
STORE = ROOT / "store.json"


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

    if not args.ipa.is_file():
        print(f"IPA not found: {args.ipa}", file=sys.stderr)
        return 1
    size = args.ipa.stat().st_size
    if size <= 0:
        print("IPA is empty; refusing to publish a placeholder entry", file=sys.stderr)
        return 1
    if not args.download_url.startswith("https://"):
        print("download URL must be https", file=sys.stderr)
        return 1
    if args.version not in args.download_url:
        print(
            "warning: version does not appear in the download URL; "
            "check the tag/asset name match the version",
            file=sys.stderr,
        )

    store = json.loads(STORE.read_text())
    app = store["apps"][0]
    entry = {
        "buildVersion": str(args.build),
        "date": args.date,
        "downloadURL": args.download_url,
        "localizedDescription": args.notes
        or "Unsigned TAVRO IPA. AltStore or SideStore signs it with your Apple ID at install time.",
        "minOSVersion": args.min_os,
        "size": size,
        "version": args.version,
    }
    versions = [v for v in app.get("versions", []) if v.get("version") != args.version]
    versions.insert(0, entry)
    app["versions"] = versions
    STORE.write_text(json.dumps(store, indent=2, sort_keys=True) + "\n")
    print(f"store.json: TAVRO {args.version} ({args.build}), {size} bytes, {args.download_url}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
