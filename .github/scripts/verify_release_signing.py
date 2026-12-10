#!/usr/bin/env python3
"""Verify a built release APK is signed with the TAVRO production certificate.

Primary identity check: the APK signer certificate's **SHA-256** fingerprint
must equal the value of the GitHub Actions secret ``TAVRO_RELEASE_CERT_SHA256``
(required — there is NO fallback to SHA-1 when it is missing, malformed, or
mismatched).

Checks (in order):
  1. exactly one APK exists and it is not an *-unsigned.apk artifact;
  2. the APK certificate can be read (apksigner, keytool fallback);
  3. the signing certificate is NOT the well-known Android debug certificate;
  4. SHA-256 pin: secret present, well-formed (exactly 64 hex digits,
     case/colon/space insensitive after normalization), and equal to the
     certificate SHA-256;
  5. SHA-1: always extracted and reported for compatibility/diagnostics; the
     legacy secret ``TAVRO_RELEASE_CERT_SHA1``, when set, is DIAGNOSTIC-ONLY —
     it never gates the build and never substitutes for the SHA-256 pin.

Exit codes:
  0 ok
  1 structural problem (no APK / multiple APKs / unsigned filename)
  2 APK certificate could not be read
  3 debug certificate rejected
  4 SHA-256 pin secret missing or empty
  5 SHA-256 pin malformed
  6 SHA-256 pin mismatch

Certificate fingerprints are public values; no private signing material,
passwords, or keystore bytes are ever read or printed here.
"""

from __future__ import annotations

import glob
import os
import re
import shutil
import subprocess
import sys

# Well-known SHA-1 of the Android debug keystore certificate (CN=Android Debug).
DEBUG_CERT_SHA1 = "61ED377E85D386A8DFEE6B864BD85B0BFAA5AF81"

SHA256_PIN_ENV = "TAVRO_RELEASE_CERT_SHA256"      # primary, gating
SHA1_LEGACY_PIN_ENV = "TAVRO_RELEASE_CERT_SHA1"   # legacy, diagnostic-only

EXIT_OK = 0
EXIT_STRUCTURAL = 1
EXIT_CERT_UNREADABLE = 2
EXIT_DEBUG_CERT = 3
EXIT_PIN_MISSING = 4
EXIT_PIN_MALFORMED = 5
EXIT_PIN_MISMATCH = 6


class VerifyError(Exception):
    """Base class for all verification failures (distinct title + exit code)."""

    exit_code = EXIT_STRUCTURAL
    title = "Release signature verification"

    def __init__(self, message: str) -> None:
        super().__init__(message)
        self.message = message


class ApkStructuralError(VerifyError):
    exit_code = EXIT_STRUCTURAL
    title = "Release signature verification"


class CertUnreadable(VerifyError):
    exit_code = EXIT_CERT_UNREADABLE
    title = "APK certificate unreadable"


class DebugCertRejected(VerifyError):
    exit_code = EXIT_DEBUG_CERT
    title = "Debug certificate rejected"


class PinMissing(VerifyError):
    exit_code = EXIT_PIN_MISSING
    title = "SHA-256 pin secret missing"


class PinMalformed(VerifyError):
    exit_code = EXIT_PIN_MALFORMED
    title = "SHA-256 pin malformed"


class PinMismatch(VerifyError):
    exit_code = EXIT_PIN_MISMATCH
    title = "SHA-256 pin mismatch"


class MalformedFingerprint(ValueError):
    """Internal: a fingerprint string did not normalize to N hex digits."""


