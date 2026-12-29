#!/usr/bin/env python3
"""Check that Android and iOS cleartext configs match the canonical
credential-host list (docs/security/credential-hosts.txt, owner: Security).

The canonical list is the single source of truth for hosts where the app
itself always uses HTTPS and cleartext is refused at the platform level,
while the base stays open for arbitrary plugin/addon hosts. This script
fails (exit 1) when:

  - a host is missing from, or extra in, either platform config;
  - the subdomain wildcard is wrong anywhere (only supabase.co may cover
    subdomains; a broad entry such as workers.dev or github.io would
    silently close plugin territory, and dropping the supabase.co
    wildcard would reopen the build-configured project host);
  - the iOS plist carries one of the three dangerous ATS keys
    (NSAllowsArbitraryLoadsInWebContent / NSAllowsArbitraryLoadsForMedia /
    NSAllowsLocalNetworking) — any of them makes iOS ignore
    NSAllowsArbitraryLoads and silently closes the base;
  - an iOS exception-domain entry is not an empty dict (supabase.co:
    exactly NSIncludesSubdomains=true), e.g. someone adds
    NSExceptionAllowsInsecureHTTPLoads;
  - the base is no longer open on either platform, or the Android
    loopback exception drifts (closing the base is the owner's separate
    decision; when it lands, the canonical list, both configs and this
    script change together).

Deliberate platform differences, allowed and checked as such:
  - 127.0.0.1 / localhost cleartext exception: Android only.
  - debug-overrides (user CA, debug builds): Android only.

iOS handling: the ATS exception-domain slice lands only after the
owner's decision, so by default a missing Info.plist, or one without
NSExceptionDomains yet, is reported as SKIP — but the dangerous-key and
base checks still run whenever the plist exists, and once
NSExceptionDomains is present it must match exactly. Pass --require-ios
in the same change that lands the ATS slice so the iOS check can never
silently skip again.

Usage:
  python3 scripts/check-credential-hosts.py [--require-ios]
      [--canonical PATH] [--android-xml PATH] [--ios-plist PATH]
  python3 scripts/check-credential-hosts.py --self-test

Stdlib only, no network, runs in well under a second. Intended CI home:
a step in the existing Android Build & Test job before Gradle (cheap,
path-filter independent), with --require-ios added once the ATS slice
is in the tree. See docs/security/credential-hosts.txt.
"""

import argparse
import plistlib
import re
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CANONICAL = REPO_ROOT / "docs" / "security" / "credential-hosts.txt"
DEFAULT_ANDROID_XML = (
    REPO_ROOT / "app" / "src" / "main" / "res" / "xml" / "network_security_config.xml"
)
DEFAULT_IOS_PLIST = REPO_ROOT / "iosApp" / "iosApp" / "Info.plist"

# Policy constants. Changing any of these is a Security-reviewed change
# to this script, not a config tweak.
ONLY_WILDCARD_HOST = "supabase.co"
ANDROID_LOOPBACK_HOSTS = {"127.0.0.1", "localhost"}
DANGEROUS_ATS_KEYS = {
    "NSAllowsArbitraryLoadsInWebContent",
    "NSAllowsArbitraryLoadsForMedia",
    "NSAllowsLocalNetworking",
}
ALLOWED_ATS_KEYS = {"NSAllowsArbitraryLoads", "NSExceptionDomains"}
HOST_RE = re.compile(
    r"^(?=.{1,253}$)([a-z0-9]([a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,}$"
)


def parse_canonical(path):
    """Return ({host: covers_subdomains}, [errors])."""
    hosts = {}
    errors = []
    try:
        lines = Path(path).read_text(encoding="utf-8").splitlines()
    except OSError as exc:
        return hosts, [f"canonical list unreadable: {path} ({exc})"]
    for lineno, raw in enumerate(lines, 1):
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        tokens = line.split()
        host = tokens[0]
        covers = False
        if len(tokens) == 2 and tokens[1] == "+subdomains":
            covers = True
        elif len(tokens) != 1:
            errors.append(
                f"canonical line {lineno}: expected 'host' or "
                f"'host +subdomains', got {raw.strip()!r}"
            )
            continue
        if host != host.lower() or not HOST_RE.match(host):
            errors.append(
                f"canonical line {lineno}: {host!r} is not a bare "
                "lowercase hostname (no scheme, port, path or wildcard)"
            )
            continue
        if host in hosts:
            errors.append(f"canonical line {lineno}: duplicate host {host}")
            continue
        hosts[host] = covers
    if not hosts:
        errors.append("canonical list is empty")
    wildcards = {h for h, covers in hosts.items() if covers}
    if wildcards != {ONLY_WILDCARD_HOST}:
        errors.append(
            "canonical wildcard policy broken: only "
            f"{ONLY_WILDCARD_HOST} may carry +subdomains, found "
            f"{sorted(wildcards) or 'none'}"
        )
    return hosts, errors


