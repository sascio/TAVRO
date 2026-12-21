# TAVRO — Backend Independence Audit

**Date:** 2026-12-09 · **Repo:** `sascio/TAVRO` · **Source of record:** full-repo static trace + GitHub API verification + CI build/test evidence. Every endpoint below was traced to its runtime call site; string-search hits that are test fixtures, URL-classification heuristics, or blocklists are explicitly labelled.

Ownership classes used throughout:

| Class | Meaning |
|---|---|
| **T** | TAVRO-owned (account/repo `sascio`) |
| **O** | Official public third-party service (Google, TMDB, Trakt, …) — stays |
| **E** | Original-owner (TheARCreactorGUY / Euthopiar) infrastructure |
| **D** | Deployer-provided via `local.properties` (empty default, no value in repo) |
| **U** | Unknown / unverifiable from this environment |
| **L** | Legacy compatibility surface (declared, never called by TAVRO code) |

---

## 1. Summary of findings

1. **Before this audit's fixes, three original-owner backends were wired as production defaults** (TMDB vault proxy, static catalog CDN, gift worker). All three have been severed in this PR (`3c0cd19`): defaults now point to the official TMDB API and to "disabled".
2. **No credential, API key, client secret, or token of any kind exists in the repository.** All secrets are read from `local.properties` (git-ignored) with empty defaults; CI uses only non-secret placeholders.
3. **Google login, Trakt, Simkl, Supabase and gift redemption all depend on deployer-provided registrations** — the app contains *no* original-owner OAuth client IDs. Google sign-in fails with an explicit "not configured" error when unconfigured.
4. **One hard original-owner content dependency remains by default:** the official plugin repository `raw.githubusercontent.com/TheARCreactorGUY/Plugins`. Replacement (TAVRO-owned mirror) is prepared as exact owner steps in `BACKEND_MIGRATION_PLAN.md` §P1 — blocked only by repository-creation permissions on the GitHub integration used here.
5. **The Trakt OAuth redirect page (`https://sascio.github.io/TAVRO/auth/trakt/`) is TAVRO-owned in code but GitHub Pages is not yet enabled** (`has_pages=false`, API evidence) — Trakt login cannot complete end-to-end until the owner enables Pages. Exact steps in `BACKEND_MIGRATION_PLAN.md` §T1.
6. No Firebase, no analytics, no crash reporting, no push notifications, no certificate pinning, no remote feature flags, no webhooks, no dynamic links exist in the app — several categories are simply not used.

---

## 2. Complete endpoint inventory (traced to call sites)

### 2.1 Original-owner (E) — dependency status after this audit

