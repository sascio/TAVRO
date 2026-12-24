#!/usr/bin/env python3
"""Regression tests for OAuth/TMDB client-ID wiring (file-structure based).

Detects the mis-wiring that broke device OAuth without requiring any real
credential:

* release APKs must receive TRAKT_CLIENT_ID / SIMKL_CLIENT_ID / TMDB_API_KEY
  via env on the Assemble step ONLY (never workflow env, never the test step)
* credentialValue must resolve process env BEFORE local.properties, so the
  keyless-test placeholder (`ci-placeholder-client-id`) can never be baked
  into a release APK again (Trakt `invalid_client` device failure)
* keyless CI stays keyless: no secret refs in ci.yml, placeholder intact
* TRAKT_CLIENT_SECRET must never be wired (Trakt issued none — PKCE client)
* Infrastructure Verify keeps receiving the IDs for its registration checks
* the BuildConfig fields and BuildConfig-backed client defaults exist

Run: python3 .github/scripts/test_oauth_wiring.py -v
"""

from __future__ import annotations

import re
import unittest

import yaml

RELEASE = yaml.safe_load(open(".github/workflows/release.yml"))
CI = yaml.safe_load(open(".github/workflows/ci.yml"))
INFRA = yaml.safe_load(open(".github/workflows/infra-verify.yml"))
GRADLE = open("core/build.gradle.kts").read()
TRAKT_SRC = open("core/src/main/java/com/tavro/core/sync/trakt/TraktClient.kt").read()
SIMKL_SRC = open("core/src/main/java/com/tavro/core/sync/simkl/SimklClient.kt").read()

OAUTH_SECRETS = ("TRAKT_CLIENT_ID", "SIMKL_CLIENT_ID", "TMDB_API_KEY")
SECRET_REF = "${{ secrets.%s }}"


def steps(workflow: dict, job: str) -> list:
    return workflow["jobs"][job]["steps"]


def env_of(step: dict) -> dict:
    return step.get("env") or {}


class ReleaseAssembleScopeTests(unittest.TestCase):
    """The three production IDs reach the Assemble step — and only it."""

    def setUp(self):
        self.steps = steps(RELEASE, "build-release")
        self.assemble = next(
            s for s in self.steps if s.get("name") == "Assemble Release APK"
        )

    def test_assemble_receives_all_three_ids(self):
        env = env_of(self.assemble)
        for name in OAUTH_SECRETS:
            with self.subTest(secret=name):
                self.assertEqual(env.get(name), SECRET_REF % name,
                                 f"Assemble step must reference secrets.{name}")

    def test_no_workflow_or_job_level_env(self):
        self.assertNotIn("env", RELEASE)
        self.assertNotIn("env", RELEASE["jobs"]["build-release"])

    def test_no_other_step_receives_the_ids(self):
        for s in self.steps:
            if s.get("name") == "Assemble Release APK":
                continue
            for name in OAUTH_SECRETS:
                with self.subTest(step=s.get("name"), secret=name):
                    self.assertNotIn(name, env_of(s),
                                     f"{name} must not leak into step {s.get('name')}")

    def test_test_step_is_keyless(self):
        test_step = next(s for s in self.steps if s.get("name") == "Run Unit Tests")
        self.assertEqual(env_of(test_step), {})

    def test_trakt_secret_never_wired_anywhere(self):
        raw = open(".github/workflows/release.yml").read()
        self.assertNotIn(SECRET_REF % "TRAKT_CLIENT_SECRET", raw,
                         "PKCE public client: no Trakt secret may be wired")

    def test_placeholder_still_written_for_keyless_tests(self):
        raw = open(".github/workflows/release.yml").read()
        self.assertIn("TRAKT_CLIENT_ID=ci-placeholder-client-id", raw,
                      "keyless tests require the TRAKT placeholder in local.properties")
        self.assertNotIn("SIMKL_CLIENT_ID=", raw,
                         "no Simkl placeholder may exist (env must be the only source)")


class CiKeylessTests(unittest.TestCase):
    """ci.yml must never receive credentials (PR #15 invariant)."""

    def test_no_secret_refs_for_ids_in_ci(self):
        raw = open(".github/workflows/ci.yml").read()
        for name in OAUTH_SECRETS + ("TRAKT_CLIENT_SECRET",):
            with self.subTest(secret=name):
                self.assertNotIn(SECRET_REF % name, raw)

    def test_placeholder_intact_for_keyless_suite(self):
        raw = open(".github/workflows/ci.yml").read()
        self.assertIn("TRAKT_CLIENT_ID=ci-placeholder-client-id", raw)
        self.assertIn("TRAKT_CLIENT_SECRET=", raw)

    def test_ci_runs_wiring_tests(self):
        names = [s.get("name", "") for s in steps(CI, "build-and-test")]
        self.assertIn("OAuth client wiring tests", names)


