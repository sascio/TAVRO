# TAVRO — OAuth & Credential Inventory

**Rules observed:** no secret values appear in this document or anywhere in the repository. Only presence, ownership, configuration location, and non-secret identifiers are recorded. All secrets are supplied at build time via git-ignored `local.properties` (see `core/build.gradle.kts`) or entered by the end user at runtime.

---

## 1. Google (Sign-In → Supabase)

| Field | Value |
|---|---|
| Integration | Google Sign-In used **exclusively to obtain an ID token for Supabase Auth** (cloud sync + gift box sign-in) |
| Library/SDK | `androidx.credentials` + `com.google.android.libraries.identity.googleid` (Credential Manager, primary), legacy `com.google.android.gms:play-services-auth` `GoogleSignIn` fallback (`app/build.gradle.kts:142`, `SupabaseSyncManager.kt:466,508`) |
| Web OAuth client ID | **Present in config surface, empty by default:** `BuildConfig.GOOGLE_WEB_CLIENT_ID` ← `local.properties GOOGLE_WEB_CLIENT_ID`. **No value committed.** |
| Android OAuth client ID | Not used as a separate ID — legacy path calls `requestIdToken(serverClientId)` with the *web* client ID (`SupabaseSyncManager.kt:508-511`), which requires the web client's "Authorized Android applications" entry (package + SHA-1) |
| Package / SHA binding | Package `com.tavro.app`; **two** fingerprints belong on the Google OAuth Android credential: (1) the **production** release SHA-1 — `026787B9883764FDA17A3FFC0D4F4D667C16864A` (verified by the release workflow, run `48631949434`; recorded in `RELEASE_SIGNING.md` §5) — **Google's console requires SHA-1**, while release-artifact pinning itself is done with the stronger SHA-256 (`TAVRO_RELEASE_CERT_SHA256`, see `RELEASE_SIGNING.md` §3), and (2) the **owner's local debug** SHA-1 for day-to-day debug builds. CI debug APKs are debug-signed with a **per-run ephemeral** key (three distinct SHA-1s observed) and cannot be registered (see `RELEASE_SIGNING.md` §6). |
| Redirect URI | None (id_token flow; no browser redirect) |
| Firebase Auth | **Not used** — no Firebase dependencies exist in any Gradle file |
| Google Cloud project | **None configured in code.** The ID token is validated by the *deployer's Supabase project* (Google provider settings there) |
| Endpoint(s) | Google Play Services / Credential Manager (SDK-managed) → `POST {SUPABASE_URL}/auth/v1/token?grant_type=id_token` |
| Token storage | Supabase session tokens in app-private DataStore via `SupabaseSyncManager` (no `local.properties`, no logs) |
| Credential owner | **TAVRO/deployer — required.** Empty default; sign-in fails fast with `Google Web Client ID is not configured.` (`SupabaseSyncManager.kt:295-297`) |
| Independence | **Independent when configured.** No Euthopiar-owned Google client ID exists anywhere in the source (verified: zero `apps.googleusercontent.com` literals) |
| Runtime status | **NOT VERIFIED** (requires owner's Google Cloud project + Supabase; no device in this environment) |

## 2. Trakt

| Field | Value |
|---|---|
| Integration | Scrobbling, watchlist/playback/history/list sync |
| Client ID | `BuildConfig.TRAKT_CLIENT_ID` ← `local.properties TRAKT_CLIENT_ID` — **empty default, not in repo.** Exposed to JS plugins as non-secret (`TraktClient.kt:642`) |
| Client secret | `BuildConfig.TRAKT_CLIENT_SECRET` ← `local.properties TRAKT_CLIENT_SECRET` — **empty default, not in repo** (PKCE flow; secret optional per Trakt app settings) |
| Credential owner | **TAVRO/deployer — required.** CI uses non-secret placeholder `ci-placeholder-client-id` |
| Authorization URL | `https://trakt.tv/oauth/authorize` (PKCE S256, `TraktClient.kt:523`) |
| Token endpoint | `https://api.trakt.tv/oauth/token` (`TraktClient.kt` exchange) + device flow `oauth/device/code`, `oauth/device/token` |
| Redirect URI | `https://sascio.github.io/TAVRO/auth/trakt/` (`TraktClient.kt:640`) — **TAVRO-owned URL.** Upstream used `https://thearcreactorguy.github.io/Euthopiar/auth/trakt/` — fully replaced |
| Bounce page | `auth/trakt/index.html` in this repo (TAVRO-branded; hands `?code=` back to the app via custom scheme) — **hosting requires GitHub Pages enablement (blocker B1)** |
| API base | `https://api.trakt.tv` (official) |
| Token storage | DataStore prefs `trakt_access_token` / `trakt_refresh_token` / `trakt_code_verifier` (`PreferencesRepository.kt:127-143`) — app-private storage |
| Runtime flow | Settings → `getAuthorizationUrl()` → browser → Pages bounce → `tavro://auth/trakt` (legacy `euthopiar://` accepted) → code+verifier → token exchange → sync workers |
| Independence | **Independent code; registration pending owner.** Redirect is TAVRO-owned; the OAuth *client registration* must list the TAVRO redirect (owner action §T2) |
| Runtime status | **NOT VERIFIED** (needs real client registration + Pages + device) |

## 3. Simkl

| Field | Value |
|---|---|
| Integration | Scrobbling + watchlist/history sync |
| Client ID | `BuildConfig.SIMKL_CLIENT_ID` ← `local.properties SIMKL_CLIENT_ID` — **empty default, not in repo** |
| Client secret | Not required (PKCE public client) |
| Credential owner | **TAVRO/deployer — required** |
| Authorization URL | `https://simkl.com/oauth2/authorize` (PKCE, `SimklClient.kt:233`) |
| Token endpoint | `https://api.simkl.com/oauth2/token` (`SimklClient.kt:258`) |
| Redirect URI | `Tavro://auth/simkl` (`SimklClient.kt:283`) — **TAVRO-owned scheme.** Upstream was `Euthopiar://auth/simkl`; legacy `Euthopiar://auth/simkl` intent-filter retained for inbound compat |
| API base | `https://api.simkl.com` (official) |
| Token storage | DataStore `simkl_access_token` / `simkl_code_verifier` (`PreferencesRepository.kt:132-143`) |
| Independence | **Independent code; registration pending owner** (§T3) |
| Runtime status | **NOT VERIFIED** (needs real client registration + device) |

## 4. TMDB

| Field | Value |
|---|---|
| Integration | Metadata, images, discovery, logos, external IDs |
| API key | `BuildConfig.TMDB_API_KEY` ← `local.properties TMDB_API_KEY` — **empty default, not in repo.** Injected into URLs (`TmdbBridge.appendApiKey`) and exposed to JS plugins (`HostFunctions.kt:57`) |
| Credential owner | **TAVRO/deployer — now REQUIRED** (free registration at themoviedb.org) |
| API base URL | `BuildConfig.TMDB_API_BASE_URL` — **default `https://api.themoviedb.org/3` (official, set in `3c0cd19`)** |
| Former base URL | `https://euthopiar-vault.sehgalvansh716.workers.dev/3` — the original owner's Cloudflare proxy holding *their* TMDB key. **Removed as default.** Still recognized by `FetchBridge`/`isVaultUrl` only to rewrite plugin-supplied vault URLs to the official base |
| Token storage | Build-time config (non-secret key; TMDB keys are identifiers, still kept out of the repo) |
| Independence | **Independent (official API)** after `3c0cd19` |
| Runtime status | Build-verified (CI); live API calls **NOT VERIFIED** here (no key + no egress to themoviedb.org from this environment) |

## 5. Supabase (cloud sync, accounts, gifts)

| Field | Value |
|---|---|
| Integration | Google-id-token auth, watchlist/progress/playlists/settings/addon sync, gift entitlements, cosmetic catalog, BMC supporters wall |
| URL | `BuildConfig.SUPABASE_URL` ← `local.properties SUPABASE_URL` — **empty default, no tenant hostname in source** |
| Anon key | `BuildConfig.SUPABASE_ANON_KEY` — **empty default, not in repo** |
| Service-role key | **Never used client-side** (correct — would be a secret leak) |
| Credential owner | **TAVRO/deployer — required** (project creation §S1) |
| Endpoints | `{SUPABASE_URL}/auth/v1/token?grant_type=id_token|refresh_token`, `/auth/v1/logout`, `/rest/v1/*` tables & RPCs, `/functions/v1/mint-gift-receipt` (inventory in `BACKEND_INDEPENDENCE_AUDIT.md` §2.4) |
| Token storage | DataStore session + `supabase_*` keys; backup export strips `supabase_*` prefs (`ConfigurationBackupManager.kt:146-155`) |
| Gift receipt public key | `BuildConfig.GIFT_RECEIPT_PUBLIC_KEY` (SPKI base64, empty default) — verifies receipts minted by the deployer's `mint-gift-receipt` function; pairs with the TAVRO Supabase tenant |
| Independence | **Independent when configured**; no original-owner tenant referenced |
| Runtime status | **NOT VERIFIED** (project not provisioned) |

## 6. Other API credentials

| Integration | Credential | Source | Owner | Notes |
|---|---|---|---|---|
| SubDL (subtitles) | `SUBDL_API_KEY` | `local.properties` (empty default) | deployer | Feature degrades gracefully without |
| Freekz | `FREEKZ_KEY_TOKEN` | `local.properties` (empty default) | deployer | Injected to JS plugins (`HostFunctions.kt:58`) |
| Real-Debrid / AllDebrid / TorBox / Gofile | user API keys/tokens | **entered by end user at runtime**, stored in app prefs | end user | AllDebrid `agent` param now `tavro` (was `Euthopiar`) |
| GitHub API (updates) | none (public reads) | — | TAVRO repo | `api.github.com/repos/sascio/TAVRO` |

## 7. Secrets-hygiene verification

- `grep` over all Gradle/Kotlin/XML/workflows: **no** `client_secret` literals, **no** `apps.googleusercontent.com` values, **no** `supabase.co` tenants, **no** bearer tokens, **no** `${{ secrets.* }}` references in workflows (CI uses inline non-secret placeholders only).
- `git log` + working tree: `local.properties` is git-ignored and absent from the repo.
- CI annotations and test output contain only placeholder values (`ci-placeholder-*`).
