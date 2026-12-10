# TAVRO — Backend Migration Plan

Goal: TAVRO owns and controls every credential, registration, and piece of infrastructure it depends on, while official public third-party APIs stay as they are. Sections marked **✅ DONE** were executed during this audit; sections marked **👤 OWNER** require actions only the repository/account owner can perform (this environment's GitHub integration cannot create repositories, enable Pages, or register OAuth clients).

---

## Status overview

| ID | Dependency | Replacement | State |
|---|---|---|---|
| M1 | TMDB vault proxy (default) | Official TMDB API + deployer `TMDB_API_KEY` | ✅ **DONE** (`3c0cd19`) |
| M2 | Static catalog CDN (default) | Disabled by default; TAVRO-owned mirror when provisioned | ✅ default **DONE** / 👤 mirror pending (§C1) |
| M3 | Gift worker default (unused) | Empty default | ✅ **DONE** (`3c0cd19`) |
| M4 | AllDebrid `agent=Euthopiar` | `agent=tavro` | ✅ **DONE** (`3c0cd19`) |
| M5 | Startup DNS prefetch of owner domains | Derived from configured endpoints | ✅ **DONE** (`3c0cd19`) |
| M6 | Official plugin repository | TAVRO-owned mirror + URL switch | 👤 §P1 |
| M7 | Trakt bounce-page hosting | GitHub Pages on `sascio/TAVRO` | 👤 §T1 |
| M8 | Trakt OAuth client registration | New registration with TAVRO redirect | 👤 §T2 |
| M9 | Simkl OAuth client registration | New registration with TAVRO scheme | 👤 §T3 |
| M10 | Google OAuth client (login) | New Google Cloud OAuth client (TAVRO package + SHA-1s) | 👤 §G1 |
| M11 | Supabase tenant (sync/gifts) | New TAVRO Supabase project + schema/functions | 👤 §S1 |
| M12 | TMDB API key | Free TMDB key for TAVRO builds | 👤 §K1 |
| M13 | SubDL / Freekz keys (optional features) | TAVRO/deployer keys | 👤 §K2 |
| M14 | Cosmetic art hosted on owner domains (DB data) | Re-host under TAVRO-controlled storage | 👤 §S2 (after S1) |
| M15 | Gift-web assetlinks verification (legacy host) | Irrelevant once M2/M3 mirrors exist; legacy links remain L-surface | ℹ️ no action required |

---

## ✅ M1 — TMDB: official API default (executed)

**Code:** `core/build.gradle.kts` adds `TMDB_API_BASE_URL` (default `https://api.themoviedb.org/3`); `TmdbBridge.BASE_URL` now seeds from it (was `const` vault URL); `TmdbQuotaOptimizationTest` pins the mocked vault host per-suite; startup prefetch no longer warms vault/DNS of owner domains.

**Why safe:** `FetchBridge` still recognizes `euthopiar-vault…` URLs from third-party plugins and rewrites them to `BASE_URL` with key injection — so even hostile/legacy plugin configs cannot route traffic to the original owner's proxy. Quota/backoff logic keys off `isVaultUrl(BASE_URL)` and is inert against the official host.

**Owner follow-up:** register a TMDB API key (§K1). Without it, TMDB-backed features return auth errors (the app no longer piggybacks on anyone else's key — that is the point).

## ✅ M2/M3/M5 — catalog, gift worker, prefetch (executed)

- `STATIC_CATALOG_BASE_URL` default `""` → static catalog disabled; `TmdbBridge.isStaticCatalogActive()` handles empty natively (already covered by `OnboardingViewModelTest`).
- `GIFT_WORKER_BASE_URL` default `""` (field had **no runtime consumer** — gift flows go through Supabase).
- Prefetch derives hosts from `TmdbBridge.BASE_URL` + `STATIC_CATALOG_BASE_URL` (+ fixed `image.tmdb.org`, `graphql.anilist.co`).

## ✅ M4 — AllDebrid agent identifier (executed)

`AllDebridAndTorBoxClients.kt:20`: `agent=Euthopiar` → `agent=tavro`. The `agent` parameter is a free-form application identifier on AllDebrid's public API v4 (not a secret, not an endpoint). No test asserted the old value.

---

## 👤 §P1 — Official plugin repository → TAVRO-owned mirror

**Why:** `OFFICIAL_TAVRO_REPO_URL` (`PluginModels.kt:43`) points at `TheARCreactorGUY/Plugins` — original-owner infrastructure that every fresh install fetches at startup.

**Why not done in this pass:** creating repositories returned HTTP 403 (`Resource not accessible by integration`) for this environment's GitHub token — it is scoped to `sascio/TAVRO` only.

**Owner steps (≈5 minutes, `gh` CLI or browser):**

```bash
# 1. Create the TAVRO-owned public mirror and copy upstream content
gh repo create sascio/TAVRO-Plugins --public \
  --description "TAVRO official plugin repository (community providers mirror)"
git clone https://github.com/TheARCreactorGUY/Plugins.git /tmp/plugins-mirror
cd /tmp/plugins-mirror
git remote set-url origin https://github.com/sascio/TAVRO-Plugins.git
git push origin main

# 2. Add an auto-sync workflow so upstream plugin updates keep flowing
cat > .github/workflows/sync-upstream.yml <<'EOF'
name: Mirror upstream plugin repository
on:
  schedule:
    - cron: "17 */6 * * *"
  workflow_dispatch:
permissions:
  contents: write
jobs:
  sync:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 0
      - run: |
          git remote add upstream https://github.com/TheARCreactorGUY/Plugins.git || true
          git fetch upstream main
          git merge --no-edit upstream/main || {
            git checkout upstream/main -- .
            git add -A
            git commit -m "mirror: take upstream content on divergence"
          }
          git push origin main
EOF
git add .github/workflows/sync-upstream.yml
git commit -m "add upstream mirror workflow"
git push origin main

# 3. Enable Actions on the new repo (forks/new repos may need it)
gh api -X PUT repos/sascio/TAVRO-Plugins/actions/permissions -f enabled=true
gh workflow run "Mirror upstream plugin repository" -R sascio/TAVRO-Plugins   # prime it once
```

**Follow-up PR in TAVRO (one line, do after step 1):**

```kotlin
// core/src/main/java/com/tavro/core/js/PluginModels.kt
const val OFFICIAL_TAVRO_REPO_URL =
    "https://raw.githubusercontent.com/sascio/TAVRO-Plugins/main/manifest.json"
fun isOfficialTavroRepo(repoUrl: String): Boolean {
    val norm = repoUrl.trim().lowercase()
    return norm.contains("sascio/tavro-plugins") || norm.contains("thearcreactorguy/plugins")
}
```

(The legacy `thearcreactorguy/plugins` clause keeps already-stored user repositories badge-compatible; fresh installs use the TAVRO mirror.)

**Content note:** plugin `author: "Euthopiar Core Team"` fields inside `manifest.json` are upstream *content attribution* — preserved as-is (license/attribution requirement).

---

## 👤 §T1 — Enable GitHub Pages for the Trakt bounce page

**Evidence of gap:** `GET /repos/sascio/TAVRO/pages` → 404, `has_pages=false`. Upstream equivalent is live (`https://thearcreactorguy.github.io/Euthopiar/` → `built`), which is exactly why Trakt login worked for the original app.

**Owner steps:**

```bash
gh api -X POST repos/sascio/TAVRO/pages -f source[branch]=main -f source[path]=/
# or: Repository → Settings → Pages → Source: "Deploy from a branch" → main / (root) → Save
```

The repo already contains the TAVRO-branded bounce page at `auth/trakt/index.html` and `index.html`; no code change needed. Verify after ~1 minute: `https://sascio.github.io/TAVRO/auth/trakt/` must render "TAVRO - Trakt Authorization".

**Note:** this same Pages enablement is what makes `TRAKT_REDIRECT_URI` functional.

## 👤 §T2 — Trakt OAuth client registration (TAVRO)

1. Sign in at `https://trakt.tv/oauth/applications` (owner account) → **New Application**.
2. Name: `TAVRO` (or `TAVRO Android`).
3. Redirect uri: `https://sascio.github.io/TAVRO/auth/trakt/` — exact match required.
4. Javascript (cors) origins: leave blank.
5. Copy the **Client ID** (and secret if issued) → `local.properties`:
   ```
   TRAKT_CLIENT_ID=<client-id>
   TRAKT_CLIENT_SECRET=<client-secret-if-issued>
   ```
6. Rebuild. Test: Settings → Sync → Trakt → Connect.

## 👤 §T3 — Simkl OAuth client registration (TAVRO)

1. `https://simkl.com/settings/apps` (owner account) → create app.
2. Redirect uri: `Tavro://auth/simkl` (custom scheme; exact match).
3. Copy Client ID → `local.properties`:
   ```
   SIMKL_CLIENT_ID=<client-id>
   ```
4. Rebuild; test Settings → Sync → Simkl → Connect.

## 👤 §G1 — Google Cloud OAuth client (Google login)

Google login is only used to mint an ID token for Supabase — a **web** OAuth client suffices:

1. Google Cloud Console → new project (suggested name: `tavro-app`).
2. **APIs & Services → OAuth consent screen** → External → app name `TAVRO` → add scopes `openid`, `email`, `profile` → add yourself as a test user.
3. **Credentials → Create Credentials → OAuth client ID → Web application**:
   - Authorized JavaScript origins: `https://<project-ref>.supabase.co` (from §S1).
   - Authorized redirect URIs: `https://<project-ref>.supabase.co/auth/v1/callback`.
4. Under the same web client, **add Authorized Android applications**:
   - Package name: `com.tavro.app`
   - SHA-1 (register both): (a) your local debug keystore →
     `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`;
     (b) the **production release** SHA-1
     `026787B9883764FDA17A3FFC0D4F4D667C16864A` (verified by release run
     `48631949434`, recorded in `RELEASE_SIGNING.md` §5). CI debug APKs use
     a per-run ephemeral debug key (changes every run) and cannot be
     registered.
5. Put values in `local.properties` **and** Supabase (§S1 step 4):
   ```
   GOOGLE_WEB_CLIENT_ID=<client-id>.apps.googleusercontent.com
   ```
   The Google client **secret** goes only into Supabase's Google provider config — never into the app.

No Firebase is involved; no Euthopiar Google project is referenced anywhere.

## 👤 §S1 — TAVRO Supabase project (sync, accounts, gifts)

1. `https://supabase.com` → new project (suggested ref: `tavro` → `https://tavro.supabase.co`).
2. Deploy schema + functions — full surface the app calls (from `BACKEND_INDEPENDENCE_AUDIT.md` §2.4):
   - **Tables:** `profiles`, `watchlist`, `playback_history`, `user_playlists`, `user_settings`, `user_addons`, `user_accounts`, `cosmetic_catalog_items`.
   - **RPCs:** `rpc_list_bmac_supporters` + the generic `rest/v1/rpc/*` entry/exit RPCs used by `SupabaseGiftClient.kt:243`.
   - **Edge Function:** `mint-gift-receipt` (signs gift receipts with ES-256; its **public** key is what `GIFT_RECEIPT_PUBLIC_KEY` must contain).
   - *Migration source:* the original schema is not in either repository — recreate from the column names the client reads (`SupabaseModels.kt`, `SupabaseGiftClient.kt`, `SupabaseRestClient.kt`) or export it from the original tenant if you control it. This is the single largest provisioning task; budget time accordingly.
3. **Authentication → Providers → Google** → enable; paste §G1 web client ID + secret; set Site URL to `https://sascio.github.io/TAVRO/`.
4. **Project Settings → API** → copy URL + `anon public` key → `local.properties`:
   ```
   SUPABASE_URL=https://tavro.supabase.co
   SUPABASE_ANON_KEY=<anon-key>
   ```
5. Rebuild; test: Settings → Cloud sync → Sign in with Google; Gift box → sign-in → catalog loads.

## 👤 §S2 — Re-host cosmetic art (after §S1)

Gift art URLs currently stored in Supabase rows point at `raw.githubusercontent.com/TheARCreactorGUY/...` / owner domains (data-level, see R5). Re-upload assets to TAVRO-controlled storage (Supabase Storage bucket or `sascio/TAVRO` raw paths) and update `art_url`/`thumbnail_url` rows. `CosmeticSanitizer` already accepts `raw.githubusercontent.com`, `tavro.github.io`, `*.supabase.co`, `*.workers.dev`.

## 👤 §C1 — Static catalog mirror (optional performance feature)

The static catalog is an *optimization* (fewer live TMDB calls); the app fully works without it (default-off since `3c0cd19`). To restore it under TAVRO ownership:

```bash
gh repo create sascio/TAVRO-Catalogs --public \
  --description "TAVRO static catalog generator"
git clone https://github.com/TheARCreactorGUY/Euthopiar-Catalogs.git /tmp/cat
cd /tmp/cat && git remote set-url origin https://github.com/sascio/TAVRO-Catalogs.git
git push origin main
gh secret set TMDB_API_KEY -R sascio/TAVRO-Catalogs   # value from §K1
gh api -X PUT repos/sascio/TAVRO-Catalogs/actions/permissions -f enabled=true
gh api -X POST repos/sascio/TAVRO-Catalogs/pages -f source[branch]=main -f source[path]=/ # or Source: GitHub Actions
gh workflow run update-catalogs.yml -R sascio/TAVRO-Catalogs
```

Then set `local.properties`:
```
STATIC_CATALOG_BASE_URL=https://sascio.github.io/TAVRO-Catalogs
```
(Fork is creation-ready content-wise: generator script + `update-catalogs.yml` workflow confirmed present upstream.)

## 👤 §K1 — TMDB API key (required for metadata)

1. `https://www.themoviedb.org/settings/api` → create an API key (free; select "developer" usage).
2. `local.properties`: `TMDB_API_KEY=<key>`.

## 👤 §K2 — Optional feature keys

```
SUBDL_API_KEY=<key from https://subdl.com>      # subtitle search (optional)
FREEKZ_KEY_TOKEN=<token if used>                # freekz provider (optional)
```

---

## Explicit non-goals (per requirements)

- **No custom backend is being built.** All metadata/auth/sync flows use official public APIs (TMDB, Trakt, Simkl, Google, Supabase's hosted service). The only "infra" TAVRO adds is static GitHub hosting (Pages/raw) it already owns.
- **No official third-party endpoint was changed.**
- **No integration was removed**; every feature remains available once its registration exists.
- **No secret was created, committed, or printed** by this plan.