def diff_hosts(label, expected, actual):
    """expected/actual: {host: covers_subdomains}. Return [errors]."""
    errors = []
    for host in sorted(set(expected) - set(actual)):
        errors.append(f"{label}: missing credential host {host}")
    for host in sorted(set(actual) - set(expected)):
        errors.append(
            f"{label}: extra host {host} not in canonical list "
            "(add it to docs/security/credential-hosts.txt with Security "
            "review, or remove it here)"
        )
    for host in sorted(set(expected) & set(actual)):
        if expected[host] != actual[host]:
            errors.append(
                f"{label}: {host} subdomain coverage is "
                f"{'on' if actual[host] else 'off'}, canonical list says "
                f"{'on (+subdomains)' if expected[host] else 'off (exact host only)'}"
            )
    return errors


def check_android(path, canonical):
    """Return [errors] for the Android network-security-config."""
    errors = []
    try:
        root = ET.parse(path).getroot()
    except (OSError, ET.ParseError) as exc:
        return [f"android config unreadable: {path} ({exc})"]
    if root.tag != "network-security-config":
        return [f"android config: root element is {root.tag!r}, "
                "expected 'network-security-config'"]

    base = root.find("base-config")
    if base is None:
        errors.append("android config: no base-config (base must stay "
                      "explicitly open until the owner decides otherwise)")
    elif base.get("cleartextTrafficPermitted") != "true":
        errors.append(
            "android config: base-config cleartextTrafficPermitted is "
            f"{base.get('cleartextTrafficPermitted')!r}, expected 'true' "
            "(closing the base is the owner's decision; update the "
            "canonical list and this script with it)"
        )

    forbidden = {}   # cleartext refused: must equal the canonical list
    permitted = {}   # cleartext exception: loopback names only
    seen = {}
    for config in root.findall("domain-config"):
        permitted_attr = config.get("cleartextTrafficPermitted")
        if permitted_attr not in ("true", "false"):
            errors.append(
                "android config: domain-config without explicit "
                f"cleartextTrafficPermitted true/false (got {permitted_attr!r})"
            )
            continue
        target = permitted if permitted_attr == "true" else forbidden
        for domain in config.findall("domain"):
            host = (domain.text or "").strip()
            covers_attr = domain.get("includeSubdomains")
            if covers_attr not in ("true", "false"):
                errors.append(
                    f"android config: domain {host!r} without explicit "
                    f"includeSubdomains true/false (got {covers_attr!r})"
                )
                continue
            if host in seen:
                errors.append(f"android config: duplicate domain {host}")
                continue
            seen[host] = permitted_attr
            target[host] = covers_attr == "true"

    errors += diff_hosts("android config", canonical, forbidden)
    if set(permitted) != ANDROID_LOOPBACK_HOSTS or any(permitted.values()):
        errors.append(
            "android config: cleartext exception must be exactly the "
            f"loopback names {sorted(ANDROID_LOOPBACK_HOSTS)} with "
            f"includeSubdomains=false, found {sorted(permitted)}"
        )
    return errors