| Endpoint / host | Class | Runtime call site(s) | Purpose | Status after `3c0cd19` |
|---|---|---|---|---|
| `euthopiar-vault.sehgalvansh716.workers.dev/3` | **E** | `TmdbBridge.BASE_URL` (107 refs: `TmdbBridge` itself, `MediaSyncManager.kt:292`, `FetchBridge.kt:63-106` rewrites, home catalogs, logos, search) | TMDB API proxy (holds the original owner's TMDB key server-side) | **REMOVED AS DEFAULT.** `BASE_URL` now seeds from `BuildConfig.TMDB_API_BASE_URL` → `https://api.themoviedb.org/3`. FetchBridge still *rewrites* any plugin-supplied vault URL → `BASE_URL` (isolation bridge). Vault reachable only if a deployer explicitly configures it. |
| `thearcreactorguy.github.io/Euthopiar-Catalogs` | **E** | `TmdbBridge.configureStaticCatalog` ← `TavroApp.kt:42` (`STATIC_CATALOG_BASE_URL`) | Static home-catalog CDN (generated JSON, 6-hourly) | **REMOVED AS DEFAULT.** Default now `""` → static catalog disabled → live-TMDB path (feature preserved; activates when a TAVRO-owned mirror URL is configured). Graceful-empty already proven by `OnboardingViewModelTest`. |
| `euthopiar-gifts.sehgalvansh716.workers.dev` | **E** | `GIFT_WORKER_BASE_URL` buildConfig default — **no Kotlin consumer found**; also declared as verified app-link host `AndroidManifest.xml:126` and generic `workers.dev` link parsing `MainActivity.kt:367-369` | Gift web deep-links + (originally) gift worker API | **DEFAULT EMPTIED** (field unused at runtime). Manifest app-link kept as **L** — legacy gift links still open the app; TAVRO code never calls this host. Gift redemption itself runs through Supabase (§2.4). |
| `raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json` | **E** | `PluginModels.kt:43` `OFFICIAL_TAVRO_REPO_URL` ← `PluginRepositoryService.getDefaultRepository()`; `PluginManagerViewModel.kt:203` (auto-add official repo); plugin files resolved relative to manifest URL (`PluginRepositoryService.kt:129-136`) | Official scraper/plugin repository (manifest + `providers/*.js`) | **DEPENDENT — replacement prepared.** TAVRO-owned mirror creation is an owner action (integration token cannot create repos); exact steps + follow-up URL change in `BACKEND_MIGRATION_PLAN.md` §P1. |
| `raw.githubusercontent.com/TheARCreactorGUY/Euthopiar/...` gift artwork | **E** (data-level) | Referenced from Supabase `cosmetic_catalog_items.art_url` rows (DB content, not code); host allowed by `CosmeticSanitizer.kt:11-19` | Cosmetic gift artwork | Data lives in the *deployer's* Supabase project. When TAVRO provisions its own Supabase (§2.4), art URLs should be re-hosted TAVRO-side; sanitizer already allows `raw.githubusercontent.com` (any owner), `tavro.github.io`, `*.supabase.co`, `*.workers.dev`. |
| `thearcreactorguy.github.io` (bare) | **E** | `CosmeticSanitizer` allowlist (**L** validation), `DohDns.kt:373` TTL table (inert), previously DNS prefetch (removed in `3c0cd19`) | — | No outbound connection by default; prefetch removed. |
| `buymeacoffee.com/TheARCreactorGUY` | **E (attribution)** | `DonationConfig.kt:7` | Original author's donation page | **KEPT — required attribution** (`NOTICE.md`). Not a backend dependency (user-opens a browser link). |
| CHANGELOG screenshot URLs (`raw.githubusercontent.com/TheARCreactorGUY/Euthopiar/main/screenshots/...`) | **E (docs)** | `CHANGELOG.md` only | Historical release notes images | Documentation only; no runtime effect. |

### 2.2 Deployer-provided credentials (D) — empty defaults, nothing in repo

All defined in `core/build.gradle.kts` from git-ignored `local.properties`:

`SUBDL_API_KEY` · `TRAKT_CLIENT_ID` · `TRAKT_CLIENT_SECRET` · `SIMKL_CLIENT_ID` · `TMDB_API_KEY` · `TMDB_API_BASE_URL` *(new — official default)* · `FREEKZ_KEY_TOKEN` · `SUPABASE_URL` · `SUPABASE_ANON_KEY` · `GOOGLE_WEB_CLIENT_ID` · `GIFT_RECEIPT_PUBLIC_KEY` · `GIFT_WORKER_BASE_URL` *(now empty default)* · `STATIC_CATALOG_BASE_URL` *(now empty default)*.

Consumers: `TraktClient.kt:642-643`, `SimklClient.kt:284`, `TmdbBridge.kt:49`, `SubDlClient.kt:86`, `HostFunctions.kt:57-58` (JS plugin key injection), `SupabaseAuthClient.kt:20-21`, `SupabaseRestClient.kt:25-26`, `SupabaseSyncManager.kt:226-227,294`, `GiftManager.kt:91`. **No original-owner value defaults anywhere.**

### 2.3 Official third-party services (O) — retained unchanged

| Service | Endpoint(s) | Call site(s) | Auth |
|---|---|---|---|
| TMDB (metadata + images) | `api.themoviedb.org/3`, `image.tmdb.org` | `TmdbBridge`, `MediaSyncManager`, `FetchBridge` | `api_key` = deployer key (D) |
| Trakt | `api.trakt.tv` (+ OAuth `oauth/authorize`, `oauth/token`, device flow) | `TraktClient.kt` | OAuth PKCE, client id/secret (D) |
| Simkl | `api.simkl.com`, `simkl.com/oauth2/authorize` | `SimklClient.kt` | OAuth PKCE, client id (D) |
| AniList | `graphql.anilist.co` | anime metadata paths | public API |
| Jikan (MAL) | `api.jikan.moe` | anime metadata fallback | none |
| AniSkip | `api.aniskip.com` | intro skip | none |
| AniZip | `api.ani.zip` | episode counts | none |
| SubDL | `api.subdl.com` | `SubDlClient.kt` | api key (D) |
| Real-Debrid | `api.real-debrid.com`, `debrid.download.real-debrid.com` | `RealDebridClient.kt` | user API key (user-provided at runtime) |
| AllDebrid | `api.alldebrid.com/v4` | `AllDebridAndTorBoxClients.kt:20` | user apikey (runtime) — `agent` param now `tavro` (was `Euthopiar`) |
| TorBox | `api.torbox.app` | `AllDebridAndTorBoxClients.kt` | user token (runtime) |
| Gofile | `api.gofile.io` | `JsBindings`/host API | none/user |
| GitHub (updates) | `api.github.com/repos/sascio/TAVRO/releases*`, `github.com/sascio/TAVRO` | `AppUpdateManager.kt:33-40` | none (public) |
| Stremio-ecosystem catalogs | `catalog.nuvio.tv`, `v3-cinemeta.strem.io`, `opensubtitles-v3.strem.io`, `torrentio.strem.fun`, `opensubtitles.strem.fun` | `AddonRepository.kt:222-223`, addon defaults | public manifests |
| YouTube | `www.youtube.com`, `youtu.be` | trailer/meta URL builders | none |
| DoH resolvers | `1.1.1.1`, `1.0.0.1`, `8.8.8.8` | `DohDns.kt:199-217` | none |
| Metahub artwork | `images.metahub.space` | logo fallback in `TmdbBridge` | none |
| Public BitTorrent trackers | `tracker.opentrackr.org`, `tracker.nanoha.org`, … | P2P engine | none |
| Streaming/file hosts (extractors) | `vidstuck.cc`, `pixeldrain.com`, `filemoon.sx`, `streamtape.com`, `freekz.to`, `hubcloud.club`, … | extractor classes — *content* hosts, not app backends | none |
| Google sign-in infrastructure | `accounts.google.com` (via Play Services / Credential Manager SDK) | `SupabaseSyncManager.kt:391-530` | id_token → Supabase (D) |
| Google Cloud storage (content URLs) | `storage.googleapis.com`, `*.googleusercontent.com` | URL-classification heuristics (`DownloadEngine.kt:1020`, `SequentialStreamManager.kt:92`, `PlayerPlaybackNetworking.kt:128`) — these *recognize* Google-hosted media links, they are not TAVRO backends | — |

**Not present:** Firebase, Appwrite, analytics/telemetry, crash reporters, FCM/push, dynamic links, remote config, feature-flag services, webhooks, certificate pinning, custom domains, IP-literal backends (only loopback/LAN for TV companion + tests).

### 2.4 Cloud sync & storage (Supabase) — deployer-owned by design

Endpoint root = `BuildConfig.SUPABASE_URL` (empty default; **no `.supabase.co` hostname hardcoded in main source** — only `.supabase.co` appears as a sanitizer allowlist suffix).

Full API surface consumed (traced):

| Group | Paths | Call sites |
|---|---|---|
| Auth | `auth/v1/token?grant_type=id_token`, `auth/v1/token?grant_type=refresh_token`, `auth/v1/logout` | `SupabaseAuthClient.kt` |
| Sync data | `rest/v1/profiles`, `watchlist`, `playback_history`, `user_playlists`, `user_settings`, `user_addons`, `user_accounts` | `SupabaseRestClient.kt`, `SupabaseSyncManager.kt` |
| Gifts | `rest/v1/cosmetic_catalog_items`, `rest/v1/rpc/rpc_list_bmac_supporters`, `functions/v1/mint-gift-receipt`, generic `rest/v1/rpc/*` | `SupabaseGiftClient.kt:71,164,188,215,243` |

**Ownership conclusion:** TAVRO *code* is independent (no tenant baked in), but cloud sync/gifts are **inert until the owner provisions a TAVRO Supabase project** and fills `local.properties`. The original project's Supabase tenant (if any) is not referenced anywhere in this repository. Full provisioning steps: `BACKEND_MIGRATION_PLAN.md` §S1 (schema/functions inventory included).

### 2.5 Local-network / device-to-device (no internet dependency)

- TV companion: mDNS `_tavro._tcp.` + legacy `_euthopiar._tcp.`, UDP magics, `tavro-tv`/`euthopiar-tv` schemes (`TvCompanionProtocol.kt`) — LAN only, dual-stack for interop with legacy TV app. **L** by design.
- Loopback OAuth/localhost intent filters (`AndroidManifest.xml:96-100`) — local callback receivers.
- DLNA/SSDP `192.168.x.x` literals — LAN discovery, test fixtures.

### 2.6 Deep links / app links (declared hosts)

| Host/scheme | Class | Notes |
|---|---|---|
| `tavro://…`, `Tavro://…` (auth/simkl, auth/trakt, gift, pair) | **T** | primary |
| `euthopiar://…`, `Euthopiar://…`, `euthopiar-tv://` | **L** | legacy inbound compat (opens TAVRO); TAVRO never initiates these |
| `https://euthopiar-gifts.sehgalvansh716.workers.dev/gift*` | **L** | autoVerify app-link so legacy gift URLs open the app; no outbound call |
| `http://localhost`, `http://127.0.0.1` | O | local callbacks |
| `https://sascio.github.io/TAVRO/auth/trakt/` | **T (needs Pages)** | Trakt redirect target — see §5 blocker B1 |

---

## 3. Runtime execution traces (selected)

**Google login (complete):**
`GiftBoxScreen.startGoogleSignIn()` / sync settings → `SupabaseSyncManager.signInWithGoogle(activity)` → guard `GOOGLE_WEB_CLIENT_ID.isBlank()` → fail `("Google Web Client ID is not configured.")` *(independence: no fallback to any baked-in id)* → Play Services availability check → `CredentialManager.getCredential(GoogleIdTokenCredential option)` with `serverClientId` → fallback legacy `GoogleSignIn.requestIdToken(serverClientId)` → `authClient.signInWithGoogleIdToken(idToken, nonce)` → `POST {SUPABASE_URL}/auth/v1/token?grant_type=id_token` → session cached in `SupabaseSyncManager` + DataStore. **Endpoints: Google (O) + deployer Supabase (D). Zero E hops.**

**TMDB metadata (after fix):**
Home/search/enrichment → `TmdbBridge` (`BASE_URL` = official) `appendApiKey(DEFAULT_API_KEY)` → `api.themoviedb.org`. Plugins' `fetch()` → `FetchBridge.performNativeFetch` → vault/official input normalized to `BASE_URL` + key injection (`FetchBridge.kt:63-96`). Static catalog consulted only when `STATIC_CATALOG_BASE_URL` non-empty. **Zero E hops by default.**

**Trakt connect:**
Settings → `TraktClient.getAuthorizationUrl()` → `https://trakt.tv/oauth/authorize?…redirect_uri=https%3A%2F%2Fsascio.github.io%2FTAVRO%2Fauth%2Ftrakt%2F` (PKCE) → browser → **GitHub Pages bounce page** (`auth/trakt/index.html`, in repo) → custom scheme back to app → `POST api.trakt.tv/oauth/token`. Tokens in app-private DataStore (`PreferencesRepository.kt:127-143`). **Depends on B1 (Pages) + D (client id).**

**Gift redemption:**
Deep link (`tavro://gift` / legacy hosts) → `MainActivity.kt:363-388` → `GiftManager.redeemCodeOrStash(supabaseGiftClient,…)` → `POST {SUPABASE_URL}/functions/v1/mint-gift-receipt` + `rest/v1/rpc/*` → receipt verified locally by ES-256 (`Es256ReceiptVerifier`, public key from `GIFT_RECEIPT_PUBLIC_KEY`). **Depends on D only.**

**App update:**
`AppUpdateManager` → `api.github.com/repos/sascio/TAVRO/releases/latest` (**T**) → asset `.apk` → download to `TAVRO-${version}.apk`. Release `v1.0.0` exists with APK (evidence in `BACKEND_VERIFICATION_EVIDENCE.md`).

---

## 4. What was fixed in this audit pass (`3c0cd19`)

1. `TMDB_API_BASE_URL` BuildConfig (default official) + `TmdbBridge.BASE_URL` no longer `const` vault — **vault severed as default**.
2. `STATIC_CATALOG_BASE_URL` default `""` — **original github.io CDN severed as default**.
3. `GIFT_WORKER_BASE_URL` default `""` — **original workers.dev host severed as default**.
4. Startup DNS prefetch derived from configured endpoints — **no startup DNS contact with original-owner domains**.
5. AllDebrid `agent=Euthopiar` → `agent=tavro` — TAVRO identifies itself to the third-party API.
6. `TmdbQuotaOptimizationTest` pins the mocked vault host per-suite (test isolation; production default untouched elsewhere).

Nothing was removed, and no official third-party endpoint was altered.

## 5. Residual original-owner touchpoints (all documented, none silent)

| ID | Touchpoint | Why it remains | Path to zero |
|---|---|---|---|
| R1 | Official plugin repo URL (code default) | Mirror repo cannot be created with this integration's token | `BACKEND_MIGRATION_PLAN.md` §P1 (owner runs 3 commands +1 follow-up PR) |
| R2 | Trakt bounce page hosting (Pages disabled) | Pages enablement returned HTTP 403 for this token | §T1 (owner enables Pages) |
| R3 | Legacy deep-link schemes + gift app-link host | Backward compatibility for existing links — declared, never called | Permanent by design (L) |
| R4 | Donation link + attribution names + CHANGELOG images | Required license/attribution preservation | Permanent by design |
| R5 | Cosmetic art URLs inside Supabase rows (data) | DB content owned by whoever runs the Supabase tenant | §S1 (TAVRO tenant + re-hosted art) |
| R6 | Test fixtures (`euthopiar-vault`, upstream catalog URL) | Mocked offline test data, no network | Optional cleanup; not a runtime dependency |
