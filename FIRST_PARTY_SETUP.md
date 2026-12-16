# TAVRO — First-Party Infrastructure Setup · Owner Checklist

Companion to `BACKEND_MIGRATION_PLAN.md` (full detail) — this is the **operational checklist**: exact URLs, exact config keys, exact verification. Status markers: ✅ completed here · 👤 requires your account authorization.

---

## ✅ Completed in this pass (no owner action needed)

| # | Item | Evidence |
|---|---|---|
| C1 | **Credential resolution hardened** — every BuildConfig credential now resolves `local.properties` → process env (CI secrets) → default; nothing hardcoded | `core/build.gradle.kts` `credentialValue()` |
| C2 | **Plugin mirror structure staged** — complete ready-to-push repository: `manifest.json` + 10 `providers/*.js` + upstream README/guide + 6-hourly sync workflow | `plugin-repo-staging/` (git-ignored) |
| C3 | **Infrastructure verification workflow** — 10 runtime checks (Pages callback live, Trakt/Simkl reachability + OAuth round-trip with secrets, TMDB CDN + official API, AniList metadata, release feed) with per-check annotations; report-only by default, `strict` input fails the run once setup is done | `.github/workflows/infra-verify.yml` |
| C4 | **OAuth flows code-verified in CI** — Trakt authorize URL + PKCE + exact TAVRO redirect, Simkl authorize URL + PKCE, bounce page deep-link handoff `Tavro://auth/trakt`, manifest scheme acceptance | `TraktAndDebridTest` (762 tests, 0 failures) |
| C5 | **Release signing reworked + SHA-256 pinning** — release builds require a dedicated production keystore from env/CI secrets and **fail fast without it** (never debug-signed, never silently unsigned); every release APK is verified with `apksigner` before upload and **gated on the SHA-256 pin secret `TAVRO_RELEASE_CERT_SHA256`** (missing/malformed/mismatched → distinct hard failure, never a SHA-1 fallback; legacy `TAVRO_RELEASE_CERT_SHA1` is diagnostic-only); published v1.0.0 investigated and documented as a **debug-signed** pre-production seed (tool-verified: SHA-1 `88969351…`); production keystore provisioned and first verified build green (run `48631949434`) | `app/build.gradle.kts`, `release.yml`, `verify_release_signing.py`, `RELEASE_SIGNING.md` |

---

## 👤 Owner actions (in priority order)

### 1 · GitHub Pages — unblocks Trakt callback ⚠ critical path

- **URL:** <https://github.com/sascio/TAVRO/settings/pages>
- **Set:** Source **"Deploy from a branch"** → Branch **`main`** → Folder **`/ (root)`** → **Save**
- (CLI equivalent: `gh api -X POST repos/sascio/TAVRO/pages -f source[branch]=main -f source[path]=/` — returns 403 for my integration token; works with your account)
- **Config keys:** none
- **Verify:** open <https://sascio.github.io/TAVRO/auth/trakt/> → must show **"TAVRO - Trakt Authorization"**; then run the *TAVRO Infrastructure Verify* workflow → `trakt_bounce_page_live` = PASS.
- Status today: ❌ `has_pages=false` (API-verified) — **Trakt login cannot complete until this is done.**

### 2 · Plugin repository `sascio/TAVRO-Plugins`

- **Create:** <https://github.com/new> → name `TAVRO-Plugins` → **Public** (or `gh repo create sascio/TAVRO-Plugins --public` — 403 for my token)
- **Push the staged structure** (already prepared in this workspace under `plugin-repo-staging/`), or run self-contained:
  ```bash
  gh repo create sascio/TAVRO-Plugins --public --description "TAVRO official plugin repository"
  git clone https://github.com/TheARCreactorGUY/Plugins.git /tmp/tavro-plugins
  cd /tmp/tavro-plugins
  mkdir -p .github/workflows
  # copy sync-upstream.yml from TAVRO's plugin-repo-staging/.github/workflows/ here
  git add .github && git commit -m "add upstream mirror workflow" && git push origin main
  gh api -X PUT repos/sascio/TAVRO-Plugins/actions/permissions -f enabled=true
  gh workflow run "Mirror upstream plugin repository" -R sascio/TAVRO-Plugins
  ```
- **Then tell me** — the one-line `OFFICIAL_TAVRO_REPO_URL` switchover PR follows immediately (exact snippet in `BACKEND_MIGRATION_PLAN.md` §P1).
- **Verify:** <https://raw.githubusercontent.com/sascio/TAVRO-Plugins/main/manifest.json> returns JSON `"name": "Community-Providers"`; in-app Plugin manager → Official repository → installs a scraper.

### 3 · Trakt OAuth registration

- **URL:** <https://trakt.tv/oauth/applications/new> (signed in as your account)
- **Fill:** Name `TAVRO` · **Redirect uri:** `https://sascio.github.io/TAVRO/auth/trakt/` (exact, trailing slash) · leave CORS origins blank
- **Config keys (either place — both supported since C1):**
  - local: `local.properties` → `TRAKT_CLIENT_ID=…` and `TRAKT_CLIENT_SECRET=…` (git-ignored), **or**
  - CI: repo **Settings → Secrets and variables → Actions** → secrets `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET`