class CredentialResolutionTests(unittest.TestCase):
    """credentialValue: env FIRST, so placeholders can never shadow secrets."""

    def test_env_precedes_local_properties(self):
        m = re.search(
            r"fun credentialValue\(.*?\n(.*?)\n(?=(?:fun |val |/\*\*|android ))",
            GRADLE, re.S)
        self.assertIsNotNone(m, "credentialValue function not found")
        body = m.group(1)
        env_idx = body.find("System.getenv(name)")
        props_idx = body.find("localProperties.getProperty(name)")
        self.assertGreater(env_idx, -1, "env lookup missing")
        self.assertGreater(props_idx, -1, "local.properties lookup missing")
        self.assertLess(env_idx, props_idx,
                        "process env must be consulted BEFORE local.properties")

    def test_blank_values_fall_through(self):
        self.assertEqual(GRADLE.count('takeIf { it.isNotBlank() }'), 2,
                         "both sources must skip blank values")

    def test_buildconfig_fields_exist(self):
        for name in OAUTH_SECRETS + ("TRAKT_CLIENT_SECRET",):
            with self.subTest(field=name):
                self.assertIn(f'buildConfigField("String", "{name}"', GRADLE)


class ClientSourceTests(unittest.TestCase):
    """Clients read their IDs from BuildConfig — no other source."""

    def test_trakt_defaults_from_buildconfig(self):
        self.assertIn("val DEFAULT_CLIENT_ID: String = BuildConfig.TRAKT_CLIENT_ID",
                      TRAKT_SRC)

    def test_simkl_default_from_buildconfig(self):
        self.assertIn("val DEFAULT_CLIENT_ID: String = BuildConfig.SIMKL_CLIENT_ID",
                      SIMKL_SRC)

    def test_authorize_urls_send_client_id_param(self):
        # value-agnostic: the parameter must exist in both builders
        self.assertIn("client_id=$clientId", TRAKT_SRC)
        self.assertIn("client_id=$clientId", SIMKL_SRC)


class InfraVerifyWiringTests(unittest.TestCase):
    """Registration checks keep their inputs (unchanged split-brain guard)."""

    def test_infra_receives_both_ids(self):
        env_names = set()
        for s in steps(INFRA, "verify"):
            env_names.update(env_of(s).keys())
        self.assertIn("TRAKT_CLIENT_ID", env_names)
        self.assertIn("SIMKL_CLIENT_ID", env_names)

    # --- OAuth UX: Custom Tabs launch, callback parsing, state persistence ---

    @staticmethod
    def read(path: str) -> str:
        with open(path, encoding="utf-8") as fh:
            return fh.read()

    def test_release_credential_guard_present(self):
        """Release assembly fails fast (names only) on blank credentials."""
        build = self.read("core/build.gradle.kts")
        self.assertIn("Release build blocked", build)
        self.assertIn("assembleRelease", build)
        self.assertIn("bundleRelease", build)
        for name in ("TRAKT_CLIENT_ID", "SIMKL_CLIENT_ID", "TMDB_API_KEY"):
            self.assertIn(name, build)

    def test_dialogs_launch_via_browser_never_webview(self):
        """Auth URLs open through OAuthBrowser (Custom Tabs), not uriHandler."""
        dialogs = self.read(
            "app/src/main/java/com/tavro/ui/settings/components/"
            "IntegrationConnectDialogs.kt"
        )
        self.assertIn("OAuthBrowser.launch(", dialogs)
        self.assertNotIn("uriHandler.openUri(authUrl)", dialogs)
        browser = self.read(
            "app/src/main/java/com/tavro/ui/browser/OAuthBrowser.kt"
        )
        self.assertIn("CustomTabsIntent", browser)
        self.assertIn("CATEGORY_BROWSABLE", browser)

    def test_custom_tabs_dependency_declared(self):
        toml = self.read("gradle/libs.versions.toml")
        self.assertIn("androidx-browser", toml)
        app_gradle = self.read("app/build.gradle.kts")
        self.assertIn("libs.androidx.browser", app_gradle)

    def test_callback_parsing_state_and_bus_wiring(self):
        """Pure callback parser + event bus wired into MainActivity."""
        parser = self.read(
            "core/src/main/java/com/tavro/core/sync/oauth/OAuthCallback.kt"
        )
        for symbol in ("fun parse(", "fun stateMatches(",
                       "fun isExpiredError(", "fun userMessage("):
            self.assertIn(symbol, parser)
        bus = self.read(
            "app/src/main/java/com/tavro/ui/settings/components/"
            "OAuthCallbackBus.kt"
        )
        self.assertIn("object OAuthCallbackBus", bus)
        main = self.read("app/src/main/java/com/tavro/MainActivity.kt")
        self.assertIn("OAuthCallback.parse(", main)
        self.assertIn("publishOAuthFailure(", main)
        self.assertIn("stateMatches(", main)

    def test_pending_state_persisted_with_verifier(self):
        """State is persisted beside the PKCE verifier on both launches."""
        dialogs = self.read(
            "app/src/main/java/com/tavro/ui/settings/components/"
            "IntegrationConnectDialogs.kt"
        )
        self.assertGreaterEqual(dialogs.count('putString("pending_state"'), 2)
        main = self.read("app/src/main/java/com/tavro/MainActivity.kt")
        self.assertGreaterEqual(main.count('getString("pending_state", null)'), 2)

    def test_oauth_regression_tests_present(self):
        import os
        path = ("core/src/test/java/com/tavro/core/sync/oauth/"
                "OAuthCallbackTest.kt")
        self.assertTrue(os.path.exists(path), "OAuthCallbackTest.kt must exist")
        body = self.read(path)
        self.assertGreaterEqual(body.count("@Test"), 10)


if __name__ == "__main__":
    unittest.main(verbosity=2)
