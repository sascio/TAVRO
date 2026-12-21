#!/usr/bin/env python3
"""Unit tests for verify_release_signing.py (SHA-256 pin migration).

Covers: matching SHA-256, mismatched SHA-256, missing secret (no SHA-1
fallback), malformed fingerprints, SHA-1 diagnostic-only reporting, debug
cert rejection, certificate-unreadable and structural failures.

Run: python3 .github/scripts/test_verify_release_signing.py -v
"""

from __future__ import annotations

import contextlib
import io
import os
import tempfile
import unittest

import verify_release_signing as vrs

# Owner-provisioned production certificate (public fingerprints, recorded in
# RELEASE_SIGNING.md §5 and emitted by the release workflow).
PROD_SHA256 = "025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA"
PROD_SHA1 = "026787B9883764FDA17A3FFC0D4F4D667C16864A"
PROD_DN = "CN=Saif Ali, OU=Tavro, O=Tavro, L=Araria, ST=Bihar, C=91"


def call_run(env: dict, dn: str = PROD_DN, sha1: str = PROD_SHA1,
             sha256: str = PROD_SHA256, reader=None, argv=None) -> tuple[int, str]:
    """Run run_verify against a temp dir containing one fake APK."""
    with tempfile.TemporaryDirectory() as tmp:
        apk = os.path.join(tmp, "app-release.apk")
        with open(apk, "wb") as fh:
            fh.write(b"fake-apk-bytes")
        if reader is None:
            reader = lambda _apk: (dn, sha1, sha256)  # noqa: E731
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            code = vrs.run_verify(argv if argv is not None else [tmp], env,
                                  cert_reader=reader)
        return code, buf.getvalue()


class Sha256PinTests(unittest.TestCase):
    def test_matching_sha256_passes(self):
        code, out = call_run({vrs.SHA256_PIN_ENV: PROD_SHA256})
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn("matches secret TAVRO_RELEASE_CERT_SHA256", out)
        self.assertIn(f"SHA-256={PROD_SHA256}", out)
        self.assertIn(f"SHA-1={PROD_SHA1}", out)

    def test_matching_sha256_normalizes_case_and_colons(self):
        messy = ":".join(PROD_SHA256[i:i + 2] for i in range(0, 64, 2)).lower()
        code, out = call_run({vrs.SHA256_PIN_ENV: messy})
        self.assertEqual(code, vrs.EXIT_OK, out)

    def test_mismatched_sha256_fails(self):
        other = "AB" * 32
        code, out = call_run({vrs.SHA256_PIN_ENV: other})
        self.assertEqual(code, vrs.EXIT_PIN_MISMATCH, out)
        self.assertIn("::error title=SHA-256 pin mismatch::", out)
        self.assertIn("SHA-256 verification FAILED", out)
        self.assertIn(PROD_SHA256, out)   # actual cert fingerprint shown
        self.assertIn(other, out)         # pinned value shown for diagnosis
        # must NOT be reported as success in any form
        self.assertNotIn("matches secret TAVRO_RELEASE_CERT_SHA256", out)

    def test_missing_secret_fails_without_sha1_fallback(self):
        # Even with a (correct) legacy SHA-1 secret present, the missing
        # SHA-256 pin must fail — no silent fallback to SHA-1.
        code, out = call_run({vrs.SHA1_LEGACY_PIN_ENV: PROD_SHA1})
        self.assertEqual(code, vrs.EXIT_PIN_MISSING, out)
        self.assertIn("::error title=SHA-256 pin secret missing::", out)
        self.assertIn("TAVRO_RELEASE_CERT_SHA256", out)
        self.assertIn("never falling back to SHA-1", out)
        self.assertNotIn("matches secret", out)

    def test_missing_secret_env_empty_string(self):
        code, out = call_run({vrs.SHA256_PIN_ENV: "   "})
        self.assertEqual(code, vrs.EXIT_PIN_MISSING, out)
        self.assertIn("missing or empty", out)

    def test_malformed_pins_rejected(self):
        bad_values = [
            "AB" * 31,              # 62 digits — too short
            "AB" * 33,              # 66 digits — too long
            "ZZ" * 32,              # non-hex characters
            "0x" + PROD_SHA256[2:], # forbidden prefix
            PROD_SHA256[:63],       # 63 digits
        ]
        for bad in bad_values:
            with self.subTest(pin=bad[:16]):
                code, out = call_run({vrs.SHA256_PIN_ENV: bad})
                self.assertEqual(code, vrs.EXIT_PIN_MALFORMED, out)
                self.assertIn("::error title=SHA-256 pin malformed::", out)
                self.assertIn("malformed", out)
                self.assertNotIn("matches secret", out)

    def test_malformed_pin_message_truncates_input(self):
        evil = "Q" * 5000
        code, out = call_run({vrs.SHA256_PIN_ENV: evil})
        self.assertEqual(code, vrs.EXIT_PIN_MALFORMED, out)
        self.assertNotIn("Q" * 100, out)  # never echo a long raw value


