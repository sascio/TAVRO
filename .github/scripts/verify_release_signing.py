#!/usr/bin/env python3
"""Verify a built release APK is signed with the TAVRO production certificate.

Checks (in order):
  1. exactly one APK exists and it is not an *-unsigned.apk artifact;
  2. the APK verifies with Android build tools (apksigner, keytool fallback);
  3. the signing certificate is NOT the well-known Android debug certificate;
  4. optionally, the certificate matches the pinned SHA-1
     (secret TAVRO_RELEASE_CERT_SHA1) when configured.

On success, emits the certificate SHA-1/SHA-256 fingerprints as a workflow
notice so they can be recorded in RELEASE_SIGNING.md and the Google Cloud
OAuth console. Certificate fingerprints are public values; no private signing
material is ever read or printed here.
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


def fail(msg: str) -> None:
    print(f"::error title=Release signature verification::{msg}")
    sys.exit(1)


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
    """Return (dn, sha1_hex, sha256_hex) for the APK signer certificate."""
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
    fail(
        "Could not extract the signer certificate with apksigner or keytool. "
        f"apksigner={'found' if apksigner else 'missing'}. "
        f"sig_block_magic={facts['sig_block_magic']} "
        f"keytool_out={keytool_out[:200]!r}"
    )
    raise AssertionError("unreachable")


def main() -> None:
    apk_dir = sys.argv[1] if len(sys.argv) > 1 else "app/build/outputs/apk/release"
    apks = sorted(glob.glob(os.path.join(apk_dir, "*.apk")))
    if not apks:
        fail(f"No APK found in {apk_dir}")
    if len(apks) > 1:
        fail(f"Expected exactly one release APK, found: {[os.path.basename(a) for a in apks]}")
    apk = apks[0]
    if "unsigned" in os.path.basename(apk).lower():
        fail(f"Release APK is unsigned: {apk} — production signing is not provisioned")

    dn, sha1, sha256 = inspect_cert(apk)

    if sha1 == DEBUG_CERT_SHA1 or "Android Debug" in dn:
        fail(
            f"{os.path.basename(apk)} is signed with the DEBUG certificate "
            f"(SHA-1={sha1}, DN={dn}) — refusing to publish a debug-signed release."
        )

    expected = os.environ.get("TAVRO_RELEASE_CERT_SHA1", "").strip()
    if expected:
        expected_norm = expected.replace(":", "").upper()
        if sha1 != expected_norm:
            fail(
                f"Signer SHA-1 {sha1} does not match the pinned production "
                f"certificate {expected_norm} (secret TAVRO_RELEASE_CERT_SHA1)."
            )
        pin_note = "matches pinned TAVRO_RELEASE_CERT_SHA1"
    else:
        pin_note = "no pin configured (optional secret TAVRO_RELEASE_CERT_SHA1)"

    print(f"APK: {apk}")
    print(f"Signer DN: {dn}")
    print(f"Certificate SHA-1: {sha1}")
    print(f"Certificate SHA-256: {sha256}")
    print(f"Pin check: {pin_note}")
    print(
        "::notice title=Production release certificate::"
        f"SHA-1={sha1} | SHA-256={sha256} | {pin_note} | "
        "record both fingerprints in RELEASE_SIGNING.md §Fingerprints and add "
        "the SHA-1 to the Google Cloud OAuth Android credential"
    )


if __name__ == "__main__":
    main()
