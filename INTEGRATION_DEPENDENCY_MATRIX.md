# TAVRO — Integration Dependency Matrix

One row per integration present in the source. **Independence** column reflects status *after* the fixes in `3c0cd19`. Legend: ✅ independent · ⏳ independent-once-owner-acts · ❌ depends on original-owner infra (none remaining as *default* after `3c0cd19`).

| # | Integration | API endpoints | Auth mechanism | Credential owner | Token/credential storage | Runtime flow (call sites) | Independence |
|---|---|---|---|---|---|---|---|
| 1 | **TMDB** | `api.themoviedb.org/3`, `image.tmdb.org` | `api_key` query param | TAVRO/deployer (`TMDB_API_KEY`) | BuildConfig | `TmdbBridge` (home/search/enrichment/logos), `MediaSyncManager.kt:292`, `FetchBridge` key injection | ✅ official API default (`3c0cd19`) |
| 2 | **Trakt** | `api.trakt.tv`, `trakt.tv/oauth/*` | OAuth2 + PKCE (S256); optional client secret | TAVRO/deployer | DataStore (`trakt_*`) | `TraktClient` ← `MediaSyncManager` scrobble/sync; browser redirect via `sascio.github.io/TAVRO/auth/trakt/` | ⏳ needs client registration (§T2) + Pages (§T1) |
| 3 | **Simkl** | `api.simkl.com`, `simkl.com/oauth2/authorize` | OAuth2 + PKCE | TAVRO/deployer | DataStore (`simkl_*`) | `SimklClient` ← `MediaSyncManager`; custom-scheme callback `Tavro://auth/simkl` | ⏳ needs client registration (§T3) |
| 4 | **Supabase** (sync/accounts/gifts) | `{SUPABASE_URL}/auth/v1`, `/rest/v1/*`, `/functions/v1/mint-gift-receipt` | Google id_token exchange; anon key; user session JWT | TAVRO/deployer (project) | DataStore session | `SupabaseAuthClient`, `SupabaseRestClient`, `SupabaseSyncManager`, `SupabaseGiftClient` | ⏳ needs project provisioning (§S1) |
| 5 | **Google Sign-In** | Play Services / Credential Manager → Supabase token endpoint | ID token (web client + package/SHA-1 binding) | TAVRO/deployer (Google Cloud OAuth client) | never stored (exchanged immediately) | `SupabaseSyncManager.acquireGoogleIdToken` | ⏳ needs GCP OAuth client (§G1) |
| 6 | **AniList** | `graphql.anilist.co` | none (public) | — | — | anime metadata paths in `TmdbBridge`/extractors | ✅ |
| 7 | **Jikan (MyAnimeList)** | `api.jikan.moe` | none | — | — | anime metadata fallback | ✅ |
| 8 | **AniSkip** | `api.aniskip.com` | none | — | — | `AniSkipClient` intro-skip | ✅ |
| 9 | **AniZip** | `api.ani.zip` | none | — | — | episode-count fallback (`TmdbBridge.kt:1581`) | ✅ |
| 10 | **SubDL** | `api.subdl.com` | api key header/query | TAVRO/deployer (`SUBDL_API_KEY`) | BuildConfig | `SubDlClient` | ✅ (feature-off without key) |
| 11 | **Real-Debrid** | `api.real-debrid.com` | user apikey | end user (runtime input) | app prefs | `RealDebridClient` | ✅ |
| 12 | **AllDebrid** | `api.alldebrid.com/v4` | `agent`+`apikey` query | end user (runtime) | app prefs | `AllDebridAndTorBoxClients.kt:20` (`agent=tavro` after `3c0cd19`) | ✅ |
| 13 | **TorBox** | `api.torbox.app` | bearer token | end user (runtime) | app prefs | `AllDebridAndTorBoxClients` | ✅ |
| 14 | **Gofile** | `api.gofile.io` | none/token | end user/none | — | host API (`JsBindings`) | ✅ |
| 15 | **GitHub Releases (updater)** | `api.github.com/repos/sascio/TAVRO/releases*` | none (public) | **TAVRO repo** | — | `AppUpdateManager` (§AppUpdateConfig) | ✅ T-owned |
| 16 | **Official plugin repository** | `raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json` + relative `providers/*.js` | none (public raw) | **Original owner** | plugin code cached locally by `JsPluginStorage` | `PluginRepositoryService.getDefaultRepository` | ❌ → mirror plan §P1 |
| 17 | **Secondary plugin repo** | `raw.githubusercontent.com/yoruix/nuvio-providers/.../manifest.json` | none | third party (public) | local cache | `PluginRepositoryService.SECONDARY_REPO_URL` | ✅ third-party (not original owner) |
| 18 | **Static catalog CDN** | `STATIC_CATALOG_BASE_URL` (was `thearcreactorguy.github.io/Euthopiar-Catalogs`) | none | default now **disabled** | disk snapshot cache | `TmdbBridge.configureStaticCatalog` ← `TavroApp.kt:42` | ✅ default-off (`3c0cd19`); enable with TAVRO mirror (§C1) |
| 19 | **TMDB vault proxy** (legacy) | `euthopiar-vault.sehgalvansh716.workers.dev/3` | none (proxy holds owner's key) | original owner | — | **no default call path**; `FetchBridge` rewrites such URLs → official base; `isVaultUrl` guards only | ✅ severed (`3c0cd19`); explicit deployer override possible |
| 20 | **Gift worker** (legacy) | `euthopiar-gifts.sehgalvansh716.workers.dev` | none | original owner | — | **no Kotlin consumer**; manifest app-link only (legacy links open app) | ✅ severed (`3c0cd19`) — L-surface |
| 21 | **Stremio-ecosystem addons** | `catalog.nuvio.tv`, `v3-cinemeta.strem.io`, `opensubtitles-v3.strem.io`, `torrentio.strem.fun` | none (public manifests) | third parties | addon state in prefs | `AddonRepository.kt:222-223` | ✅ third-party public |
| 22 | **YouTube** (trailers) | `www.youtube.com`, `youtu.be` | none | Google (O) | — | URL builders in addon meta parsers | ✅ |
| 23 | **DoH DNS** | `1.1.1.1`, `1.0.0.1`, `8.8.8.8` | none | public resolvers | local cache | `DohDns.kt` | ✅ |
| 24 | **Metahub artwork** | `images.metahub.space` | none | third party | logo cache | `TmdbBridge` logo fallback | ✅ |
| 25 | **P2P trackers** | `tracker.opentrackr.org` et al. | none | public trackers | — | `p2p` engine | ✅ |
| 26 | **Donation (BMC)** | `buymeacoffee.com/TheARCreactorGUY` | none (browser link) | original author | — | `DonationConfig.kt:7` | ✅ attribution (kept by license/NOTICE) |
| 27 | **TV companion (LAN)** | mDNS `_tavro._tcp.` (+legacy `_euthopiar._tcp.`), UDP, `tavro-tv://pair` | local PIN pairing | n/a (LAN) | prefs | `TvCompanionManager/Protocol` | ✅ no internet dependency |
| 28 | **Firebase / Analytics / Crash / Push / Remote-config / Pinning** | — | — | — | — | **not present in source** (verified by dependency grep) | ✅ N/A |

### Notable non-integrations (explicitly verified absent)

- **MDBList** — no references in source.
- **WeTrakr** — no references in source.
- **Firebase Authentication / any Firebase** — no Gradle dependency, no google-services plugin.
- **Appwrite** — absent.
- **Analytics/telemetry** — absent (the only `google-analytics` string is an *ad-block regex* in `HeadlessWebResolver.kt:40`).
- **Crash reporters** (Sentry/ACRA/Bugsnag) — absent.
- **Push notifications / FCM / dynamic links** — absent.
- **Certificate pinning** — absent (no `CertificatePinner`, no network-security pin sets).
- **Webhooks / feature flags / remote config services** — absent.
