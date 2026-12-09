# TAVRO — Backend Blockers

Companion to `BACKEND_MIGRATION_PLAN.md`. Nothing here is a code defect; all items require an external account, registration, device, or environment this audit could not access. Nothing was assumed or fabricated.

---

## B1 — GitHub Pages disabled ⇒ Trakt redirect page not hosted

- **Impact:** `TRAKT_REDIRECT_URI = https://sascio.github.io/TAVRO/auth/trakt/` cannot resolve → Trakt OAuth cannot complete end-to-end.
- **Evidence:** `GET /repos/sascio/TAVRO/pages` → HTTP 404; `has_pages=false`. Attempt to enable via API in this environment → HTTP 403 `Resource not accessible by integration` (token lacks Pages administration).
- **Code is ready:** `auth/trakt/index.html` (TAVRO-branded bounce page) and `index.html` exist in the repo root.
- **Unblock:** owner enables Pages — `BACKEND_MIGRATION_PLAN.md` §T1.
- **Status:** NOT VERIFIED (cannot be verified until enabled).

## B2 — No Trakt OAuth client registration (TAVRO)

- **Impact:** Trakt connect fails (`client_id` empty default).
- **Why:** registering an OAuth application requires the original owner's *or* TAVRO owner's Trakt account — cannot be done anonymously.
- **Unblock:** §T2. Redirect URI must be the exact TAVRO Pages URL (depends on B1).
- **Status:** NOT VERIFIED.

## B3 — No Simkl OAuth client registration (TAVRO)

- **Impact:** Simkl connect fails (`SIMKL_CLIENT_ID` empty default).
- **Unblock:** §T3.
- **Status:** NOT VERIFIED.

## B4 — No Google OAuth web client (Google login) + no Supabase tenant

- **Impact:** Google sign-in returns `Google Web Client ID is not configured.` (by design, fail-fast — *no* original-owner fallback exists). Cloud sync and gift-box sign-in are therefore unavailable.
- **Unblock:** §G1 (Google Cloud OAuth client bound to `com.tavro.app` + debug/release SHA-1s) and §S1 (Supabase project with Google provider enabled).
- **Status:** NOT VERIFIED (no device, no accounts).

## B5 — No TAVRO Supabase project (sync + gift backend)

- **Impact:** watchlist/progress/playlists/settings/addons cloud sync, gift redemption, cosmetic catalog, BMC supporters wall all fail closed (HTTP client errors surfaced in UI).
- **Dependency note:** schema/functions are not shipped in either repository — provisioning requires recreating from client call sites or exporting the original tenant (owner-controlled). Largest single provisioning task.
- **Unblock:** §S1 (+ §S2 for art re-hosting).
- **Status:** NOT VERIFIED.

## B6 — TMDB API key not provisioned

- **Impact:** after M1 (official-API default) metadata/search/logo calls return 401 until `TMDB_API_KEY` is set. The app no longer rides on the original owner's vault key — intentional.
- **Unblock:** §K1 (free registration).
- **Status:** build-verified with CI placeholder; live calls NOT VERIFIED.

## B7 — Plugin repository still original-owner hosted (mirror not yet created)

- **Impact:** fresh installs fetch the official plugin manifest from `TheARCreactorGUY/Plugins` — residual original-owner content dependency (R1).
- **Why not fixed here:** `gh repo fork`/`gh repo create` both returned HTTP 403 `Resource not accessible by integration` — this environment's token is scoped to the existing `sascio/TAVRO` repository only.
- **Unblock:** §P1 (three owner commands + one-line follow-up PR).
- **Status:** NOT VERIFIED (mirror does not exist yet).

## B8 — Static catalog mirror not provisioned (optional)

- **Impact:** static catalog CDN feature is default-off; home loads via live TMDB (works once B6 is unblocked, uses slightly more TMDB quota).
- **Unblock:** §C1 (optional — feature is an optimization, not a correctness requirement).
- **Status:** NOT VERIFIED.

## B9 — Runtime network verification impossible from this environment

- **Egress allowlist:** only `github.com` / `api.github.com` / `codeload.github.com` / npm / pypi. Therefore **no live calls** could be made to `api.trakt.tv`, `api.simkl.com`, `api.themoviedb.org`, `*.supabase.co`, `*.workers.dev`, `accounts.google.com`, `sascio.github.io`, or any extractor host.
- **Consequence:** every integration is marked NOT VERIFIED for *live network behaviour* in `BACKEND_VERIFICATION_EVIDENCE.md`; verification evidence consists of static call-site traces, GitHub-API facts, and CI build/test runs.
- **Unblock:** owner device tests per `BLOCKERS.md` §Device verification + post-registration smoke tests.

## B10 — No Android device/emulator

- OAuth redirects, Play Services sign-in, deep links, and on-device flows cannot be exercised here (unchanged from the main parity audit — see `BLOCKERS.md`).

---

## Explicitly *not* blockers (verified non-issues)

- **No secrets leak anywhere** — grep-verified across source, Gradle, workflows (see `OAUTH_CREDENTIAL_INVENTORY.md` §7).
- **No Firebase/Google-Cloud-project dependency** — none exists to migrate.
- **No Euthopiar tenant/credential is referenced by any default** after `3c0cd19`.
- **Update system fully operational** — release `v1.0.0` published with APK (evidence file).
- **Gift deep links** — legacy host/scheme declarations are inbound-only compatibility (L-class), not outbound dependencies.