def normalize_hex(raw: object, *, length: int, label: str) -> str:
    """Normalize a hex fingerprint: trim, drop colons/spaces, uppercase.

    Raises MalformedFingerprint for blank input or a value that is not
    exactly `length` hex digits after normalization. The error never echoes
    more than a short truncated prefix of the input.
    """
    text = "" if raw is None else str(raw)
    if not text.strip():
        raise MalformedFingerprint(f"{label} is empty")
    compact = re.sub(r"[\s:]", "", text.strip())
    pattern = "[0-9A-Fa-f]{" + str(length) + "}"
    if not re.fullmatch(pattern, compact):
        shown = compact[:24] + ("…" if len(compact) > 24 else "")
        raise MalformedFingerprint(
            f"{label} is malformed: expected exactly {length} hexadecimal "
            f"digits (colons/spaces allowed), got {len(compact)} after "
            f"normalization: {shown!r}"
        )
    return compact.upper()


def normalize_apk_fingerprint(raw: object, *, length: int, label: str) -> str:
    """Normalize a fingerprint parsed from tool output → CertUnreadable on bad input."""
    try:
        return normalize_hex(raw, length=length, label=label)
    except MalformedFingerprint as exc:
        raise CertUnreadable(
            f"could not parse {label} from the certificate output: {exc}"
        ) from exc


def resolve_sha256_pin(env: dict) -> str:
    """Read + validate the PRIMARY pin (TAVRO_RELEASE_CERT_SHA256).

    Missing/blank → PinMissing (explicitly NO SHA-1 fallback).
    Malformed     → PinMalformed.
    """
    raw = env.get(SHA256_PIN_ENV, "")
    if raw is None or not str(raw).strip():
        raise PinMissing(
            f"secret {SHA256_PIN_ENV} is missing or empty — the SHA-256 pin "
            "is REQUIRED to publish a release; refusing to verify and never "
            "falling back to SHA-1. Set it as documented in RELEASE_SIGNING.md §3."
        )
    try:
        return normalize_hex(raw, length=64, label=f"secret {SHA256_PIN_ENV}")
    except MalformedFingerprint as exc:
        raise PinMalformed(str(exc)) from exc


def verify_sha256_pin(sha256: str, env: dict) -> str:
    """Gate the build on the SHA-256 pin. Returns the normalized pin on match."""
    pin = resolve_sha256_pin(env)  # raises PinMissing / PinMalformed first
    if sha256 != pin:
        raise PinMismatch(
            f"SHA-256 verification FAILED: certificate SHA-256 {sha256} does "
            f"not match pinned secret {SHA256_PIN_ENV} ({pin})."
        )
    return pin


def legacy_sha1_diagnostic(sha1: str, env: dict) -> tuple[str, str]:
    """Diagnostic-only evaluation of the legacy TAVRO_RELEASE_CERT_SHA1 secret.

    Returns (annotation_level, message). Never raises, never gates: a
    missing/malformed/mismatched legacy pin only produces a notice/warning.
    """
    raw = env.get(SHA1_LEGACY_PIN_ENV, "")
    if raw is None or not str(raw).strip():
        return (
            "notice",
            f"legacy {SHA1_LEGACY_PIN_ENV} not set — SHA-1 stays "
            "diagnostic-only (never gates; SHA-256 pin is authoritative)",
        )
    try:
        legacy = normalize_hex(raw, length=40, label=f"legacy {SHA1_LEGACY_PIN_ENV}")
    except MalformedFingerprint as exc:
        return (
            "warning",
            f"legacy {SHA1_LEGACY_PIN_ENV} is malformed and was ignored "
            f"(diagnostic-only, never gates): {exc}",
        )
    if legacy == sha1:
        return (
            "notice",
            f"legacy {SHA1_LEGACY_PIN_ENV} matches certificate SHA-1 "
            "(diagnostic-only)",
        )
    return (
        "warning",
        f"legacy {SHA1_LEGACY_PIN_ENV} MISMATCH ({legacy} != {sha1}) — "
        "diagnostic-only; the build is gated by the SHA-256 pin instead",
    )