- **Verify:** run *Infrastructure Verify* → `trakt_oauth_registration` = PASS (returns a real device verification URL); in-app Settings → Sync → Trakt → Connect → authorize → scrobble appears on trakt.tv.
- Depends on action 1 (redirect must already serve).

### 4 · Simkl OAuth registration

- **URL:** <https://simkl.com/oauth2/applications> (your account → Settings → Apps → create)
- **Fill:** Redirect uri `Tavro://auth/simkl` (exact)
- **Config key:** `SIMKL_CLIENT_ID=…` (local.properties or Actions secret `SIMKL_CLIENT_ID`)
- **Verify:** *Infrastructure Verify* → `simkl_oauth_registration` = PASS (configured); in-app Settings → Sync → Simkl → Connect → watchlist round-trips at simkl.com.
- No Pages dependency (custom-scheme callback).

### 5 · Google login (Google Cloud OAuth client)

- **URL:** <https://console.cloud.google.com/apis/credentials> → project (create `tavro-app` if needed)
- **Consent screen:** External · app name **TAVRO** · scopes `openid email profile` · add your Google account as test user
- **Create OAuth client → Web application:**
  - Authorized JavaScript origins: `https://<project-ref>.supabase.co` (from action 7)
  - Authorized redirect URIs: `https://<project-ref>.supabase.co/auth/v1/callback`
  - Add **Authorized Android application**: package **`com.tavro.app`** · register **two** SHA-1 fingerprints:
    ```bash
    # (a) your local debug keystore — for day-to-day debug builds
    keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA1
    # (b) the PRODUCTION release SHA-1 — printed by the release workflow as the
    #     "Production release certificate" notice after the first provisioned
    #     build; also recorded in RELEASE_SIGNING.md §5. CI-built debug APKs use
    #     a per-run ephemeral debug key and cannot be registered.
    ```
- **Config keys:** `GOOGLE_WEB_CLIENT_ID=<client-id>.apps.googleusercontent.com` (local or Actions secret). The client **secret** goes **only** into Supabase's Google provider (action 7) — never in the app or repo.
- **Verify:** in-app Settings → Cloud sync → **Sign in with Google** → account session created; second device sees synced watchlist.

### 6 · TMDB API key (metadata — required since the vault removal)

- **URL:** <https://www.themoviedb.org/settings/api> → create key (free, "developer" usage)
- **Config key:** `TMDB_API_KEY=…` (local.properties **or** Actions secret `TMDB_API_KEY`)
- **Verify:** *Infrastructure Verify* → `tmdb_official_api` = PASS with *“configuration -> 200 with configured key”*; in-app home/search loads rows. (`tmdb_image_cdn` already proves the TMDB CDN path keylessly.)
- Optional keys, same mechanism: `SUBDL_API_KEY` (subtitles), `FREEKZ_KEY_TOKEN`.

### 7 · Supabase — determination & project (only if you want cloud features)

**Does TAVRO genuinely require Supabase?** — **For full feature parity: YES for exactly three feature groups; otherwise NO:**

| Feature group | Needs Supabase? | Without it |
|---|---|---|
| Cloud sync (watchlist/progress/playlists/settings/addons across devices), Google login, Gift box (sign-in, redemption, cosmetic catalog, BMC wall) | **Yes** | Features stay visible and fail honestly with error states (e.g. sign-in reports *“Google Web Client ID is not configured.”*) — nothing hidden or stubbed |
| Local library, playback, downloads, Trakt/Simkl sync, plugins, TV companion, updates, settings | **No** | Fully operational |

So: **core app is independent without Supabase**; provisioning it is required only to re-enable the sync/gift/Google-login feature group.

- **Create:** <https://supabase.com/dashboard> → New project (suggested ref `tavro` → `https://tavro.supabase.co`)
- **Deploy schema/functions** — exact surface the app calls is inventoried in `BACKEND_INDEPENDENCE_AUDIT.md` §2.4 (tables `profiles, watchlist, playback_history, user_playlists, user_settings, user_addons, user_accounts, cosmetic_catalog_items`; RPC `rpc_list_bmac_supporters` + gift RPCs; Edge Function `mint-gift-receipt`). No schema exists in either repo — recreate from `SupabaseModels.kt`/`SupabaseGiftClient.kt` column reads or export from a tenant you control. **I will not invent credentials or schema values.**
- **Auth → Providers → Google:** enable · paste action-5 web client ID + secret · Site URL `https://sascio.github.io/TAVRO/`
- **Config keys:** `SUPABASE_URL=https://<ref>.supabase.co`, `SUPABASE_ANON_KEY=<anon key>`, `GIFT_RECEIPT_PUBLIC_KEY=<SPKI base64 of mint-gift-receipt's public key>` (local or Actions secrets, same names)
- **Verify:** *Infrastructure Verify* after secrets set; in-app Google sign-in + gift redeem + second-device sync.

