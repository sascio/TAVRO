# TAVRO — Backend Verification Evidence

**Date:** 2026-12-09 · All evidence is from real runs/queries in this environment. Items that could not be executed are explicitly marked **NOT VERIFIED** — nothing here is inferred from compilation alone, and no test result is fabricated.

---

## 1. Build & test evidence (GitHub Actions, `sascio/TAVRO`)

| Run | Ref | Result |
|---|---|---|
| [`48358397321`](https://github.com/sascio/TAVRO/actions/runs/48358397321) | PR #5 — **backend-independence changes** (`3c0cd19`: official TMDB default, emptied catalog/gift-worker defaults, derived prefetch, AllDebrid agent) | ✅ **112 test suites · 762 tests · 0 failures · 0 errors** (workflow annotation emitted from JUnit XML) |
| `48343562772`, `48341574571`, `48341295149`, `48328366828` | main / earlier PRs | ✅ same 762/0/0 profile |

These suites include the quota/backoff tests that specifically exercise vault-routing (`TmdbQuotaOptimizationTest`, now pinning the mocked vault host per-suite) and the FetchBridge vault→official rewrite tests (`FetchBridgeConsolidationTest`) — i.e., the isolation logic itself is under test and green.

## 2. Structural verification

| Check | Command / query | Result |
|---|---|---|
| Rebrand + branding allowlist | `python3 verify_migration.py` | ✅ 458 kt package/path matches, 2,874 imports checked, 65 XML + 3 JSON parse, **0 errors, 0 non-allowlisted lines** |
| Google client IDs in repo | `grep -rn "apps.googleusercontent.com"` (source/gradle/xml/yml/html) | ✅ **0 hits** |
| Supabase tenant hostnames in main source | `grep -rn "[a-z0-9]+.supabase.co" app/src/main core/src/main` | ✅ **0 hits** (only BuildConfig consumers + sanitizer suffix allowlist) |
| Secret-shaped literals | `grep -rniE '(client_secret\|api_key\|token\|password)\s*=\s*"[A-Za-z0-9_-]{16,}"'` | ✅ **0 hits** |
| Workflow secret references | `grep -rn "secrets." .github/workflows/` | ✅ **0 hits** (CI uses inline `ci-placeholder-*` values only) |
| `local.properties` tracked | `git ls-files \| grep local.properties` | ✅ **0** (git-ignored) |
| Original-owner hosts as gradle defaults | `grep -rn "sehgalvansh716\|thearcreactorguy" *.gradle.kts */*.gradle.kts` | ✅ **0 hits after `3c0cd19`** |
| Vault string inventory | repo-wide grep | present only as: FetchBridge *rewrite* patterns, `isVaultUrl` guards, DohDns TTL table (inert), test fixtures — **no default call path** |

## 3. GitHub-side facts (queried via `api.github.com`)

| Fact | Query | Result |
|---|---|---|
| TAVRO Trakt bounce page hosting | `GET /repos/sascio/TAVRO/pages` → 404; `has_pages` | ❌ **false — Pages not enabled** (blocker B1; upstream equivalent `thearcreactorguy.github.io/Euthopiar/` returns `built`) |
| Upstream plugin repo exists & active | `GET /repos/TheARCreactorGUY/Plugins` | `archived=false`, `pushed_at=2026-12-05` (dependency R1 alive) |
| Plugin manifest fetchable | `GET /repos/TheARCreactorGUY/Plugins/contents/manifest.json` | ✅ 8,317 B — structure confirmed: relative `filename: "providers/*.js"` → mirror (§P1) is content-complete |
| Upstream catalog repo + generator | `GET /repos/TheARCreactorGUY/Euthopiar-Catalogs` + contents | ✅ repo active (`pushed_at=2026-12-08`), contains `scripts/` + `.github/workflows/update-catalogs.yml` (builds `public/` → GitHub Pages every 6 h) — fork plan §C1 is viable |
| TAVRO release system | `gh release view v1.0.0` | ✅ `TAVRO v1.0.0` with `app-release.apk` attached (updater consumes any `.apk` asset) |
| Scope limits encountered (honest record) | `POST /repos/…/fork`, `POST /repos` (create), `POST /repos/sascio/TAVRO/pages` | ❌ HTTP 403 `Resource not accessible by integration` — this environment's token is limited to the existing `sascio/TAVRO` repository; hence §P1/§T1/§S1 are owner actions |

## 4. Runtime network destinations observed

**NOT VERIFIED — egress restricted to `github.com`/`api.github.com`/`codeload.github.com`/npm/pypi.** No live request could be issued from this environment to `api.trakt.tv`, `api.simkl.com`, `api.themoviedb.org`, `*.supabase.co`, `*.workers.dev`, `accounts.google.com`, `sascio.github.io`, or any content host.

What *was* verified instead (static execution traces, call-site level — full chains in `BACKEND_INDEPENDENCE_AUDIT.md` §3):

| Flow | Traced chain | Destinations after `3c0cd19` | Live status |
|---|---|---|---|
| Google login | UI → `signInWithGoogle` → Credential Manager/GoogleSignIn → `auth/v1/token?grant_type=id_token` | Google (O) + deployer Supabase (D) — **no E** | NOT VERIFIED (B4) |
| Trakt connect | `TraktClient.getAuthorizationUrl` → `trakt.tv/oauth/authorize` → Pages bounce → `api.trakt.tv/oauth/token` | Trakt (O) + TAVRO Pages (T, disabled) | NOT VERIFIED (B1/B2) |
| Simkl connect | `SimklClient` → `simkl.com/oauth2/authorize` → `Tavro://auth/simkl` → `api.simkl.com/oauth2/token` | Simkl (O) | NOT VERIFIED (B3) |
| TMDB metadata | `TmdbBridge`/`FetchBridge`/`MediaSyncManager` → `BASE_URL` + `api_key` | **official `api.themoviedb.org`** (default) | NOT VERIFIED (B6, no key/egress) |
| Cloud sync / gifts | `SupabaseSyncManager`/`SupabaseGiftClient` → `{SUPABASE_URL}/auth/v1\|rest/v1\|functions/v1` | deployer Supabase (D) — **no E** | NOT VERIFIED (B5) |
| App update | `AppUpdateManager` → `api.github.com/repos/sascio/TAVRO/releases/latest` | TAVRO repo (T) | ✅ release `v1.0.0` exists with APK (API-verified); full device download NOT VERIFIED (B10) |
| Plugin sync | `PluginRepositoryService.getDefaultRepository()` → `raw.githubusercontent.com/TheARCreactorGUY/Plugins/...` | **original owner (R1)** | NOT VERIFIED (B7) — mirror prepared |
| DNS prefetch at startup | derived hosts: `image.tmdb.org`, `graphql.anilist.co`, host of `BASE_URL`, host of static-catalog URL (empty→skipped) | **no original-owner domain contacted by default** | code-verified (`TavroApp.kt:44-53`); live NOT VERIFIED (B9) |

## 5. What a device smoke-test must cover (owner checklist)

After completing `BACKEND_MIGRATION_PLAN.md` sections T1–T3, G1, S1, K1:

1. Settings → Sync → **Trakt** → connect → open a title → scrobble appears on trakt.tv.
2. Settings → Sync → **Simkl** → connect → watchlist round-trip.
3. Settings → Cloud sync → **Google sign-in** → second device sees watchlist (Supabase round-trip).
4. Gift box → sign-in → catalog loads → redeem a code.
5. Home screen loads rows with **no** `workers.dev` / `thearcreactorguy.github.io` connections in `adb logcat`/proxy (expected: only `api.themoviedb.org`, `image.tmdb.org`, configured Supabase, plugin raw host after §P1).
6. Plugin manager → official repo listed → install/update a scraper.
7. Update check → finds `v1.0.0`.

Mark each VERIFIED only when performed on a real device; record results here.
