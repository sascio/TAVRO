#!/usr/bin/env python3
import json
import os
import sys
import urllib.error
import urllib.request

UA = {"User-Agent": "TAVRO-infra-verify/1.0"}
results = []


def fetch(url, method="GET", data=None, headers=None, timeout=20):
    req = urllib.request.Request(
        url,
        data=data,
        method=method,
        headers={**UA, **(headers or {})},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read(), dict(resp.headers)
    except urllib.error.HTTPError as e:
        return e.code, e.read(), dict(e.headers)


class SkipCheck(Exception):
    """Raised by a check body to record SKIP instead of PASS/FAIL."""

    def __init__(self, reason):
        super().__init__(reason)
        self.reason = reason


def check(name, fn):
    try:
        detail = fn()
        results.append((name, "PASS", detail or ""))
    except SkipCheck as e:
        results.append((name, "SKIP", e.reason))
    except AssertionError as e:
        results.append((name, "FAIL", str(e)))
    except Exception as e:  # noqa: BLE001 - report any network/parse failure
        results.append((name, "FAIL", f"{type(e).__name__}: {e}"))


# 1. Trakt bounce page — local artifact (always testable)
def bounce_local():
    with open("auth/trakt/index.html", encoding="utf-8") as f:
        html = f.read()
    assert "TAVRO - Trakt Authorization" in html, "page title missing"
    assert "Tavro://auth/trakt" in html, "deep-link handoff missing"
    return "auth/trakt/index.html contains title + Tavro:// handoff"


check("trakt_bounce_page_source", bounce_local)


# 2. Trakt bounce page — LIVE on GitHub Pages (fails until Pages is enabled)
def bounce_live():
    status, body, _ = fetch("https://sascio.github.io/TAVRO/auth/trakt/")
    text = body.decode("utf-8", "replace")
    assert status == 200, f"HTTP {status} (enable GitHub Pages: repo Settings → Pages)"
    assert "TAVRO - Trakt Authorization" in text, "unexpected page content"
    return "https://sascio.github.io/TAVRO/auth/trakt/ -> 200"


check("trakt_bounce_page_live", bounce_live)


# 3. Trakt API reachability
def trakt_reach():
    status, _, _ = fetch(
        "https://api.trakt.tv/",
        headers={"trakt-api-version": "2", "trakt-api-key": "placeholder"},
    )
    return f"api.trakt.tv reachable (HTTP {status})"


check("trakt_api_reachable", trakt_reach)


# 4. Trakt OAuth registration round-trip (needs repo secret TRAKT_CLIENT_ID)
def trakt_registration():
    cid = os.environ.get("TRAKT_CLIENT_ID", "").strip()
    if not cid:
        raise SkipCheck("repo secret TRAKT_CLIENT_ID not set (owner registration required)")
    status, body, _ = fetch(
        "https://api.trakt.tv/oauth/device/code",
        method="POST",
        data=json.dumps({"client_id": cid}).encode(),
        headers={"Content-Type": "application/json", "trakt-api-version": "2"},
    )
    assert status == 200, f"device/code -> HTTP {status} (check client id)"
    payload = json.loads(body)
    assert payload.get("device_code") and payload.get("verification_url"), \
        "missing device_code/verification_url in response"
    return f"device/code -> 200, verification_url={payload['verification_url']}"


check("trakt_oauth_registration", trakt_registration)


# 5. Simkl API reachability
def simkl_reach():
    status, _, _ = fetch("https://api.simkl.com/")
    return f"api.simkl.com reachable (HTTP {status})"


check("simkl_api_reachable", simkl_reach)


# 6. Simkl registration presence (no public validity endpoint without OAuth)
def simkl_registration():
    cid = os.environ.get("SIMKL_CLIENT_ID", "").strip()
    if not cid:
        raise SkipCheck("repo secret SIMKL_CLIENT_ID not set (owner registration required)")
    return "SIMKL_CLIENT_ID configured (validity verified in-app at connect time)"


check("simkl_oauth_registration", simkl_registration)


# 7. TMDB image CDN round-trip (keyless — proves TMDB infrastructure path)
def tmdb_image():
    status, body, headers = fetch("https://image.tmdb.org/t/p/w500/qJ2tW6WMUDux911r6m7haRef0WH.jpg")
    assert status == 200, f"HTTP {status}"
    ctype = headers.get("Content-Type", "")
    assert "image" in ctype, f"unexpected content-type {ctype}"
    return f"image.tmdb.org -> 200 ({ctype}, {len(body)} bytes)"


check("tmdb_image_cdn", tmdb_image)


# 8. TMDB API (official) — with key when configured, else prove endpoint alive
def tmdb_api():
    key = os.environ.get("TMDB_API_KEY", "").strip()
    if key:
        status, _, _ = fetch(f"https://api.themoviedb.org/3/configuration?api_key={key}")
        assert status == 200, f"configuration with key -> HTTP {status}"
        return "api.themoviedb.org configuration -> 200 with configured key"
    status, _, _ = fetch("https://api.themoviedb.org/3/configuration")
    assert status == 401, f"expected 401 without key, got {status}"
    return "endpoint alive (401 without key); repo secret TMDB_API_KEY not set yet"


check("tmdb_official_api", tmdb_api)


# 9. AniList metadata round-trip (public GraphQL — real metadata proof)
def anilist():
    query = json.dumps({"query": "query{Media(id:1,type:ANIME){id title{romaji}}}"}).encode()
    status, body, _ = fetch(
        "https://graphql.anilist.co",
        method="POST",
        data=query,
        headers={"Content-Type": "application/json", "Accept": "application/json"},
    )
    assert status == 200, f"HTTP {status}"
    data = json.loads(body)
    media = data.get("data", {}).get("Media", {})
    assert media.get("id") == 1, f"unexpected payload: {str(data)[:120]}"
    return f"AniList Media(id=1) -> {media.get('title', {}).get('romaji')}"


check("anilist_metadata_roundtrip", anilist)


# 10. Updater round-trip (TAVRO-owned release feed)
def updater():
    # Authenticated with the workflow's read-only GITHUB_TOKEN: unauthenticated
    # api.github.com calls from shared runner IPs hit the 60/hr rate limit (403).
    headers = {"Accept": "application/vnd.github+json"}
    token = os.environ.get("GH_TOKEN", "").strip()
    if token:
        headers["Authorization"] = f"Bearer {token}"
    status, body, _ = fetch(
        "https://api.github.com/repos/sascio/TAVRO/releases/latest",
        headers=headers,
    )
    assert status == 200, f"HTTP {status}"
    rel = json.loads(body)
    assert rel.get("tag_name"), "no tag_name"
    assets = [a.get("name") for a in rel.get("assets", [])]
    return f"latest={rel['tag_name']} assets={assets}"


check("updater_release_feed", updater)


# ---------------------------------------------------------------- reporting
fails = 0
skips = 0
for name, state, detail in results:
    line = f"[{state}] {name}: {detail}"
    print(line)
    level = "notice"
    if state == "FAIL":
        fails += 1
        level = "error"
    elif state == "SKIP":
        skips += 1
        level = "warning"
    print(f"::{level} title={name}::{state} — {detail}")

summary = f"{len(results)} checks: {sum(1 for r in results if r[1] == 'PASS')} passed, {fails} failed, {skips} skipped"
print(f"::notice title=Infrastructure verification::{summary}")
print(summary)

strict = os.environ.get("STRICT", "false").lower() == "true"
if strict and fails:
    sys.exit(1)
