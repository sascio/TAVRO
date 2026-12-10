#!/usr/bin/env python3
"""Audit published/built APK signatures — evidence gathering, not a gate.

Collects:
  1. the APK attached to the published v1.0.0 GitHub release → signer cert;
  2. the debug APK artifact from the most recent successful TAVRO CI run → signer cert;
  3. comparison of the two (tells whether the CI debug keystore is stable
     across runs or ephemeral per-run).

Emits workflow annotations with certificate fingerprints (public values only).
Exits non-zero only when evidence could not be collected/inspected.
"""

from __future__ import annotations

import glob
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import zipfile

API = "https://api.github.com"
DEBUG_CERT_SHA1 = "61ED377E85D386A8DFEE6B864BD85B0BFAA5AF81"


class _CrossHostAuthStripper(urllib.request.HTTPRedirectHandler):
    """Forward the token only to the host it was issued for (github.com/api);
    strip Authorization when a redirect crosses to another host (CDNs)."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):  # noqa: ANN001
        new_req = super().redirect_request(req, fp, code, msg, headers, newurl)
        if new_req is not None:
            old_host = (urllib.parse.urlparse(req.full_url).hostname or "").lower()
            new_host = (urllib.parse.urlparse(newurl).hostname or "").lower()
            if old_host and new_host and old_host != new_host:
                new_req.remove_header("Authorization")
        return new_req


_OPENER = urllib.request.build_opener(_CrossHostAuthStripper())


def api_get(url: str, accept: str = "application/vnd.github+json") -> tuple[int, bytes]:
    token = os.environ.get("GH_TOKEN", "").strip()
    headers = {"User-Agent": "tavro-apk-audit", "Accept": accept}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    try:
        with _OPENER.open(req, timeout=60) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()


def download(url: str) -> bytes:
    token = os.environ.get("GH_TOKEN", "").strip()
    headers = {"User-Agent": "tavro-apk-audit"}
    # github.com / release-assets are public fetches; sending the Actions token
    # to the web route makes GitHub answer 404 — authenticate only the API host.
    host = (urllib.parse.urlparse(url).hostname or "").lower()
    if token and host == "api.github.com":
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with _OPENER.open(req, timeout=300) as resp:
        return resp.read()


def find_apksigner() -> str | None:
    candidates = []
    for root in (
        os.environ.get("ANDROID_HOME", ""),
        os.environ.get("ANDROID_SDK_ROOT", ""),
        "/usr/local/lib/android/sdk",
    ):
        if root:
            candidates.extend(glob.glob(os.path.join(root, "build-tools", "*", "apksigner")))
    for path in sorted(set(candidates), reverse=True):
        if os.path.isfile(path) and os.access(path, os.X_OK):
            return path
    return shutil.which("apksigner")


def run(cmd: list[str]) -> str:
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=180)
    return (proc.stdout or "") + (proc.stderr or "")


def inspect_cert(apk_path: str) -> tuple[str, str, str]:
    """Return (dn, sha1_hex, sha256_hex); tool + scheme evidence annotated."""
    base = os.path.basename(apk_path)
    try:
        with zipfile.ZipFile(apk_path) as zf:
            v1 = [n for n in zf.namelist()
                  if n.startswith("META-INF/") and (n.endswith(".RSA") or n.endswith(".DSA") or n.endswith(".EC"))]
    except Exception:  # noqa: BLE001
        v1 = ["<unreadable>"]
    apksigner = find_apksigner()
    try:
        with open(apk_path, "rb") as fh:
            sig_block_magic = b"APK Sig Block 42" in fh.read()
    except Exception:  # noqa: BLE001
        sig_block_magic = False
    annotate("notice", "APK inspection",
             f"{base}: apksigner={'yes' if apksigner else 'NO'} "
             f"v1_jar_signer={'yes' if v1 else 'no'} sig_block_magic={sig_block_magic}")
    if apksigner:
        out = run([apksigner, "verify", "--print-certs", apk_path])
        # both formats: "certificate SHA-1: AA:BB" and "certificate SHA-1 digest: aabb"
        sha1 = re.search(r"certificate SHA-1(?: digest)?:\s*([0-9A-Fa-f:]+)", out, re.IGNORECASE)
        sha256 = re.search(r"certificate SHA-256(?: digest)?:\s*([0-9A-Fa-f:]+)", out, re.IGNORECASE)
        dn = re.search(r"certificate DN:\s*(.+)", out)
        if not (sha1 and sha256):
            # also fires when the phrase "certificate SHA-1" appears in usage/
            # error text without a parseable value — always keep the raw output
            annotate("warning", "APK inspection",
                     f"{base}: apksigner produced no parseable cert lines; raw output head: {out.strip()[:500]!r}")
        if sha1 and sha256:
            annotate("notice", "APK inspection", f"{base}: verdict from apksigner")
            return (
                dn.group(1).strip() if dn else "?",
                sha1.group(1).replace(":", "").upper(),
                sha256.group(1).replace(":", "").upper(),
            )
    out = run(["keytool", "-printcert", "-jarfile", apk_path])
    if "Not a signed jar file" in out:
        # no v1 jar signature (and apksigner found no v2/v3 block either, when
        # available) — report UNSIGNED as evidence instead of crashing
        annotate("notice", "APK inspection", f"{base}: verdict from keytool (no signature found)")
        return ("UNSIGNED", "", "")
    sha1 = re.search(r"SHA1:\s*([0-9A-Fa-f:]+)", out)
    sha256 = re.search(r"SHA256:\s*([0-9A-Fa-f:]+)", out)
    owner = re.search(r"Owner:\s*(.+)", out)
    if sha1 and sha256:
        return (
            owner.group(1).strip() if owner else "?",
            sha1.group(1).replace(":", "").upper(),
            sha256.group(1).replace(":", "").upper(),
        )
    raise RuntimeError(f"certificate extraction failed: {out[:300]!r}")


def classify(dn: str, sha1: str) -> str:
    if dn == "UNSIGNED" and not sha1:
        return "UNSIGNED"
    if sha1 == DEBUG_CERT_SHA1 or "Android Debug" in dn:
        return "DEBUG-SIGNED"
    return "NON-DEBUG"


def annotate(level: str, title: str, msg: str) -> None:
    print(f"::{level} title={title}::{msg}")


def audit_release_v100(tmp: str) -> tuple[str, str, str] | None:
    status, body = api_get(f"{API}/repos/sascio/TAVRO/releases/tags/v1.0.0")
    if status != 200:
        annotate("error", "release v1.0.0", f"release lookup HTTP {status}")
        return None
    rel = json.loads(body)
    apk_assets = [a for a in rel.get("assets", []) if a.get("name", "").endswith(".apk")]
    if not apk_assets:
        annotate("error", "release v1.0.0", "no .apk asset published")
        return None
    asset = apk_assets[0]
    data = download(asset["browser_download_url"])
    apk_path = os.path.join(tmp, "v1.0.0.apk")
    with open(apk_path, "wb") as f:
        f.write(data)
    dn, sha1, sha256 = inspect_cert(apk_path)
    kind = classify(dn, sha1)
    annotate(
        "notice",
        "Published v1.0.0 APK signature",
        f"{asset['name']} ({len(data)} bytes): {kind} | DN={dn} | "
        f"SHA-1={sha1} | SHA-256={sha256}",
    )
    return dn, sha1, sha256


def audit_latest_ci_debug_apk(tmp: str) -> tuple[str, str, str] | None:
    status, body = api_get(f"{API}/repos/sascio/TAVRO/actions/workflows/ci.yml/runs?status=success&per_page=10")
    if status != 200:
        annotate("error", "CI debug APK", f"runs lookup HTTP {status}")
        return None
    runs = json.loads(body).get("workflow_runs", [])
    for run in runs:
        st, abody = api_get(f"{API}/repos/sascio/TAVRO/actions/runs/{run['id']}/artifacts")
        if st != 200:
            continue
        artifacts = json.loads(abody).get("artifacts", [])
        art = next(
            (a for a in artifacts if a.get("name") == "tavro-debug-apk"
             and not a.get("expired") and a.get("size_in_bytes", 0) > 0),
            None,
        )
        if not art:
            continue
        # Actions artifacts download from .../artifacts/{id}/zip (NOT /zipball,
        # which is the git-archive endpoint and answers 404 for artifact ids)
        zip_bytes = download(art.get("archive_download_url") or f"{API}/repos/sascio/TAVRO/actions/artifacts/{art['id']}/zip")
        with zipfile.ZipFile(io.BytesIO(zip_bytes)) as zf:
            apk_names = [n for n in zf.namelist() if n.endswith(".apk")]
            if not apk_names:
                continue
            apk_path = os.path.join(tmp, "ci-debug.apk")
            with zf.open(apk_names[0]) as src, open(apk_path, "wb") as dst:
                shutil.copyfileobj(src, dst)
        dn, sha1, sha256 = inspect_cert(apk_path)
        kind = classify(dn, sha1)
        annotate(
            "notice",
            "Latest CI debug APK signature",
            f"run {run['id']} ({run['head_sha'][:7]}): {kind} | DN={dn} | "
            f"SHA-1={sha1} | SHA-256={sha256}",
        )
        return dn, sha1, sha256
    annotate("warning", "CI debug APK", "no non-expired tavro-debug-apk artifact found in recent successful runs")
    return None


def main() -> int:
    tmp = tempfile.mkdtemp(prefix="tavro-sig-audit-")
    errors = 0

    v100 = None
    try:
        v100 = audit_release_v100(tmp)
    except Exception as e:  # noqa: BLE001
        annotate("error", "release v1.0.0", f"{type(e).__name__}: {e}")
        errors += 1
    if v100 is None:
        errors += 1

    ci_debug = None
    try:
        ci_debug = audit_latest_ci_debug_apk(tmp)
    except Exception as e:  # noqa: BLE001
        annotate("error", "CI debug APK", f"{type(e).__name__}: {e}")
        errors += 1

    if v100 and ci_debug:
        if not v100[1] or not ci_debug[1]:
            annotate(
                "notice",
                "Debug keystore stability",
                "not comparable (at least one artifact is unsigned) — see classifications above",
            )
        else:
            same = v100[1] == ci_debug[1]
            note = (
                "v1.0.0 signer == latest CI debug signer → CI debug keystore is STABLE across runs"
                if same
                else "v1.0.0 signer != latest CI debug signer → CI debug keystore is EPHEMERAL per run"
            )
            annotate("notice", "Debug keystore stability", note)

    # Classification summary for v1.0.0 (the investigation requested).
    if v100:
        kind = classify(v100[0], v100[1])
        annotate(
            "notice",
            "v1.0.0 classification",
            f"v1.0.0 is {kind} — see RELEASE_SIGNING.md for consequences and remediation",
        )

    shutil.rmtree(tmp, ignore_errors=True)
    if errors:
        print(f"::warning title=APK signature audit::{errors} evidence item(s) unavailable")
        return 1
    print("::notice title=APK signature audit::evidence collected for v1.0.0 + latest CI debug APK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
