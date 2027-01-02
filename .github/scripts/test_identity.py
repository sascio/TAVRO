#!/usr/bin/env python3
"""Identity & upstream-port regression tests (file-structure based).

Guards the invariants of an authorized upstream synchronization:

* no upstream package tokens (`com.euthopiar`) leak into TAVRO sources
* application id, version name/code stay TAVRO's own (upstream's
  versionCode/versionName bump must never be adopted silently)
* TmdbBridge keeps the official TMDB API default — the upstream private
  vault proxy must never become the runtime BASE_URL again
* the static catalog CDN stays empty by default (upstream hosts are not
  used at runtime; enables only via a TAVRO-owned mirror)
* the upstream workers.dev vault host never appears in app runtime sources
  (test fixtures that exercise URL neutralization are allowed)

Run: python3 .github/scripts/test_identity.py -v
"""

from __future__ import annotations

import os
import re
import unittest

ROOTS = ("app/src", "core/src")


def iter_sources():
    for root in ROOTS:
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d != "build"]
            for name in filenames:
                if name.endswith((".kt", ".xml")):
                    yield os.path.join(dirpath, name)


class IdentityTests(unittest.TestCase):
    def test_no_upstream_package_tokens_in_sources(self):
        offenders = []
        for path in iter_sources():
            with open(path, encoding="utf-8", errors="replace") as fh:
                for lineno, line in enumerate(fh, 1):
                    if "com.euthopiar" in line:
                        offenders.append(f"{path}:{lineno}")
        self.assertEqual(offenders, [], "upstream package tokens found")

    def test_application_id_is_tavro(self):
        with open("app/build.gradle.kts", encoding="utf-8") as fh:
            gradle = fh.read()
        self.assertIn('applicationId = "com.tavro.app"', gradle)

    def test_version_identity_not_imported_from_upstream(self):
        """Upstream v1.8.1 ships versionCode20 / versionName1.8.1 — TAVRO
        keeps its own release lineage. Future TAVRO bumps are fine; adopting
        upstream's numbers silently is not."""
        with open("app/build.gradle.kts", encoding="utf-8") as fh:
            gradle = fh.read()
        vc = re.search(r"versionCode = (\d+)", gradle)
        vn = re.search(r'versionName = "([^"]+)"', gradle)
        self.assertIsNotNone(vc, "versionCode missing")
        self.assertIsNotNone(vn, "versionName missing")
        self.assertGreaterEqual(int(vc.group(1)), 1)
        self.assertNotEqual(vc.group(1), "20", "upstream versionCode adopted")
        self.assertFalse(
            vn.group(1).startswith("1.8"),
            f"upstream versionName lineage adopted: {vn.group(1)}",
        )

    def test_tmdb_base_url_neutralizes_upstream_vault(self):
        with open("core/src/main/java/com/tavro/core/util/TmdbBridge.kt",
                  encoding="utf-8") as fh:
            bridge = fh.read()
        # Runtime default must be the official public TMDB API via the
        # common TavroConfig seam (BuildConfig is Android-only and common
        # code cannot see it). The seam itself is pinned below so this
        # cannot silently become a blank or upstream-vault default.
        self.assertIn("var BASE_URL: String = TavroConfig.tmdbApiBaseUrl",
                      bridge)
        self.assertNotIn("BuildConfig.TMDB_API_BASE_URL", bridge)

        config_root = "core/src/{}/kotlin/com/tavro/core/config/{}"
        with open(config_root.format("commonMain", "TavroConfig.kt"),
                  encoding="utf-8") as fh:
            common_config = fh.read()
        self.assertIn("val tmdbApiBaseUrl: String", common_config)

        # Android actual delegates unchanged to the generated BuildConfig
        # field, whose gradle default is the official TMDB API.
        with open(config_root.format("androidMain",
                                     "TavroConfig.android.kt"),
                  encoding="utf-8") as fh:
            android_config = fh.read()
        self.assertIn(
            "actual val tmdbApiBaseUrl: String "
            "get() = BuildConfig.TMDB_API_BASE_URL",
            android_config,
        )
        with open("core/build.gradle.kts", encoding="utf-8") as fh:
            gradle = fh.read()
        self.assertIn(
            'credentialValue("TMDB_API_BASE_URL", '
            '"https://api.themoviedb.org/3")',
            gradle,
        )

        # iOS actual carries the same official public default (not blank,
        # not the upstream vault) until build-time generation replaces it.
        with open(config_root.format("iosMain", "TavroConfig.ios.kt"),
                  encoding="utf-8") as fh:
            ios_config = fh.read()
        self.assertIn(
            'actual val tmdbApiBaseUrl: String = '
            '"https://api.themoviedb.org/3"',
            ios_config,
        )
        # The upstream private vault must never be the hardcoded default.
        self.assertNotIn(
            'const val BASE_URL: String = "https://euthopiar-vault',
            bridge,
        )

    def test_static_catalog_disabled_by_default(self):
        with open("core/build.gradle.kts", encoding="utf-8") as fh:
            gradle = fh.read()
        self.assertIn(
            'buildConfigField("String", "STATIC_CATALOG_BASE_URL"',
            gradle,
        )
        self.assertIn('credentialValue("STATIC_CATALOG_BASE_URL", "")', gradle)

    def test_upstream_vault_host_never_used_as_runtime_api(self):
        """The upstream workers.dev host may appear only where TAVRO already
        neutralizes or classifies it: FetchBridge (URL rewrite), DohDns (DNS
        cache policy), the AndroidManifest gift-link compatibility filter,
        and test fixtures. It must never enter other runtime sources."""
        allowed = {
            os.path.join("core", "src", "main", "java", "com", "tavro",
                         "core", "js", "network", "FetchBridge.kt"),
            os.path.join("core", "src", "main", "java", "com", "tavro",
                         "core", "network", "DohDns.kt"),
            os.path.join("app", "src", "main", "AndroidManifest.xml"),
        }
        offenders = []
        for path in iter_sources():
            if "/test/" in path.replace(os.sep, "/"):
                continue  # fixtures exercising neutralization are allowed
            if path in allowed:
                continue
            with open(path, encoding="utf-8", errors="replace") as fh:
                if "sehgalvansh716.workers.dev" in fh.read():
                    offenders.append(path)
        self.assertEqual(
            offenders, [],
            "upstream vault host outside neutralization contexts",
        )

    def test_deep_link_legacy_scheme_alias_preserved(self):
        """TAVRO accepts the legacy scheme as a compatibility alias — the
        port must not drop it (regression guard for the sync)."""
        with open("app/src/main/java/com/tavro/MainActivity.kt",
                  encoding="utf-8") as fh:
            main = fh.read()
        self.assertIn('it.equals("euthopiar", ignoreCase = true)', main)


if __name__ == "__main__":
    unittest.main(verbosity=2)