def find_apksigner() -> str | None:
    candidates = []
    for root in (
        os.environ.get("ANDROID_HOME", ""),
        os.environ.get("ANDROID_SDK_ROOT", ""),
        "/usr/local/lib/android/sdk",
        os.path.expanduser("~/Android/Sdk"),
    ):
        if root:
            candidates.extend(glob.glob(os.path.join(root, "build-tools", "*", "apksigner")))
    # prefer the NEWEST build-tools apksigner (string sort puts "9.0.0" last,
    # but two-digit majors dominate on runners; newest understands newest schemes)
    for path in sorted(set(candidates), reverse=True):
        if os.path.isfile(path) and os.access(path, os.X_OK):
            return path
    which = shutil.which("apksigner")
    return which


def run(cmd: list[str]) -> str:
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
    return (proc.stdout or "") + (proc.stderr or "")


def apk_facts(apk: str) -> dict:
    """Structural facts about the APK's signature blocks (public info only)."""
    import zipfile
    facts = {"size": os.path.getsize(apk)}
    try:
        with zipfile.ZipFile(apk) as zf:
            facts["v1_signer_files"] = [
                n for n in zf.namelist()
                if n.startswith("META-INF/")
                and (n.endswith(".RSA") or n.endswith(".DSA") or n.endswith(".EC"))
            ]
    except Exception as e:  # noqa: BLE001
        facts["v1_signer_files"] = [f"<zip error: {e}>"]
    # APK Signing Block magic (v2/v3) lives just before the central directory.
    with open(apk, "rb") as fh:
        data = fh.read()
    facts["sig_block_magic"] = b"APK Sig Block 42" in data
    return facts


def inspect_cert(apk: str) -> tuple[str, str, str]:
    """Return (dn, sha1_hex, sha256_hex) for the APK signer certificate.

    Raises CertUnreadable when neither apksigner nor keytool can produce a
    certificate (the caller maps this to exit code 2 with a distinct error).
    """
    apksigner = find_apksigner()
    facts = apk_facts(apk)
    apk_sig_out = ""
    if apksigner:
        apk_sig_out = run([apksigner, "verify", "--print-certs", apk])
        # Accept both apksigner output formats:
        #   modern: "Signer #1 certificate SHA-1: AA:BB:..."
        #   legacy: "V2 Signer: certificate SHA-1 digest: aabbcc..." (no colons)
        sha1 = re.search(r"certificate SHA-1(?: digest)?:\s*([0-9A-Fa-f:]+)", apk_sig_out, re.IGNORECASE)
        sha256 = re.search(r"certificate SHA-256(?: digest)?:\s*([0-9A-Fa-f:]+)", apk_sig_out, re.IGNORECASE)
        dn = re.search(r"certificate DN:\s*(.+)", apk_sig_out)
        if sha1 and sha256:
            print(
                "::notice title=APK signature facts::"
                f"size={facts['size']} v1_signer_files={facts['v1_signer_files']} "
                f"sig_block_magic={facts['sig_block_magic']} "
                f"apksigner={os.path.basename(os.path.dirname(apksigner))} "
                f"apksigner_out={apk_sig_out.strip()[:400]!r}"
            )
            return (
                dn.group(1).strip() if dn else "?",
                sha1.group(1).replace(":", "").upper(),
                sha256.group(1).replace(":", "").upper(),
            )
    # Fallback: JDK tooling (v1/JAR signature present in the APK).
    keytool_out = run(["keytool", "-printcert", "-jarfile", apk])
    sha1 = re.search(r"SHA1:\s*([0-9A-Fa-f:]+)", keytool_out)
    sha256 = re.search(r"SHA256:\s*([0-9A-Fa-f:]+)", keytool_out)
    owner = re.search(r"Owner:\s*(.+)", keytool_out)
    if sha1 and sha256:
        print(
            "::notice title=APK signature facts::"
            f"size={facts['size']} v1_signer_files={facts['v1_signer_files']} "
            f"sig_block_magic={facts['sig_block_magic']} (verdict from keytool)"
        )
        return (
            owner.group(1).strip() if owner else "?",
            sha1.group(1).replace(":", "").upper(),
            sha256.group(1).replace(":", "").upper(),
        )
    # Emit full diagnostics so the failure is self-explaining in annotations.
    print(
        "::error title=APK signature facts::"
        f"size={facts['size']} v1_signer_files={facts['v1_signer_files']} "
        f"sig_block_magic={facts['sig_block_magic']} "
        f"apksigner={'found: ' + apksigner if apksigner else 'missing'} "
        f"apksigner_out={apk_sig_out.strip()[:500]!r} "
        f"keytool_out={keytool_out.strip()[:300]!r}"
    )
    raise CertUnreadable(
        "APK certificate could not be read with apksigner or keytool. "
        f"apksigner={'found' if apksigner else 'missing'}. "
        f"sig_block_magic={facts['sig_block_magic']} "
        f"keytool_out={keytool_out[:200]!r}"
    )


