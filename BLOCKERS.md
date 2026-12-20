# TAVRO — Unresolved Blockers & Required External Configuration

Every item below has its **full implementation carried over from the source
project**; nothing is missing code. These are external dependencies, missing
credentials, or verification steps that cannot be completed from the
development environment alone.

---

## §1 OAuth registrations (Trakt / Simkl) — auth flows

**Impact:** users cannot connect Trakt/Simkl accounts until resolved.

- **Trakt:** `TraktClient.REDIRECT_URI` is now
  `https://sascio.github.io/TAVRO/auth/trakt/`. Required:
  1. Create a Trakt OAuth app (or migrate the existing one) with redirect URI
     exactly as above.
  2. Put `TRAKT_CLIENT_ID` / `TRAKT_CLIENT_SECRET` in `local.properties`.
  3. Enable GitHub Pages (branch `main`, root) on `sascio/TAVRO` so
     `auth/trakt/index.html` is served at that URL (it forwards the code to the
     `Tavro://auth/trakt` deep link; legacy scheme still accepted by the app).
- **Simkl:** `SimklClient.REDIRECT_URI` is `Tavro://auth/simkl`. Register that
  redirect URI on the Simkl app and set `SIMKL_CLIENT_ID`.

*Not a regression:* the upstream app shipped with **no** committed credentials —
integrations were always configured per-builder. The redirect host changed only
because TAVRO is an independent app and cannot rely on the original author's
GitHub Pages.

## §2 Runtime credentials (local.properties)

**Impact:** features activate only when configured (defaults are empty strings;
the app builds and runs without them).

| Key | Feature waiting |
|---|---|
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | account sync, playback sync, gift entitlement backend |
| `GOOGLE_WEB_CLIENT_ID` | Google Sign-In |
| `SUBDL_API_KEY` | external subtitle search |
| `TMDB_API_KEY` | direct TMDB access (required for search/discovery — there is NO vault proxy since `3c0cd19`; a blank key means TMDB search fails with the unavailable-source error) |
| `TRAKT_*`, `SIMKL_CLIENT_ID` | see §1 |
| `GIFT_RECEIPT_PUBLIC_KEY`, `GIFT_WORKER_BASE_URL` | gift receipt verification (default worker preserved) |
| `FREEKZ_KEY_TOKEN` | optional provider |

## §3 External gift-worker compatibility

**Impact:** gift links opened from the external gift page may not reach TAVRO.

