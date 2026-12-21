# TAVRO — Post-Signing Integration Readiness Audit

**Repository:** `sascio/TAVRO` · **Audited ref:** `main` @ `6ac601c` (PR #20 merge)
**Scope:** read-only audit of remaining integration & backend readiness after production signing + SHA-256 certificate pinning completed.
**Method:** live GitHub API queries, current CI / release / Infrastructure-Verify run annotations, direct source inspection, and cross-check against `FIRST_PARTY_SETUP.md` + `BACKEND_MIGRATION_PLAN.md`. **Nothing was implemented, provisioned, or changed by this audit** — the only file added is this report. No release, no tag, no signing change, no paid service, no duplicate infrastructure.

---

## 1 · Prioritized blocker list

| # | Priority | Blocker (area) | Owner action | Free tier? | Unlocks |
|---|---|---|---|---|---|
| 1 | **P0** | GitHub Pages not enabled (A1) | `BACKEND_MIGRATION_PLAN.md` **§T1** / `FIRST_PARTY_SETUP.md` action 1 | ✅ Pages free (public repo) | Trakt bounce page → Trakt OAuth registration → Trakt login/sync |
| 2 | **P0** | Trakt OAuth app not registered (A3) | **§T2** / action 3 — *after #1* (redirect URI must be live) | ✅ free dev registration | Trakt login, scrobbling, watchlist sync |
| 3 | **P0** | Simkl OAuth app not registered (A3) | **§T3** / action 4 — independent of #1 (custom-scheme redirect) | ✅ free | Simkl login + sync |
| 4 | **P0** | TMDB API key missing (A5) | **§K1** / action 6 | ✅ free key | Movie/TV metadata & search (anime already works via AniList) |
| 5 | **P1** | Supabase project not provisioned (A2/A6) | **§S1** / action 7 — *largest task; schema must be recreated from client models* | ✅ Supabase Free plan (no paid add-ons; check current free-tier/pause policy) | Cloud sync, gifts, Google login backend, account sessions |
| 6 | **P1** | Google OAuth client not created (A2) | **§G1** / action 5 — *after #5* | ✅ Google Cloud free | Google sign-in (mints ID token for Supabase) |
| 7 | **P1** | TAVRO-owned plugin mirror missing (A4) | **§P1** / action 2 — `gh repo create sascio/TAVRO-Plugins` + push + sync workflow + URL-switch PR | ✅ public repo + Actions free | Removes single point of failure on original-owner repo |
| 8 | **P2** | Post-registration verification sweep | action 8 — after #1–#7 | ✅ | Confirms every round-trip end-to-end |
| 9 | **P2** | Static catalog mirror (optional) | **§C1** (fork content confirmed ready upstream) | ✅ | Fewer live TMDB calls (app works without it, default-off) |
| 10 | **P2** | Cosmetic art re-host + optional keys | **§S2** (after #5), **§K2** (SubDL/Freekz) | ✅ | Gift-art independence; optional subtitle/provider features |
| — | **GAP** | **Email/Password auth & cloud account recovery are not implemented** (A2/A6) | Owner decision — *future code work, not provisioning* (see A2 note: upstream has the same Google-only surface, so this is **not** a regression) | n/a | n/a |

**Dependency chain:** #1 → #2 (Trakt). #3, #4 independent. #5 → #6 → in-app Google login. #7 independent. Everything is completable on free tiers; **no paid service or automatic paid upgrade is required or introduced.**

---

## 2 · Area-by-area audit

### A1 · GitHub Pages and Trakt OAuth callback — **BLOCKED (P0 #1)**

- **Current status:** Pages is **not enabled**; the Trakt callback therefore cannot be served.
- **Already working:**
  - Bounce page source is in-repo at `auth/trakt/index.html` — Infrastructure Verify `trakt_bounce_page_source` = **PASS** ("contains title + `Tavro://` handoff", run `48738458149`).
  - Redirect URI constant is correct and exact: `https://sascio.github.io/TAVRO/auth/trakt/` (`TraktClient.kt:499`), matching what §T2 will register.
  - `trakt_api_reachable` = **PASS** (HTTP 404 on device/code without client id = endpoint alive).
- **Missing:** the hosted page itself. Live check today: `gh api repos/sascio/TAVRO/pages` → **HTTP 404**; `trakt_bounce_page_live` = **FAIL — HTTP 404** (run `48738458149`).
- **Exact owner action (§T1):** Settings → Pages → Source **"Deploy from a branch"** → branch **main** → folder **`/ (root)`** → Save. (CLI `gh api -X POST repos/sascio/TAVRO/pages …` returns 403 for the agent token; it works from the owner account.)
- **Free tier:** ✅ GitHub Pages is free for public repositories.
- **Reproducible verification:**
  ```bash
  gh api repos/sascio/TAVRO/pages --jq '.html_url'     # expect https://sascio.github.io/TAVRO/
  gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO
  # then annotation trakt_bounce_page_live = PASS
  # and opening https://sascio.github.io/TAVRO/auth/trakt/ shows "TAVRO - Trakt Authorization"
  ```

### A2 · Supabase configuration, Email/Password authentication, Google Login — **NOT PROVISIONED (P1 #5, #6)**

- **Current status:** client code is complete for the **Google sign-in path**; no Supabase project exists; **Email/Password does not exist in the client — and never did upstream** (fetched `TheARCreactorGUY/Euthopiar` `SupabaseAuthClient.kt` during this audit: identical three functions — `signInWithGoogleIdToken` (`grant_type=id_token`), `refreshSession`, `signOut`). So Google-only auth is the original design, **not a dropped feature**; email/password + client-side password recovery would be net-new scope (owner decision, listed as GAP above).
- **Already working (code + tests, all green in CI):**
  - `SupabaseAuthClient` — Google ID-token sign-in, refresh, logout (`core/…/supabase/SupabaseAuthClient.kt:31/61/87`).
  - `SupabaseSyncManager.signInWithGoogle` — three-tier token acquisition (Credential Manager → `GetGoogleIdOption` One-Tap → legacy Google Sign-In intent fallback) with **fail-fast when `GOOGLE_WEB_CLIENT_ID` is blank** (`SupabaseSyncManager.kt:292–489`, guard at `:296`).
  - `SupabaseRestClient` — full sync surface: accounts, profiles, settings, playback, watchlist, playlists, addons, `pullSyncBundle` deltas.
  - `SupabaseTokenAuthenticator` — single-flight refresh under a mutex, persists rotated refresh tokens, handles `refresh_token_not_found` as permanent rejection, 120 s expiry margin.
  - Unit tests in CI: `SupabaseSyncOptimizationTest`, `SupabaseAddonModelAndSerializationTest`, `GiftCoreEngineTest`.
- **Missing:** `SUPABASE_URL` / `SUPABASE_ANON_KEY` / `GIFT_RECEIPT_PUBLIC_KEY` secrets; the project, schema, RPCs and `mint-gift-receipt` Edge Function; Google provider wiring (§G1 values into Supabase).
- **Exact owner action:** **§S1** (create project → deploy schema/functions — *recreate from column names in `SupabaseModels.kt`/`SupabaseGiftClient.kt`/`SupabaseRestClient.kt`; this is the single largest provisioning task* → enable Google provider → set keys), then **§G1** (Google Cloud web OAuth client with the Supabase origins), later **§S2** (re-host gift art).
- **Free tier:** ✅ Supabase Free plan covers this (no paid plan; do not enable paid add-ons; check Supabase's current free-tier limits and project-inactivity pause policy).
- **Reproducible verification:**
  ```bash
  gh secret list -R sascio/TAVRO          # owner: SUPABASE_URL / SUPABASE_ANON_KEY present
  curl -s -o /dev/null -w '%{http_code}\n' \
    "https://<ref>.supabase.co/rest/v1/profiles" -H "apikey: <anon-key>"   # schema reachable
  # in-app: Settings → Cloud sync → Sign in with Google; Gift box → sign-in → catalog loads;
  # second device pulls the same state; sign out/in keeps the session (authenticator refresh path)
  ```

### A3 · Trakt and Simkl OAuth registrations and synchronization — **REGISTRATIONS MISSING (P0 #2, #3)**

- **Current status:** both APIs are reachable; both client registrations are absent (workflow checks **SKIP** today); sync implementation is complete and unit-tested.
- **Already working:**
  - `trakt_api_reachable` = **PASS**, `simkl_api_reachable` = **PASS** (HTTP 200) — run `48738458149`.
  - PKCE S256 authorize-URL + code-exchange unit tests green in CI (`TraktAndDebridTest` etc., part of the 762-test suite; FIRST_PARTY "C4" row).
  - Redirect URIs correct: Trakt `https://sascio.github.io/TAVRO/auth/trakt/` (needs A1); Simkl `Tavro://auth/simkl` custom scheme (`SimklClient.kt:283`) — **Simkl does not depend on Pages**.
  - Sync engine present: `MediaSyncManager`, `SyncCoordinator`, `TrackerReconciliationPolicy`.
  - Infrastructure Verify is pre-wired to prove both registrations once secrets exist (`trakt_oauth_registration` does a real `oauth/device/code` round-trip).
- **Missing:** `TRAKT_CLIENT_ID`/`TRAKT_CLIENT_SECRET` and `SIMKL_CLIENT_ID` registrations + repo secrets (both checks currently **SKIP — "owner registration required"**, run `48738458149`).
- **Exact owner action:** **§T2** (trakt.tv/oauth/applications → redirect URI exactly as above → secrets), **§T3** (simkl.com/settings/apps → `Tavro://auth/simkl` → secret). Simkl can be done immediately; Trakt after A1.
- **Free tier:** ✅ both are free developer registrations.
- **Reproducible verification:**
  ```bash
  gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO
  # trakt_oauth_registration -> PASS "device/code -> 200, verification_url=…"
  # simkl_oauth_registration  -> PASS "SIMKL_CLIENT_ID configured"
  # in-app: Settings → Sync → Trakt/Simkl → Connect completes the browser round-trip
  ```

### A4 · TAVRO-owned plugin mirror repository and synchronization workflow — **NOT CREATED (P1 #7)**

- **Current status:** `gh api repos/sascio/TAVRO-Plugins` → **HTTP 404** (today). The app still fetches the official plugin manifest from the **original owner's** repository.
- **Already working:**
  - Plugin runtime + install flow implemented; manifest source checks pass in CI (FIRST_PARTY status table).
  - Upstream content source confirmed live: `TheARCreactorGUY/Plugins` — pushed `2026-12-05`, 849 KB (queried today).
  - Self-contained mirror instructions (including the full `sync-upstream.yml`, cron `17 */6 * * *`) are committed in `BACKEND_MIGRATION_PLAN.md` §P1 and `FIRST_PARTY_SETUP.md` action 2.
- **Missing:** the `sascio/TAVRO-Plugins` repo, its sync workflow run, and the code switch of `OFFICIAL_TAVRO_REPO_URL` (`PluginModels.kt:43`, currently `raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json`; `isOfficialTavroRepo` also matches `thearcreactorguy/plugins` — both must change in the same PR).
- **Exact owner action:** §P1 block — `gh repo create sascio/TAVRO-Plugins --public` → clone upstream → push → add `sync-upstream.yml` → run it → open the URL-switch PR. (Repo creation returns 403 for the agent token; owner account required.)
- **Free tier:** ✅ public repository + Actions scheduling free.
- **Reproducible verification:**
  ```bash
  curl -s https://raw.githubusercontent.com/sascio/TAVRO-Plugins/main/manifest.json | head -c 120   # JSON
  gh workflow run "Mirror upstream plugin repository" -R sascio/TAVRO-Plugins && gh run list -R sascio/TAVRO-Plugins
  git grep "OFFICIAL_TAVRO_REPO_URL" -- core/src/main/java/com/tavro/core/js/PluginModels.kt   # after switch PR
  # in-app: Plugins → Official repository → install a scraper
  ```

### A5 · TMDB API configuration and metadata access — **KEY MISSING (P0 #4)**

- **Current status:** infrastructure reachable, key absent → authenticated TMDB calls return 401; movie/TV metadata is degraded until §K1.
- **Already working:**
  - `tmdb_image_cdn` = **PASS** (200, real JPEG) and `anilist_metadata_roundtrip` = **PASS** (live GraphQL, Cowboy Bebop) — run `48738458149`. Anime metadata works today with no owner action.
  - `tmdb_official_api` = **PASS as "endpoint alive (401 without key); repo secret TMDB_API_KEY not set yet"** — the check automatically upgrades to a real `configuration -> 200 with configured key` assertion once the secret exists (`infra_verify.py:135-147`).
  - Key plumbing is ready: `BuildConfig.TMDB_API_KEY` (credential resolution `local.properties` → env → default) with the **official default** `TMDB_API_BASE_URL = https://api.themoviedb.org/3` (`core/build.gradle.kts:44/48`); the original vault URL was removed by design.
  - Six keyless-URL security tests green in CI (regression guard from run `48611001726` fix).
- **Missing:** the API key itself, in `local.properties` **and** repo secret `TMDB_API_KEY`.
- **Exact owner action:** §K1 — themoviedb.org → Settings → API → create key (free, "developer" usage) → set both locations.
- **Free tier:** ✅ TMDB API keys are free.
- **Reproducible verification:**
  ```bash
  gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO
  # tmdb_official_api -> "api.themoviedb.org configuration -> 200 with configured key"
  # in-app: search a movie → details/poster load; full test suite stays green
  ```

### A6 · Cloud sync, account recovery and device-session handling — **CODE COMPLETE, RUNTIME NOT VERIFIED (blocked on #5)**

- **Current status:** sync/session code paths are implemented and unit-tested; nothing can run end-to-end until §S1.
- **Already working:**
  - Delta sync with watermark reset on fresh sign-in (`SupabaseSyncManager.kt:885-889`) so a new device pulls complete cloud state; `pullSyncBundle` batch API.
  - **Device sessions:** `SupabaseTokenAuthenticator` — single-flight refresh (mutex), rotated refresh token persisted before return, `refresh_token_not_found` treated as permanent rejection (forces clean sign-out rather than retry loops), 120 s expiry margin.
  - **Local account/profile recovery:** `ConfigurationBackupManager` backs up and restores user profiles (incl. PIN hashes) locally — device-level recovery works with no backend.
  - Cloud account recovery via email is **not implemented client-side** (Google-only auth; recovery for Google accounts lives with the Google account itself — consistent with upstream parity, see A2).
  - Tests in CI: `SupabaseSyncOptimizationTest`, `SupabaseAddonModelAndSerializationTest` (green in runs `48655541168`, `48735460599`).
- **Missing:** provisioned backend (§S1) → all runtime verification.
- **Exact owner action:** §S1 (+ §G1 for Google), then the §S1 step-5 test line: sign in with Google → gift catalog loads → second device converges.
- **Free tier:** ✅ (Supabase Free, as A2).
- **Reproducible verification:** CI unit tests (automated) + manual: two devices signed in with the same account → add a watchlist entry on A → appears on B; force-kill/reopen app → session still valid (refresh path); gift redeem on second device.

### A7 · Original-owner infrastructure independence — **VERIFIED AT CODE/CONFIG LEVEL; two content-source gaps remain**

- **Current status:** TAVRO runs on its own configuration; no original-owner backend is wired in. Remaining references are content sources to be mirrored (P1 #7, P2 #10), not backends.
- **Already working (evidence, re-run today):**
  - `python3 verify_migration.py` → **ERRORS (0)**, non-allowlisted euthopiar lines: **0**.
  - Ownership comment + empty defaults enforced in build: `core/build.gradle.kts:54` — *"original-owner workers.dev/github.io hosts are NOT used"*; `GIFT_WORKER_BASE_URL` and `STATIC_CATALOG_BASE_URL` default **empty** (static catalog disabled by default since `3c0cd19`).
  - The `workers.dev` matches found by grep are **generic URI validation rules** (gift deep-link parsing `MainActivity.kt:368`, download payload handling `DownloadEngine.kt:642`, stream URL policy `SequentialStreamManager.kt:100`) — no configured owner host.
  - Official third-party endpoints preserved (Trakt, Simkl, TMDB, AniList, SubDL, debrid providers, Jikan, DoH, `api.github.com/repos/sascio/TAVRO`, …) per `INTEGRATION_DEPENDENCY_MATRIX.md` / audit docs; `NOTICE.md` + six audit docs present.
  - Infrastructure Verify probes TAVRO-owned assets only for ownership claims (`updater_release_feed` → **PASS** `latest=v1.0.0 assets=['app-release.apk']`).
- **Missing / gaps:** (a) `OFFICIAL_TAVRO_REPO_URL` still points at `TheARCreactorGUY/Plugins` (A4, §P1); (b) gift-art URLs stored in Supabase rows still reference original-owner raw paths (data-level, §S2 — only relevant after §S1); (c) optional catalog fork `TheARCreactorGUY/Euthopiar-Catalogs` exists (pushed `2026-12-08`, confirmed today) and is creation-ready for §C1.
- **Exact owner action:** §P1 (P1 #7), §S2 (P2 #10), §C1 optional (P2 #9).
- **Free tier:** ✅ all.
- **Reproducible verification:**
  ```bash
  python3 verify_migration.py                     # ERRORS (0)
  git grep -n "workers.dev\|github.io" -- '*.kt' '*.kts'   # only generic validation + docs
  gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO
  ```

### A8 · Android runtime and integration verification — **CI-VERIFIED; DEVICE NOT VERIFIED**

- **Current status:** every automated gate is green on `main`; no physical/emulator device run has been performed (honestly **NOT VERIFIED**).
- **Already working (evidence):**
  - **Build & Test on merge commit `6ac601c`: SUCCESS** (check-run `149548582197`); PR #20 run `48655541168` SUCCESS — **112 suites, 762 tests, 0 failures, 0 errors** + the 21 SHA-256 pin tests.
  - **Release run `48735460599`: all 14 steps green** — preflight (all four signing secrets + SHA-256 pin present), pin tests, unit tests (**762/0**), production assemble, **signature verification** (annotation `Production release certificate`: `SHA-256=*** (pinned, primary)` = GitHub masking proves cert SHA-256 == pin secret `025ED88B…47AA`; raw apksigner: `SHA-256 digest: 025ed88b…c2e47aa`, `SHA-1 digest: 026787b9…c16864a`, DN `CN=Saif Ali, OU=Tavro, O=Tavro, L=Araria, ST=Bihar, C=91`, v2-only), artifact uploaded, **Attach skipped** (workflow_dispatch, no tag → no publish).
  - Distinct-failure behavior proven live: run `48657375382` failed with annotation title **`SHA-256 pin secret missing`** only.
  - Updater path: `updater_release_feed` **PASS** (release v1.0.0 + asset API-verified; fresh infra-verify also re-confirmed the published asset is the original **DEBUG-signed** v1.0.0 — release untouched).
  - Infrastructure Verify run `48738458149`: **7 passed, 1 failed (Pages), 2 skipped (Trakt/Simkl registrations)** — baseline unchanged.
- **Missing:** on-device checklist — playback across providers, in-app OAuth browser flows, plugin install, gift redeem, update download/install, second-device sync, TV companion. All depend on P0/P1 items above.
- **Exact owner action:** complete actions 1–7, then run action 8's verification sweep on a device.
- **Free tier:** ✅ (owner's existing device; CI free for public repo).
- **Reproducible verification:**
  ```bash
  gh run list -R sascio/TAVRO --limit 10        # CI + release + infra-verify all green
  gh api repos/sascio/TAVRO/actions/runs/48735460599/artifacts   # tavro-release-apk present
  # then FIRST_PARTY_SETUP.md action 8 device checklist
  ```

---

## 3 · Evidence index

| Claim | Evidence |
|---|---|
| Pages disabled | `gh api repos/sascio/TAVRO/pages` → 404 (this audit); infra-verify `trakt_bounce_page_live` FAIL (run `48738458149`) |
| Bounce page source OK | infra-verify `trakt_bounce_page_source` PASS (run `48738458149`) |
| Trakt/Simkl APIs alive | `trakt_api_reachable` PASS, `simkl_api_reachable` PASS (run `48738458149`) |
| Registrations absent | `trakt_oauth_registration` / `simkl_oauth_registration` SKIP — "owner registration required" (run `48738458149`) |
| TMDB key absent, endpoint alive | `tmdb_official_api` PASS "401 without key; secret not set" (run `48738458149`) |
| Anime metadata live | `anilist_metadata_roundtrip` PASS (run `48738458149`) |
| Image CDN live | `tmdb_image_cdn` PASS 200 (run `48738458149`) |
| Update feed TAVRO-owned | `updater_release_feed` PASS `latest=v1.0.0` (run `48738458149`) |
| v1.0.0 release untouched | tags = `[v1.0.0]` only; single asset `app-release.apk` created 2026-12-09; fresh audit: DEBUG-SIGNED `SHA-1=88969351…` (run `48738458149`); Attach skipped in every dispatch |
| Test suite green | 112 suites / 762 tests / 0 failures — runs `48655541168`, `48735460599`, merge check-run `149548582197` |
| Pin tests green | `Release-pin verification script tests` step SUCCESS in runs `48655541168`, `48735460599` (21/21) |
| SHA-256 pin enforced | annotation `Production release certificate` `SHA-256=*** (pinned, primary)` + raw apksigner `025ed88b…` (run `48735460599`); missing-pin error title proven in run `48657375382` |
| Plugin mirror absent | `gh api repos/sascio/TAVRO-Plugins` → 404 (this audit); upstream `TheARCreactorGUY/Plugins` live, pushed 2026-12-05 |
| Email/Password parity | upstream `Euthopiar` `SupabaseAuthClient.kt` fetched this audit — same 3 Google-only functions |
| Independence | `verify_migration.py` → ERRORS (0), non-allowlisted 0 (this audit); `core/build.gradle.kts:54` empty-default ownership rule |
| Catalog fork ready | `TheARCreactorGUY/Euthopiar-Catalogs` pushed 2026-12-08 (queried this audit) |

**Reproduce the whole audit:** `gh run list -R sascio/TAVRO` · `gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO` · `python3 verify_migration.py` · the per-area commands above.

## 4 · Honest NOT-VERIFIED list

- Any on-device behavior (playback, OAuth browser round-trips, plugin install, gift redeem, update install, TV companion).
- Trakt/Simkl/Google sign-in round-trips (blocked on owner registrations — automated checks are wired and will prove them).
- Supabase sync/gifts runtime (blocked on §S1 — largest remaining provisioning task).
- Live TMDB metadata calls (blocked on §K1).
- Whether the published static catalog mirror will be adopted (optional §C1).

## 5 · Constraints honored

Audit-only: no code, workflow, signing, or configuration change was made; this report is the sole added file. No release/tag/publish, no duplicate infrastructure (reuses the three existing workflows + documented mirror pattern), no paid services or upgrades, no feature removed or weakened, production signing configuration untouched, TAVRO's independent identity and official-endpoint set preserved.
