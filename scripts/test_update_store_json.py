#!/usr/bin/env python3
"""Tests for scripts/update-store-json.py (run: python3 scripts/test_update_store_json.py -v)."""

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("update-store-json.py")


def make_store(tmp: Path) -> Path:
    store = {
        "name": "TAVRO",
        "apps": [
            {
                "name": "TAVRO",
                "bundleIdentifier": "com.tavro.app",
                "versions": [
                    {
                        "version": "1.1.0",
                        "buildVersion": "1001000",
                        "date": "2026-12-01T00:00:00+00:00",
                        "localizedDescription": "Older.",
                        "downloadURL": "https://github.com/sascio/TAVRO/releases/download/v1.1.0/TAVRO-1.1.0-iOS-unsigned.ipa",
                        "size": 1000,
                    }
                ],
            }
        ],
    }
    path = tmp / "store.json"
    path.write_text(json.dumps(store), encoding="utf-8")
    return path


def run(store: Path, **overrides) -> subprocess.CompletedProcess:
    args = {
        "--version": "1.2.0",
        "--build-version": "1002000",
        "--download-url": "https://github.com/sascio/TAVRO/releases/download/v1.2.0/TAVRO-1.2.0-iOS-unsigned.ipa",
        "--size": "2048",
        "--notes": "New things.",
        "--date": "2026-12-29T00:00:00+05:30",
    }
    args.update(overrides)
    cmd = [sys.executable, str(SCRIPT), "--store", str(store)]
    for key, value in args.items():
        cmd += [key, value]
    return subprocess.run(cmd, capture_output=True, text=True)


class UpdateStoreJsonTest(unittest.TestCase):
    def test_prepends_newest_first(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = make_store(Path(tmp))
            result = run(store)
            self.assertEqual(result.returncode, 0, result.stderr)
            versions = json.loads(store.read_text())["apps"][0]["versions"]
            self.assertEqual([v["version"] for v in versions], ["1.2.0", "1.1.0"])
            self.assertEqual(versions[0]["buildVersion"], "1002000")
            self.assertEqual(versions[0]["size"], 2048)

    def test_rejects_duplicate_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = make_store(Path(tmp))
            self.assertEqual(run(store).returncode, 0)
            again = run(store, **{"--build-version": "1002001"})
            self.assertNotEqual(again.returncode, 0)
            self.assertIn("already exists", again.stderr + again.stdout)

    def test_rejects_non_increasing_build(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = make_store(Path(tmp))
            result = run(store, **{"--build-version": "1001000"})
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("not greater", result.stderr + result.stdout)

    def test_rejects_mismatched_download_url(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = make_store(Path(tmp))
            result = run(
                store,
                **{
                    "--download-url": "https://github.com/sascio/TAVRO/releases/download/v1.2.1/TAVRO-1.2.1-iOS-unsigned.ipa"
                },
            )
            self.assertNotEqual(result.returncode, 0)

    def test_rejects_missing_store(self):
        with tempfile.TemporaryDirectory() as tmp:
            result = run(Path(tmp) / "store.json")
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("does not exist", result.stderr + result.stdout)


if __name__ == "__main__":
    unittest.main()