- The verified App Link host
  `euthopiar-gifts.sehgalvansh716.workers.dev/gift` is third-party-owned; its
  `assetlinks.json` (if present) must add package `com.tavro.app` for automatic
  verification. Until then, the https link opens the browser page (which offers
  the custom-scheme fallback — now `tavro://gift`; the legacy `euthopiar://gift`
  alias is still accepted by TAVRO's manifest and `MainActivity`).
- **Not a regression:** TAVRO keeps accepting every wire format the upstream
  app accepted; only the third-party host's verification file is outside this
  repository's control.
- In-app code redemption (`EUTH-XXXX-XXXX-XXXX`) is unaffected.

## §4 Android TV companion — device-level verification

**Impact:** TV pairing/handoff logic is implemented and unit-tested, but has not
been exercised between two live devices in this environment.

- TAVRO now browses **both** mDNS types (`_tavro._tcp.` + legacy
  `_euthopiar._tcp.`), probes UDP with **both** discovery magics, accepts both
  announce magics, and parses **both** QR schemes — so existing upstream
  companion-TV installs remain interoperable.
- Outstanding: two-device manual test (pairing, handoff, remote, config push),
  plus the future first-party **TAVRO TV** application (declared next delivery
  target in the project brief — the upstream `EuthopiarTV` app is a separate
  repository owned by the original author).

## §5 Releases & updater — ✅ RESOLVED

**Evidence:** tag `v1.0.0` on `main` triggered the TAVRO Release workflow
(run `48338146802` — tests green + `assembleRelease` green) and GitHub Release
**"TAVRO v1.0.0"** now exists with `app-release.apk` attached. The in-app
updater (`AppUpdateConfig` → `sascio/TAVRO`) accepts any `.apk` asset, so
"Check for updates" resolves against this release. Local download naming is
`TAVRO-${version}.apk` (branded).

## §6 Device verification (install / launch / playback)

**Impact:** no physical device or emulator exists in this development sandbox
(no Android SDK, and outbound access is restricted to GitHub/PyPI/npm).

Completed instead: full CI builds (compile, R8, resource shrink), the complete
112-class unit test suite, and structural migration verification
(`verify_migration.py`, 0 errors).

Outstanding on-hardware checklist for the first milestone:
install APK · cold/warm launch (splash wordmark) · browse home · open details ·
play a stream · download an item · open settings pages · pair TV · redeem gift
code · Trakt/Simkl connect (once §1 is configured).

## §7 Signing — RESOLVED (pending owner keystore provisioning)

Release builds previously used the **debug key** — inherited verbatim from
upstream (`signingConfig = signingConfigs.getByName("debug")` exists in the
original `app/build.gradle.kts:27` too), and the release workflow supplied no
keystore at all. This is now replaced by a dedicated production signing
configuration:

- credentials from **environment / GitHub Actions secrets only**
  (`TAVRO_KEYSTORE_PATH`, `TAVRO_KEYSTORE_PASSWORD`, `TAVRO_KEY_ALIAS`,
  `TAVRO_KEY_PASSWORD`);
- release packaging **fails fast** when they are missing — never a debug
  fallback, never a silent unsigned artifact;
- every release build is verified with `apksigner` and must not carry the
  debug certificate before it can be uploaded/attached;
- **certificate pinning is SHA-256-primary**: the release gate requires the
  secret `TAVRO_RELEASE_CERT_SHA256` to equal the production certificate's
  SHA-256 — missing, malformed, or mismatched pins hard-fail with distinct
  errors and **never fall back to SHA-1**. The legacy
  `TAVRO_RELEASE_CERT_SHA1` secret is diagnostic-only (reported as
  notice/warning, never gates).

**Owner action:** the keystore and four signing secrets are now provisioned
and verified (TAVRO Release run `48631949434`: production SHA-1
`026787B9883764FDA17A3FFC0D4F4D667C16864A`, SHA-256
`025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA` — see
`RELEASE_SIGNING.md` §3/§5). **Still required:** set the pin secret
`TAVRO_RELEASE_CERT_SHA256` = `025ED88B…47AA` (releases fail preflight
without it); optionally keep `TAVRO_RELEASE_CERT_SHA1` = `026787B9…864A`
for diagnostics only. The published `v1.0.0` remains **debug-signed** with a
per-run ephemeral debug key (tool-verified; documented consequences in
`RELEASE_SIGNING.md` §4).

## §8 Known upstream defects (inherited, not regressions)

| Item | Detail |
|---|---|
| Hardcoded Windows fixture path | `StreamingPlaybackRegressionTest` upstream reads `c:/.../scratch/orion_manifest.mpd` — the `scratch/` dir is git-ignored upstream, so the fixture never ships. Tests now resolve portable locations and **skip honestly (JUnit assumption)** when the fixture is absent. |
| External DNS dependency in test | `SequentialStreamManagerTest.readAt_...` constructs a session against `cdn.example.com`, which only resolves in some upstream environments (ISP NXDOMAIN wildcard). Test now **skips honestly** when the host does not resolve. |
| About → "License" link | Upstream linked to `LICENSE` in a repository that had no LICENSE file. TAVRO adds a `LICENSE` file, fixing the link without altering the UI. |
| Update-check fallback repo | Upstream's `GITHUB_REPO_FALLBACK = "Euthopiar-"` (trailing dash) looks like a typo'd legacy repo. TAVRO points primary and fallback at `sascio/TAVRO`; behavior on 404 is unchanged (second identical attempt, then error state). |