def run_verify(argv: list[str], env: dict, cert_reader=None) -> int:
    """Full verification pipeline. Returns an exit code; never raises VerifyError.

    `cert_reader` is injectable for tests (defaults to inspect_cert).
    """
    apk_dir = argv[0] if argv else "app/build/outputs/apk/release"
    try:
        apks = sorted(glob.glob(os.path.join(apk_dir, "*.apk")))
        if not apks:
            raise ApkStructuralError(f"No APK found in {apk_dir}")
        if len(apks) > 1:
            raise ApkStructuralError(
                f"Expected exactly one release APK, found: {[os.path.basename(a) for a in apks]}"
            )
        apk = apks[0]
        if "unsigned" in os.path.basename(apk).lower():
            raise ApkStructuralError(
                f"Release APK is unsigned: {apk} — production signing is not provisioned"
            )

        reader = cert_reader if cert_reader is not None else inspect_cert
        dn, sha1_raw, sha256_raw = reader(apk)
        sha1 = normalize_apk_fingerprint(sha1_raw, length=40, label="certificate SHA-1")
        sha256 = normalize_apk_fingerprint(sha256_raw, length=64, label="certificate SHA-256")

        if sha1 == DEBUG_CERT_SHA1 or "Android Debug" in dn:
            raise DebugCertRejected(
                f"{os.path.basename(apk)} is signed with the DEBUG certificate "
                f"(SHA-1={sha1}, DN={dn}) — refusing to publish a debug-signed release."
            )

        # Primary gate: SHA-256 pin (raises PinMissing/PinMalformed/PinMismatch).
        verify_sha256_pin(sha256, env)

        legacy_level, legacy_msg = legacy_sha1_diagnostic(sha1, env)

        print(f"APK: {apk}")
        print(f"Signer DN: {dn}")
        print(f"Certificate SHA-1: {sha1} (compatibility/diagnostics)")
        print(f"Certificate SHA-256: {sha256}")
        print(f"SHA-256 pin: matches secret {SHA256_PIN_ENV} (primary, gating)")
        if legacy_level == "warning":
            print(f"::warning title=SHA-1 diagnostic::{legacy_msg}")
        else:
            print(f"::notice title=SHA-1 diagnostic::{legacy_msg}")
        print(
            "::notice title=Production release certificate::"
            f"SHA-256={sha256} (pinned, primary) | SHA-1={sha1} (diagnostics) | "
            f"DN={dn} | {legacy_msg} | record fingerprints in "
            "RELEASE_SIGNING.md §Fingerprints and add the SHA-1 to the "
            "Google Cloud OAuth Android credential"
        )
        return EXIT_OK
    except VerifyError as exc:
        print(f"::error title={exc.title}::{exc.message}")
        return exc.exit_code


def main() -> int:
    return run_verify(sys.argv[1:], os.environ)


if __name__ == "__main__":
    sys.exit(main())