def check_ios(path, canonical, require_ios):
    """Return ([errors], [notes]) for the iOS Info.plist ATS dict."""
    errors, notes = [], []
    path = Path(path)
    if not path.exists():
        msg = f"ios plist not present yet: {path}"
        if require_ios:
            errors.append(msg + " (--require-ios is on)")
        else:
            notes.append(msg + " — iOS check skipped (ATS slice not landed)")
        return errors, notes
    try:
        with path.open("rb") as fh:
            plist = plistlib.load(fh)
    except (OSError, plistlib.InvalidFileException) as exc:
        return [f"ios plist unreadable: {path} ({exc})"], notes

    ats = plist.get("NSAppTransportSecurity")
    if ats is None:
        msg = "ios plist: no NSAppTransportSecurity dict"
        if require_ios:
            errors.append(msg + " (--require-ios is on)")
        else:
            notes.append(msg + " — iOS exception check skipped")
        return errors, notes
    if not isinstance(ats, dict):
        return ["ios plist: NSAppTransportSecurity is not a dict"], notes

    for key in sorted(set(ats) & DANGEROUS_ATS_KEYS):
        errors.append(
            f"ios plist: dangerous ATS key {key} present — it makes iOS "
            "ignore NSAllowsArbitraryLoads and silently closes the base; "
            "remove it"
        )
    for key in sorted(set(ats) - ALLOWED_ATS_KEYS - DANGEROUS_ATS_KEYS):
        errors.append(
            f"ios plist: unexpected ATS key {key} (allowed: "
            f"{sorted(ALLOWED_ATS_KEYS)}; adding a key needs Security "
            "review and a script update)"
        )
    if ats.get("NSAllowsArbitraryLoads") is not True:
        errors.append(
            "ios plist: NSAllowsArbitraryLoads is not true (base must "
            "stay open until the owner decides otherwise; update the "
            "canonical list and this script with that decision)"
        )

    exceptions = ats.get("NSExceptionDomains")
    if exceptions is None:
        msg = "ios plist: no NSExceptionDomains yet (ATS slice not landed)"
        if require_ios:
            errors.append(msg + " (--require-ios is on)")
        else:
            notes.append(msg + " — iOS exception check skipped")
        return errors, notes
    if not isinstance(exceptions, dict):
        errors.append("ios plist: NSExceptionDomains is not a dict")
        return errors, notes

    actual = {}
    for host, entry in exceptions.items():
        if not isinstance(entry, dict):
            errors.append(f"ios plist: exception entry for {host} is not a dict")
            continue
        if host == ONLY_WILDCARD_HOST:
            if entry != {"NSIncludesSubdomains": True}:
                errors.append(
                    f"ios plist: {host} entry must be exactly "
                    f"{{NSIncludesSubdomains: true}}, found {entry!r}"
                )
            actual[host] = entry.get("NSIncludesSubdomains") is True
        else:
            if entry:
                errors.append(
                    f"ios plist: exception entry for {host} must be an "
                    f"empty dict (default ATS), found keys {sorted(entry)}"
                )
            actual[host] = entry.get("NSIncludesSubdomains") is True
    errors += diff_hosts("ios plist", canonical, actual)
    return errors, notes


def run_checks(canonical_path, android_path, ios_path, require_ios):
    canonical, errors = parse_canonical(canonical_path)
    notes = []
    if canonical:
        errors += check_android(android_path, canonical)
        ios_errors, notes = check_ios(ios_path, canonical, require_ios)
        errors += ios_errors
    return canonical, errors, notes


# ---------------------------------------------------------------- self-test
# Synthetic good configs are built from the canonical list itself, then
# mutated one fault at a time. Every mutation must be rejected; the
# unmutated pair must pass. This keeps the checker honest in CI even
# before the iOS ATS slice lands in the tree.

def _synthetic_android(canonical):
    domains = "\n".join(
        f'        <domain includeSubdomains="{"true" if covers else "false"}">'
        f"{host}</domain>"
        for host, covers in sorted(canonical.items())
    )
    return f"""<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="true" />
    <domain-config cleartextTrafficPermitted="false">
{domains}
    </domain-config>
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">127.0.0.1</domain>
        <domain includeSubdomains="false">localhost</domain>
    </domain-config>
    <debug-overrides>
        <trust-anchors><certificates src="user" /></trust-anchors>
    </debug-overrides>
</network-security-config>
"""


def _synthetic_ios(canonical):
    exceptions = {
        host: ({"NSIncludesSubdomains": True} if covers else {})
        for host, covers in canonical.items()
    }
    return plistlib.dumps(
        {
            "NSAppTransportSecurity": {
                "NSAllowsArbitraryLoads": True,
                "NSExceptionDomains": exceptions,
            }
        }
    )