class Sha1DiagnosticTests(unittest.TestCase):
    def test_sha1_always_reported(self):
        code, out = call_run({vrs.SHA256_PIN_ENV: PROD_SHA256})
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn(f"Certificate SHA-1: {PROD_SHA1}", out)
        self.assertIn("(compatibility/diagnostics)", out)

    def test_legacy_sha1_match_is_diagnostic_notice(self):
        code, out = call_run({
            vrs.SHA256_PIN_ENV: PROD_SHA256,
            vrs.SHA1_LEGACY_PIN_ENV: PROD_SHA1,
        })
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn("::notice title=SHA-1 diagnostic::", out)
        self.assertIn("legacy TAVRO_RELEASE_CERT_SHA1 matches", out)
        self.assertIn("diagnostic-only", out)

    def test_legacy_sha1_match_normalizes_case_and_colons(self):
        messy = ":".join(PROD_SHA1[i:i + 2] for i in range(0, 40, 2)).lower()
        code, out = call_run({
            vrs.SHA256_PIN_ENV: PROD_SHA256,
            vrs.SHA1_LEGACY_PIN_ENV: messy,
        })
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn("matches", out)

    def test_legacy_sha1_mismatch_warns_but_does_not_gate(self):
        code, out = call_run({
            vrs.SHA256_PIN_ENV: PROD_SHA256,
            vrs.SHA1_LEGACY_PIN_ENV: "11" * 20,
        })
        self.assertEqual(code, vrs.EXIT_OK, out)  # diagnostic-only: never gates
        self.assertIn("::warning title=SHA-1 diagnostic::", out)
        self.assertIn("MISMATCH", out)
        self.assertIn("diagnostic-only", out)

    def test_legacy_sha1_malformed_warns_but_does_not_gate(self):
        code, out = call_run({
            vrs.SHA256_PIN_ENV: PROD_SHA256,
            vrs.SHA1_LEGACY_PIN_ENV: "not-a-fingerprint",
        })
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn("::warning title=SHA-1 diagnostic::", out)
        self.assertIn("malformed", out)
        self.assertIn("never gates", out)

    def test_legacy_sha1_absent_notice(self):
        code, out = call_run({vrs.SHA256_PIN_ENV: PROD_SHA256})
        self.assertEqual(code, vrs.EXIT_OK, out)
        self.assertIn("legacy TAVRO_RELEASE_CERT_SHA1 not set", out)
        self.assertIn("diagnostic-only", out)


class OtherGuardTests(unittest.TestCase):
    def test_debug_certificate_rejected(self):
        code, out = call_run(
            {vrs.SHA256_PIN_ENV: PROD_SHA256},
            dn="C=US, O=Android, CN=Android Debug",
            sha1=vrs.DEBUG_CERT_SHA1,
            sha256=PROD_SHA256,
        )
        self.assertEqual(code, vrs.EXIT_DEBUG_CERT, out)
        self.assertIn("::error title=Debug certificate rejected::", out)
        self.assertIn("DEBUG certificate", out)

    def test_certificate_unreadable_distinct_error(self):
        def boom(_apk):
            raise vrs.CertUnreadable(
                "APK certificate could not be read with apksigner or keytool: "
                "no signature found"
            )

        code, out = call_run({vrs.SHA256_PIN_ENV: PROD_SHA256}, reader=boom)
        self.assertEqual(code, vrs.EXIT_CERT_UNREADABLE, out)
        self.assertIn("::error title=APK certificate unreadable::", out)
        self.assertIn("could not be read", out)
        self.assertNotIn("matches secret", out)

    def test_unparsable_certificate_fingerprint_is_unreadable(self):
        # tool output that does not yield a full hex fingerprint
        code, out = call_run(
            {vrs.SHA256_PIN_ENV: PROD_SHA256},
            sha256="not-hex-at-all",
        )
        self.assertEqual(code, vrs.EXIT_CERT_UNREADABLE, out)
        self.assertIn("could not parse certificate SHA-256", out)

    def test_structural_no_apk(self):
        buf = io.StringIO()
        with tempfile.TemporaryDirectory() as tmp:
            with contextlib.redirect_stdout(buf):
                code = vrs.run_verify([tmp], {vrs.SHA256_PIN_ENV: PROD_SHA256},
                                      cert_reader=lambda a: (PROD_DN, PROD_SHA1, PROD_SHA256))
        self.assertEqual(code, vrs.EXIT_STRUCTURAL)
        self.assertIn("No APK found", buf.getvalue())

    def test_structural_unsigned_filename(self):
        buf = io.StringIO()
        with tempfile.TemporaryDirectory() as tmp:
            with open(os.path.join(tmp, "app-release-unsigned.apk"), "wb") as fh:
                fh.write(b"x")
            with contextlib.redirect_stdout(buf):
                code = vrs.run_verify([tmp], {vrs.SHA256_PIN_ENV: PROD_SHA256},
                                      cert_reader=lambda a: (PROD_DN, PROD_SHA1, PROD_SHA256))
        self.assertEqual(code, vrs.EXIT_STRUCTURAL)
        self.assertIn("unsigned", buf.getvalue())

    def test_pin_checked_before_anything_reports_success(self):
        # mismatch path must not print the success notice at all
        code, out = call_run({vrs.SHA256_PIN_ENV: "CD" * 32})
        self.assertEqual(code, vrs.EXIT_PIN_MISMATCH, out)
        self.assertNotIn("Production release certificate", out)
        self.assertNotIn("SHA-256 pin: matches", out)


class NormalizeHexTests(unittest.TestCase):
    def test_normalizes_case_colons_spaces(self):
        raw = " 02 :5e D8 8b 70 7c 68 f6 74 ac 2c 92 32 b1 bb f3 34 75 66 08 2c 20 93 a7 c7 d4 cc dd 1c 2e 47 aa "
        got = vrs.normalize_hex(raw, length=64, label="test")
        self.assertEqual(got, PROD_SHA256)

    def test_rejects_wrong_length_and_nonhex(self):
        for bad in ("", "   ", "AB" * 31, "zz" * 32, "0x" + "ab" * 31):
            with self.subTest(bad=bad[:12]):
                with self.assertRaises(vrs.MalformedFingerprint):
                    vrs.normalize_hex(bad, length=64, label="test")


if __name__ == "__main__":
    unittest.main(verbosity=2)