### 8 · Post-registration verification sweep

```bash
gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO -f strict=true
```
Then per `BACKEND_VERIFICATION_EVIDENCE.md` §5 device checklist (Trakt connect, Simkl connect, Google sign-in, gift redeem, adb-logcat network-destination audit). **Mark each integration operational only after its round-trip passes** — the workflow's `strict` mode turns any missing piece red.

---

## Configuration key reference (single source of truth)

| Key | Where to enter | Consumed by |
|---|---|---|
| `TRAKT_CLIENT_ID` / `TRAKT_CLIENT_SECRET` | `local.properties` or Actions secret | `TraktClient` |
| `SIMKL_CLIENT_ID` | `local.properties` or Actions secret | `SimklClient` |
| `TMDB_API_KEY` | `local.properties` or Actions secret | `TmdbBridge`, JS plugins |
| `TMDB_API_BASE_URL` | optional override (default official) | `TmdbBridge.BASE_URL` |
| `GOOGLE_WEB_CLIENT_ID` | `local.properties` or Actions secret | `SupabaseSyncManager` |
| `SUPABASE_URL` / `SUPABASE_ANON_KEY` | `local.properties` or Actions secret | Supabase auth/REST/gifts |
| `GIFT_RECEIPT_PUBLIC_KEY` | `local.properties` or Actions secret | `Es256ReceiptVerifier` |
| `SUBDL_API_KEY`, `FREEKZ_KEY_TOKEN` | optional | SubDL / Freekz |
| `STATIC_CATALOG_BASE_URL` | optional (default off) | static catalog CDN |
| `GIFT_WORKER_BASE_URL` | unused at runtime (legacy) | — |

Resolution order: environment variable (CI secrets) → `local.properties` → default (`core/build.gradle.kts`) — env-first so test placeholders can never shadow CI secrets in release APKs. `local.properties` is git-ignored; Actions secrets are masked in logs; **never commit any of these values.**

## Automated verification runs (TAVRO Infrastructure Verify)

| Run | Result | Notes |
|---|---|---|
| `48531259457` | 12 reported (9✓/1✗/2⏭) | first run — exposed a double-count bug in skip accounting (fixed) |
| `48533550306` | 10 checks: 6✓/2✗/2⏭ | exposed spurious updater `403` from unauthenticated shared-IP rate limit (fixed with workflow token) |
| **`48535498465`** | **10 checks: 7✓ / 1✗ / 2⏭** | **authoritative baseline** — see breakdown below |

**Breakdown of `48535498465` (report-only mode, run green by design):**

- ✅ `trakt_bounce_page_source` — `auth/trakt/index.html` has title + `Tavro://auth/trakt` handoff
- ❌ `trakt_bounce_page_live` — `https://sascio.github.io/TAVRO/auth/trakt/` → **HTTP 404** → *owner action 1 (Pages)*
- ✅ `trakt_api_reachable` — `api.trakt.tv` responds
- ⏭ `trakt_oauth_registration` — repo secret `TRAKT_CLIENT_ID` not set → *owner action 3*
- ✅ `simkl_api_reachable` — `api.simkl.com` → HTTP 200
- ⏭ `simkl_oauth_registration` — repo secret `SIMKL_CLIENT_ID` not set → *owner action 4*
- ✅ `tmdb_image_cdn` — `image.tmdb.org` → HTTP 200, image/jpeg, 98,558 bytes (live TMDB CDN round-trip)
- ✅ `tmdb_official_api` — `api.themoviedb.org/3/configuration` → HTTP 401 without key (endpoint alive; becomes 200 once `TMDB_API_KEY` secret is set → *owner action 6*)
- ✅ `anilist_metadata_roundtrip` — live GraphQL → `AniList Media(id=1) -> Cowboy Bebop`
- ✅ `updater_release_feed` — `api.github.com/repos/sascio/TAVRO/releases/latest` → `latest=v1.0.0 assets=['app-release.apk']`

Re-run any time: `gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO` · after setup completes add `-f strict=true` to make any remaining gap fail the run.

## Current verification status (honest)

| Integration | Automated | Round-trip |
|---|---|---|
| Trakt | URL/PKCE/redirect unit tests ✅ · API reachability (workflow) | ❌ blocked on actions 1 + 3 |
| Simkl | URL/PKCE unit tests ✅ · API reachability (workflow) | ❌ blocked on action 4 |
| Google login | fail-fast guard unit-tested ✅ | ❌ blocked on actions 5 + 7 |
| TMDB | CDN round-trip (workflow, keyless) · official API 401-alive | ❌ authenticated calls blocked on action 6 |
| Plugins | manifest source checks ✅ | ❌ blocked on action 2 |
| Supabase sync/gifts | code paths traced ✅ | ❌ blocked on action 7 |
| Updates | release `v1.0.0` + APK API-verified ✅ | device download = device checklist |
| AniList metadata | **live GraphQL round-trip (workflow)** ✅ | — |