def self_test(canonical_path):
    canonical, errors = parse_canonical(canonical_path)
    if errors:
        for err in errors:
            print(f"SELF-TEST FAIL: canonical list: {err}")
        return 1
    good_android = _synthetic_android(canonical)
    good_ios = _synthetic_ios(canonical)
    some_host = sorted(h for h in canonical if h != ONLY_WILDCARD_HOST)[0]

    def android_without(host):
        return "\n".join(
            line for line in good_android.splitlines() if f">{host}<" not in line
        )

    def ios_mutated(mutate):
        plist = plistlib.loads(good_ios)
        mutate(plist["NSAppTransportSecurity"])
        return plistlib.dumps(plist)

    cases = [
        ("unmutated pair passes", good_android, good_ios, True),
        ("android host removed", android_without(some_host), good_ios, False),
        (
            "android extra host",
            good_android.replace(
                "</domain-config>",
                '        <domain includeSubdomains="false">'
                "extra.example.com</domain>\n    </domain-config>",
                1,
            ),
            good_ios,
            False,
        ),
        (
            "android supabase wildcard dropped",
            good_android.replace(
                f'<domain includeSubdomains="true">{ONLY_WILDCARD_HOST}</domain>',
                f'<domain includeSubdomains="false">{ONLY_WILDCARD_HOST}</domain>',
            ),
            good_ios,
            False,
        ),
        (
            "android broad wildcard added",
            good_android.replace(
                "</domain-config>",
                '        <domain includeSubdomains="true">workers.dev</domain>\n'
                "    </domain-config>",
                1,
            ),
            good_ios,
            False,
        ),
        (
            "android base closed",
            good_android.replace(
                '<base-config cleartextTrafficPermitted="true" />',
                '<base-config cleartextTrafficPermitted="false" />',
            ),
            good_ios,
            False,
        ),
        (
            "ios host removed",
            good_android,
            ios_mutated(lambda ats: ats["NSExceptionDomains"].pop(some_host)),
            False,
        ),
        (
            "ios extra host",
            good_android,
            ios_mutated(
                lambda ats: ats["NSExceptionDomains"].update(
                    {"extra.example.com": {}}
                )
            ),
            False,
        ),
        (
            "ios supabase wildcard dropped",
            good_android,
            ios_mutated(
                lambda ats: ats["NSExceptionDomains"].update(
                    {ONLY_WILDCARD_HOST: {}}
                )
            ),
            False,
        ),
        (
            "ios insecure-loads exception added",
            good_android,
            ios_mutated(
                lambda ats: ats["NSExceptionDomains"].update(
                    {some_host: {"NSExceptionAllowsInsecureHTTPLoads": True}}
                )
            ),
            False,
        ),
    ]
    for key in sorted(DANGEROUS_ATS_KEYS):
        cases.append(
            (
                f"ios dangerous key {key}",
                good_android,
                ios_mutated(lambda ats, k=key: ats.update({k: True})),
                False,
            )
        )

    failures = 0
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        android_path = tmp / "network_security_config.xml"
        ios_path = tmp / "Info.plist"
        for name, android_text, ios_bytes, should_pass in cases:
            android_path.write_text(android_text, encoding="utf-8")
            ios_path.write_bytes(ios_bytes)
            _, errs, _ = run_checks(
                canonical_path, android_path, ios_path, require_ios=True
            )
            passed = not errs
            ok = passed == should_pass
            failures += 0 if ok else 1
            verdict = "ok" if ok else "SELF-TEST FAIL"
            detail = "" if passed else f" — {errs[0]}"
            print(f"{verdict}: {name} -> {'pass' if passed else 'fail'}{detail}")

        # Canonical-list faults: a second wildcard, and a duplicate host.
        bad_canonical = tmp / "credential-hosts.txt"
        for name, text in [
            (
                "canonical second wildcard",
                f"{ONLY_WILDCARD_HOST} +subdomains\nworkers.dev +subdomains\n",
            ),
            (
                "canonical duplicate host",
                f"{ONLY_WILDCARD_HOST} +subdomains\n{some_host}\n{some_host}\n",
            ),
        ]:
            bad_canonical.write_text(text, encoding="utf-8")
            _, errs = parse_canonical(bad_canonical)
            ok = bool(errs)
            failures += 0 if ok else 1
            print(
                f"{'ok' if ok else 'SELF-TEST FAIL'}: {name} -> "
                f"{'fail' if errs else 'pass'}"
                + (f" — {errs[0]}" if errs else "")
            )

    total = len(cases) + 2
    print(f"self-test: {total - failures}/{total} cases behave as required")
    return 1 if failures else 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--canonical", default=str(DEFAULT_CANONICAL))
    parser.add_argument("--android-xml", default=str(DEFAULT_ANDROID_XML))
    parser.add_argument("--ios-plist", default=str(DEFAULT_IOS_PLIST))
    parser.add_argument(
        "--require-ios",
        action="store_true",
        help="fail if the iOS plist or its NSExceptionDomains is absent "
        "(turn on in the change that lands the ATS slice)",
    )
    parser.add_argument(
        "--self-test",
        action="store_true",
        help="run synthetic good/bad cases against the checker itself",
    )
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test(args.canonical)

    canonical, errors, notes = run_checks(
        args.canonical, args.android_xml, args.ios_plist, args.require_ios
    )
    for note in notes:
        print(f"note: {note}")
    if errors:
        print(f"FAIL: credential-host configs drift from {args.canonical}")
        for err in errors:
            print(f"  - {err}")
        return 1
    wildcards = sorted(h for h, covers in canonical.items() if covers)
    print(
        f"OK: {len(canonical)} credential hosts match the canonical list "
        f"(wildcard: {', '.join(wildcards)}); android config"
        + ("" if notes else " and ios plist")
        + " in sync"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
