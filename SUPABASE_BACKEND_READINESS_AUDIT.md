# TAVRO — Supabase & Backend Readiness Audit

**Date:** 2026-12-09 · **Repo:** `sascio/TAVRO` · **Branch:** `arena/262be263-tavro` (PR #22 open, untouched)
**Scope:** evidence-based, read-only audit + design. **No application source was modified, no database tables,
migrations, OAuth clients, or storage buckets were created, no PR was merged, no tags/releases were made,
no paid service is proposed, and no credential was requested or exposed.**

**Classification legend (per area):**

| # | Meaning |
|---|---|
| **1 — Already working** | Code exists, is wired, and has test/CI evidence (client side only where noted) |
| **2 — Partial** | Exists but with gaps that must be closed for production |
| **3 — Missing** | Nothing exists in the repo; net-new work required |
| **4 — Needs modification** | Exists but must change (security, semantics, or quota fitness) |

Every claim below is traced to an exact file path (and line where practical). Nothing is assumed from UI.

---

## A. Executive summary & readiness verdict

**Verdict: the Android client is production-grade and waiting for a server. The server does not exist yet —
and must be authored from this client contract.**

TAVRO already contains a complete, conflict-safe, offline-first Supabase **client**: Google sign-in with
session refresh, delta (watermark) sync with tombstones, per-domain sync toggles, restore-first sign-in
merge, gift redemption with signature verification, and Free-tier-aware throttling (5-minute pull
cooldown, dirty-only push, batch chunking). Unit tests pin the sync policy in CI
(`SupabaseSyncOptimizationTest`, `SupabaseAddonModelAndSerializationTest`, `TrackerSyncOverlapTest`,
`GiftCoreEngineTest`).

What is **missing entirely** is everything on the server side:

1. **No SQL exists anywhere in the repository** (no `supabase/` directory, no `*.sql` files, no migration
   files) — the schema, the 6+ RPCs, the RLS policies, the gift tables, and the `mint-gift-receipt`
   Edge Function must all be created. This report designs them (sections J–K).
2. **No RLS** — critical: the `anon` key ships inside the APK (`core/build.gradle.kts:56-57`) and is
   extractable. Without Row Level Security, anyone holding that key can read and write every user's rows.
   RLS is mandatory before the first real user signs in.
3. **Auth is Google-only** — email/password, verification, password reset, and account deletion do not
   exist client-side (they never existed upstream either; verified against the auth client's only three
   functions). Google sign-in needs a Google Cloud OAuth web client + Supabase provider wiring (owner
   console work).
4. **Free-tier operational traps**: built-in email sends **2 emails/hour and only to team members**
   (email/password verification cannot reach real users without free custom SMTP), and free projects
   **pause after ~1 week of low activity** (a few DB requests/day keeps them awake). Details + sources
   in section M.

**Readiness scorecard:**

| Area | Status | Notes |
|---|---|---|
| Supabase config/build wiring | **1** | `SUPABASE_URL`/`SUPABASE_ANON_KEY`/`GOOGLE_WEB_CLIENT_ID` via `credentialValue()`; inert while blank |
| Google sign-in (client) | **1** | 3-tier Credential Manager flow, nonce, restore-first; needs console setup (D) |
| Email/password auth | **3** | Never existed; net-new client + SMTP prerequisite |
| Password reset / e-mail verification flows | **3** | Net-new client code + dashboard config |
| Account deletion | **3** | No client, no RPC, no function |
| Session persistence & refresh | **1** | DataStore session + single-flight refresh (120 s margin) |
| Multi-device sessions | **1** | Supabase Auth handles it; per-device watermarks exist |
| Continue Watching / playback progress | **1** | Room `PlaybackHistoryEntity` → `playback_history` (cloud table **3** until created) |
| Watchlist | **1** | Room `WatchlistEntity` → `watchlist` (server **3**) |
| Collections / playlists | **1** | `user_playlists.json` + `user_playlists` cloud (server **3**) |
| Favorites (distinct concept) | **3** | Only watchlist status enum exists (`TO_BE_WATCHED/WATCHING/COMPLETED`) |
| Playback preferences (cloud) | **1** | `merge_user_settings` RPC contract pinned by client |
| Profiles (multi-profile + PIN + cosmetics) | **1** local / **2** cloud | Local SharedPreferences JSON; cloud `profiles` table designed in J |
| Trakt / Simkl two-way sync | **1** | Independent of Supabase; needs owner's own Trakt/Simkl app credentials |
| AniList | **1** | Public GraphQL only, no user auth involved |
| Cloud sync engine (client) | **1** | Debounced push, delta pull, LWW+dirty conflict rules, tombstones |
| Background sync (WorkManager) | **4** | App-lifecycle + in-playback timers only; design addition in L |
| Offline retry/backoff | **2** | Fail-soft keeps rows dirty (retried on next trigger); no connectivity-triggered retry |
| Conflict/tombstone/idempotency handling | **1** | `is_deleted` + `client_updated_at_ms` + `on_conflict` upserts |
| Last-sync status | **1** | `SyncStatus` StateFlow + `supabase_last_sync_timestamp` + per-domain watermarks |
| `user_devices` registry | **3** | Not needed for MVP (Auth sessions suffice); design in L |
| Server schema / RPCs / RLS | **3** | **Nothing exists** — designed in J/K |
| Gifts server (RPCs + Edge Function + catalog rows) | **3** | Client complete; server all net-new |
| Session token storage | **4** | Plaintext DataStore + `allowBackup=true` with no exclusions — see I |
| Storage buckets | **3 (optional)** | Not needed for MVP; only for cosmetic art re-hosting later |

---

## B. Audit method & evidence base

1. **Full client-contract extraction** from the four Supabase stack files:
   - `core/src/main/java/com/tavro/core/sync/supabase/SupabaseModels.kt` (all `@SerialName` columns)
   - `core/src/main/java/com/tavro/core/sync/supabase/SupabaseRestClient.kt` (every URL, `on_conflict`
     key, RPC name, payload shape, fallback behavior)
   - `core/src/main/java/com/tavro/core/sync/supabase/SupabaseAuthClient.kt` (auth endpoints)
   - `core/src/main/java/com/tavro/core/sync/supabase/SupabaseTokenAuthenticator.kt` (refresh semantics)
   - `app/src/main/java/com/tavro/data/sync/supabase/SupabaseSyncManager.kt` (orchestration, conflict
     policy, watermarks, sign-in flow) and `PlaybackSyncCoordinator.kt`
   - `core/src/main/java/com/tavro/core/gifts/SupabaseGiftClient.kt` (gift RPCs, catalog reads,
     Edge Function call)
2. **Local persistence inventory**: Room `AppDatabase` (v8), `PreferencesRepository` (Jetpack DataStore),
   `UserProfile.kt`/`ProfileManager`, `PlaylistRepository`, `LibraryRepository`,
   `ConfigurationBackupManager`, `GeminiKeyVault`.
3. **Test inventory**: all `app/src/test` + `core/src/test` files matching sync/auth/profile keywords;
   CI evidence from the v1.9.2 mission (975 tests green, runs `50646854499` / `50648286720`).
4. **Cross-check against prior mission documents** in the repo root (`BACKEND_INDEPENDENCE_AUDIT.md`
   §2.4, `BACKEND_MIGRATION_PLAN.md` §S1, `FIRST_PARTY_SETUP.md`, `OAUTH_CREDENTIAL_INVENTORY.md`,
   `INTEGRATION_READINESS_REPORT.md` A2, `BACKEND_BLOCKERS.md` B4/B5). Claims above were re-verified
   against source, not copied.
5. **Official web sources** (fetched this session): Supabase pricing page, Supabase Auth passwords doc,
   Supabase Google sign-in doc, plus Supabase docs search results for billing/rate-limits/SMTP — linked
   where used (section M/N).
6. **Integrity**: worktree verified byte-identical to origin tip `7b7ec40` (732/732 files) before this
   audit; local index intentionally left at base per standing rule (no reset performed).

**Explicit non-goals honored:** no fabricated functionality (every "working" row above has a code path
+ test), no UI-trust (e.g., the settings screen's cloud card exists, but auth was verified by reading
`SupabaseAuthClient`, not the screen), no secrets requested.

---

## C. Configuration & credential inventory

All build-time configuration flows through `credentialValue()` in `core/build.gradle.kts:31-34`
(**env var → `local.properties` → default `""`**), so an unconfigured build is safe and inert.

| Key | Where defined | Consumed by | Status |
|---|---|---|---|
| `SUPABASE_URL` | `core/build.gradle.kts:56` | Auth/REST/Gift clients | default `""` → feature disabled; **owner pastes project URL** |
| `SUPABASE_ANON_KEY` | `core/build.gradle.kts:57` | `apikey` header on every request | default `""`; **public by design** (ships in APK) |
| `GOOGLE_WEB_CLIENT_ID` | `core/build.gradle.kts:58` | `SupabaseSyncManager.signInWithGoogle` | fail-fast if blank (`SupabaseSyncManager.kt:296-298`) |
| `GIFT_RECEIPT_PUBLIC_KEY` | `core/build.gradle.kts` | `GiftManager.kt:94` → ES-256 receipt verifier | public verify key (SPKI base64), default `""` |
| Service-role / secret keys | — | — | **None anywhere in app code** (verified by grep: no `service_role`, no secret literals) ✓ |

- `local.properties` is git-ignored (`.gitignore:3,15`) and **currently absent** in the workspace —
  keys have not been provisioned yet (expected; this audit did not create it).
- No `supabase.co` tenant, no `apps.googleusercontent.com` value, no bearer token exists in source
  (consistent with `OAUTH_CREDENTIAL_INVENTORY.md` §6).
- CI (`release-assemble.yml`) needs `TAVRO_*` signing secrets only — unrelated to Supabase.

**Conclusion:** credential *handling* design is correct (empty defaults, env injection, no secrets in
repo). What's missing is the owner filling three values (URL, anon key, Google web client id) — a
manual step (section O checklist).

---

## D. Authentication — current state vs. required

### D.1 What exists (classification: Google path **1**, email path **3**)

`core/.../supabase/SupabaseAuthClient.kt` has exactly **three** functions (re-verified this session):

| Function | Endpoint | Line |
|---|---|---|
| `signInWithGoogleIdToken(idToken, nonce)` | `POST {url}/auth/v1/token?grant_type=id_token` (`apikey` header) | :31 |
| `refreshSession(refreshToken)` | `POST {url}/auth/v1/token?grant_type=refresh_token` | :61 |
| `signOut(accessToken)` | `POST {url}/auth/v1/logout` | :87 |

- **No** `signup`, **no** email/password, **no** password recovery, **no** user update/delete — grep
  over the whole Supabase stack returns zero hits. This matches upstream Euthopiar exactly (prior audit
  fetched upstream `SupabaseAuthClient.kt`: same three functions), so Google-only is the original
  design, not a dropped feature.
- `mapToSession` (:113-133) extracts `user.id`, `email`, `full_name`/`name`, `avatar_url`/`picture`
  from user metadata and computes `expiresAtMs` client-side; it also tracks **server clock skew** from
  the `Date` header (:137-144) — used for gift expiry math.

**Sign-in orchestration** — `SupabaseSyncManager.signInWithGoogle(activity)` (:292-377):

- Requires `GOOGLE_WEB_CLIENT_ID`; checks Google Play Services availability with a user-facing error.
- **3-tier token acquisition** (:395-420): explicit "Sign in with Google" bottom sheet
  (`GetSignInWithGoogleOption`) → One-Tap (`GetGoogleIdOption`) → legacy `GoogleSignIn` intent
  fallback (Samsung Pass / older devices). SHA-256 nonce handling throughout.
- **Restore-First, Push-Second** (:341-373): on fresh sign-in it resets all four watermarks
  (`setSupabasePlaybackWatermark(null)` etc., :344-347), clears hash caches, upserts `user_accounts`,
  then `triggerSafeMergeAndSync()` — which marks all pre-existing local rows dirty with a
  `now − 60 s` fallback timestamp (:592-617) so guest data merges instead of being overwritten, but
  **only when the same/guest user** (`isSameOrGuestUser`, :365-368): signing into a *different* cloud
  account does not merge another person's local device data.
- Session lands in DataStore (`PreferencesRepository.setSupabaseSession`, :1678-1703) and is exposed
  as `sessionFlow` (StateFlow) for the UI.

**Session refresh** — `SupabaseTokenAuthenticator.kt` (110 lines, read in full):

- Single-flight refresh under a `Mutex`; 120-second expiry margin; rotated refresh token persisted
  before return; HTTP 400/401/403 + `invalid_grant` treated as **permanent rejection** →
  `onSessionExpired` (clears session, gift cache, strips locked cosmetics); retry cap = 2 — no
  infinite loops. This is production-solid.

**UI entries** (verified to call the real functions, not stubs): Settings →
`GoogleCloudAccountCard.kt` (sign-in button :222, signed-in card with email + relative last-sync
:289-330, per-domain sync toggle rows `SyncPreferenceRow` :643, disconnect dialog →
`syncManager.signOut()` :631 with the promise "local watch history, watchlist, and playlists remain
on this device" — accurate, `signOut()` (:559-581) only clears session/gifts/cosmetics, never Room);
Onboarding → `OnboardingScreen.kt:497`; Gift Box / Supporters Wall / Tier picker.

**Sign-out** clears: session generation++, pending sync jobs, DataStore session, `GiftManager`
`clearForSignOut()`, cosmetics strip, then server logout (tolerates 401/404) — good hygiene.

### D.2 What is required (design, not implemented)

| Capability | Status | Design |
|---|---|---|
| Google OAuth (Supabase side) | console-only | Enable provider, paste web Client ID+secret (section N step 3) |
| Email + password | **3** | Client: add `signUp` / `signInWithPassword` / `resetPasswordForEmail` to `SupabaseAuthClient` (raw OkHttp, same pattern: `POST /auth/v1/signup`, `/auth/v1/token?grant_type=password`, `/auth/v1/recover`); dashboard: Email provider already on by default; **requires custom SMTP for real users** (M.4) |
| Email verification | **3** | Hosted projects require confirm-by-default; verification link must land on a configured Redirect URL; client must handle `email_not_confirmed` |
| Login/logout/reset UI | **3** | Google-only UI exists; email forms are net-new screens |
| Google OAuth (Google side) | console-only | Web application client: Authorized JS origins `https://<ref>.supabase.co`, redirect URI `https://<ref>.supabase.co/auth/v1/callback` (matches official doc), plus "Authorized Android applications" = `com.tavro.app` + debug **and** release SHA-1 for the legacy/credential path |
| Session persistence/refresh | **1** | As-is |
| Account deletion | **3** | Client method + server: only a **service-role** path can delete `auth.users`; design = Edge Function `delete-account` (or dashboard manual delete for MVP) that (a) verifies the caller's JWT, (b) deletes `auth.users` row (cascades to all tables via FK `on delete cascade`), (c) returns success. Service key stays in function secrets — never in the app |
| Multi-device | **1** | Each device holds its own refresh token (Supabase allows multiple sessions); watermarks are per-device DataStore; restore-first merge covers new devices; no `user_devices` table needed for MVP |

**Recommendation:** ship **Google-first** (zero SMTP dependency, zero email deliverability risk),
add email/password only after a free custom SMTP is chosen (owner approval; still $0).

---

## E. Local data layer (persistence inventory)

| Data | Store | Key types / PK | Sync flags | Evidence |
|---|---|---|---|---|
| Continue Watching / history | Room `playback_history` | id = `provider::mediaId[::sN_eM]::profileId` (`PlaybackHistoryEntity.buildId`) | `isDirty`, `isDeleted`, `clientUpdatedAtMs` | `AppDatabase` v8; `LibraryRepository.getContinueWatching()` :60 |
| Watchlist | Room `watchlist` | (mediaId, profileId) | same three flags; status enum `TO_BE_WATCHED/WATCHING/COMPLETED` | `WatchlistEntity.kt:16-28` |
| Playlists (= collections) | `filesDir/user_playlists.json` via `AtomicJsonStore` | `playlistId`; `isDeleted` tombstone in model | `syncToRemote` flag + `mergeRemotePlaylists(CloudPlaylist)` | `PlaylistRepository.kt:71-77,396` |
| Profiles | SharedPreferences JSON (`KEY_PROFILES`, `KEY_ACTIVE_ID`) | profile id (`default_user` normalized from legacy `primary_profile`) | pushed dirty via `buildLocalCloudProfiles`; PIN hash/salt + cosmetics in model | `UserProfile.kt:243-286` |
| App preferences | Jetpack DataStore `tavro_settings` | ~hundreds of keys | settings domain pushes via `merge_user_settings` | `PreferencesRepository.kt:18` |
| Supabase session | DataStore `supabase_access_token`/`supabase_refresh_token`/… | — | **plaintext** (see I) | `PreferencesRepository.kt:199-224,1678-1703` |
| Sync state | DataStore | `supabase_last_sync_timestamp`, `supabase_last_pull_timestamp`, 4× `supabase_*_watermark`, 4× `supabase_hash_*`, per-domain `supabase_sync_*` toggles, `supabase_cloud_sync_enabled`, `supabase_last_synced_user_id`, `supabase_pending_deleted_addon_urls` | — | `PreferencesRepository.kt:207-224` |
| Trakt/Simkl tokens | DataStore | `trakt_access_token` etc. + `trakt_last_sync_timestamp`, `simkl_last_sync_timestamp` | independent engines | `PreferencesRepository.kt:148-156` |
| Gemini API key | **EncryptedSharedPreferences** (`GeminiKeyVault`) | — | only encrypted-prefs user in the app | `data/recommender/GeminiKeyVault.kt` |
| Local backup/restore | JSON export | profiles, watchlist, playbackHistory, prefs | **strips `supabase_*` keys** (`isSensitiveKey`) | `ConfigurationBackupManager.kt:146-155,280-285` |
| Android Auto Backup | `allowBackup="true"` with **empty** `backup_rules.xml` / `data_extraction_rules.xml` | — | **no exclusions → tokens ride into cloud backup** (see I) | `AndroidManifest.xml:39-41`, `res/xml/*` |

**Notes:**
- Room schema is already cloud-shaped: dirty/tombstone/timestamp columns exist on both sync entities;
  `TopTenEntity` and `DownloadAuthContextEntity` are deliberately **local-only** (not in the cloud
  contract — correct).
- No WorkManager dependency exists anywhere (grep verified). Background guarantees today =
  `MainActivity.onStop → flushPendingChangesAsync()` (`MainActivity.kt:269`), a start-of-session
  `syncAll()` (:260-265), write-path `scheduleSync()` calls from `LibraryRepository`/`PlaylistRepository`
  /`PreferencesRepository`/`UserProfile`, and `PlaybackSyncCoordinator` timers (section L).
- DI: manual singletons (`getInstance` + `resetForTesting`) — no Hilt/Koin. Fine for MVP; note for
  TV/Desktop reuse (O).

---

## F. Cloud sync client contract (the exact server surface)

### F.1 Tables called via PostgREST (from `SupabaseRestClient.kt`)

| Table | Write | `on_conflict` (unique key) | Read | Lines |
|---|---|---|---|---|
| `user_accounts` | POST upsert (`Prefer: resolution=merge-duplicates`) | `user_id` | `?user_id=eq.&select=entitlement_version` (gift client) | :96, Gift :74 |
| `profiles` | POST upsert (+ schema-fallback retry that strips `equipped_cosmetics` on PGRST204) | `user_id,profile_id` | via bundle / `pullProfiles` | :142, :182 |
| `user_settings` | **RPC only** (`merge_user_settings`) | (PK `user_id`) | `?user_id=eq.&limit=1` | :247 |
| `playback_history` | RPC `upsert_playback_history_batch` → REST fallback POST | `user_id,profile_id,provider,media_id` | delta `?...updated_at=gt.{watermark}` | :287/:302, :336 |
| `watchlist` | POST upsert (batched ×100) | `user_id,profile_id,media_id` | delta | :385 |
| `user_playlists` | POST upsert | `user_id,profile_id,playlist_id` | delta | :468 |
| `user_addons` | RPC `upsert_user_addons_batch` → REST fallback | `user_id,manifest_url` | delta | :552/:567 |
| `cosmetic_catalog_items` | — | — | `?is_active=eq.true&select=slot,cosmetic_key,label,art_url,thumbnail_url,exclusive_per_profile` | Gift :139 |

**Critical encoding detail:** the local playback PK includes season/episode but the cloud upsert key
does not — the client bridges this with `encodeCloudPlaybackMediaId()` =
`base::s{season}_e{episode}` (`SupabaseSyncManager.kt:1403-1414`), decoded back on pull
(:1419+, applied in `applyRemotePlaybackItems` :1139-1204). **The server must therefore treat
`media_id` as an opaque string** (the `::sN_eM` suffix is part of its value).

**Push safety:** dirty rows are chunked (playback ×50, watchlist ×100), sorted newest-first, and only
marked clean (`markCleanExact` with the exact timestamp) after HTTP success — failed batches stay dirty
for the next cycle (:651-695, :697-733).

### F.2 RPCs (names + exact payloads pinned by client)

| RPC | Payload | Semantics the server must honor |
|---|---|---|
| `merge_user_settings` | `{p_incoming_settings: {key: {val, ts}}}` | per-key timestamp merge (keep larger `ts`) |
| `upsert_playback_history_batch` | `{p_rows: [CloudPlaybackItem…]}` | clock-skew guard + `GREATEST(position)` on ties; server fills `updated_at` |
| `upsert_user_addons_batch` | `{p_rows: [CloudUserAddon…]}` | 60-second cooldown + deletion protection (per client comment) |
| `pull_sync_bundle` | `{p_playback_since, p_watchlist_since, p_playlists_since, p_addons_since (ISO ts or null), p_include_profiles, p_include_settings}` → `{profiles, settings, addons, playback, watchlist, playlists}` | delta `updated_at > since`; **must return 404 (or 400+PGRST202) when absent** — client gracefully falls back to per-table pulls (`SupabaseRestClient.kt:639-668`, `SupabaseSyncManager.kt:896+`) |
| `rpc_sync_my_gifts` | `{}` → `{entitlement_version, server_now_ms, grants[]}` | per-user grants |
| `rpc_redeem_gift_code` | `{p_raw_code}` → grant record | code→grant, idempotent per code |
| `rpc_unbox_gift` | `{p_grant_id}` → grant record | status transition UNOPENED→… |
| `rpc_finalize_grant_choices` | `{p_grant_id, p_selected_cosmetics: {slot: [keys]}}` → grant record | applies slot choices |
| `rpc_list_bmac_supporters` | `{}` → supporter entries | public wall |
| Edge Function `POST /functions/v1/mint-gift-receipt` | receipt mint | ES-256 signature; public key distributed as `GIFT_RECEIPT_PUBLIC_KEY` |

### F.3 Sync engine behavior already implemented (all classification **1**)

- **Triggers:** write-path debounce `scheduleSync(1500 ms + 0-500 ms jitter)` (:256-271);
  immediate `flushPendingChangesAsync()` on `onStop`; playback tiering (below).
- **Pull gating:** `SyncEfficiencyPolicy.shouldRunDownstreamPull` — 5-minute cooldown
  (`AUTO_PULL_COOLDOWN_MS`, :64), forced full on sign-in; hash short-circuit so an unchanged domain
  costs **0 network calls** in the push phase (:1045-1075).
- **Conflict rules** (:132-173): playback — apply remote if local not dirty, or remote
  `last_watched > local clientUpdated`; ties broken by position within a 60 s window; deletes win
  only when not older than local. Watchlist — pure LWW on `client_updated_at_ms`, delete wins ties.
  Both are unit-tested (`SupabaseSyncOptimizationTest`).
- **Tombstones:** `is_deleted` on every cloud entity; pending addon deletions additionally tracked in
  DataStore (`supabase_pending_deleted_addon_urls`) until confirmed.
- **Idempotency:** `on_conflict` merge-duplicates upserts + client-side dedupe (`maxBy
  clientUpdatedAtMs` per key) + chunked retries.
- **Watermarks:** after each successful domain apply, `supabase_*_watermark` := max(`updated_at`)
  (:1202, :1252, :1290, :1565); reset to null on sign-in/force-full.
- **Status:** `SyncStatus {IDLE,SYNCING,SUCCESS,ERROR}` + `syncErrorMessage` StateFlows;
  `lastSyncTimestamp` StateFlow backed by DataStore; UI shows relative last-sync.
- **Playback live tiering** (`PlaybackSyncCoordinator.kt`, read in full): 15-minute coalesced
  heartbeat during continuous playback (anti-MVCC-bloat), 3 s debounce on seek/pause, immediate flush
  on exit/completion; never blocks ExoPlayer (own IO scope, fail-soft).
- **Locking:** strict 2-level DAG `engine syncMutex → SyncCoordinator.dataMutex` (`SyncCoordinator.kt`)
  shared with Trakt/Simkl — deadlock-free by construction; overlap tested
  (`TrackerSyncOverlapTest`).

### F.4 What the server contract does **not** cover (gaps → J/K/L)

`user_devices`, `sync_metadata`, favorites, account-deletion RPC, email auth endpoints, gift
catalog/code/grant tables, supporter table, `updated_at` auto-maintenance (client never sends it —
server must populate via default+trigger), RLS of any kind.

---

## G. Third-party trackers: Trakt / Simkl / AniList

| Engine | Client | Auth | Supabase dependency | Status |
|---|---|---|---|---|
| Trakt.tv | `core/.../trakt/TraktClient.kt` + `MediaSyncManager` (2750 lines) | OAuth2 **PKCE**, redirect `https://sascio.github.io/TAVRO/auth/trakt/` (`TraktClient.kt:640`; static page `auth/trakt/index.html` in repo) | **none** | **1** — two-way sync, single-flight 401 refresh (`refreshTraktTokenOnUnauthorized` :568-606), per-domain toggles, last-sync timestamps. Needs owner's free Trakt app (redirect URL registered) |
| Simkl | `core/.../simkl/SimklClient.kt` | API key/OAuth in DataStore | none | **1** — same orchestration, separate toggles/timestamps |
| AniList | `core/.../anilist/AniListClient.kt` | **none** (public GraphQL `graphql.anilist.co`) | none | **1** — metadata only, no user account |
| Google (Supabase) | `SupabaseSyncManager` | Google ID token → Supabase | **yes** | **1** client / console pending |

Trakt/Simkl engines coordinate with Supabase through `SyncCoordinator` only (shared mutex) — they do
not read or write Supabase tables. **Keeping them independent preserves TAVRO's multi-backend
design**; no change needed for the Supabase rollout. The Trakt redirect host is GitHub Pages of this
repo (owner action, outside Supabase scope — already documented in `FIRST_PARTY_SETUP.md`).

---

## H. Gifts, entitlements & Edge Functions (client-complete, server-missing)

**Client (working, tested):**

- `core/.../gifts/SupabaseGiftClient.kt` (314 lines): entitlement check on `user_accounts`
  (:74), catalog read (:139), supporters RPC (:163), receipt mint via Edge Function (:183),
  generic `postRpc` helper with clock-skew tracking (:208-247).
- Gift RPC calls with pinned payloads (section F.2).
- Receipt verification: `GiftManager.kt:94` feeds `GIFT_RECEIPT_PUBLIC_KEY` (SPKI base64) into
  `Es256ReceiptVerifier` — the key is public by design; the **private** key lives only in the Edge
  Function.
- Sign-out/expiry hygiene: `GiftManager.clearForSignOut()` wired into both sign-out and session-expiry.
- Tests: `GiftCoreEngineTest` (core), `GiftExclusivityAndPreferencesTest` (app) green in CI.

**Server (all classification 3):**

1. Tables for codes/definitions/grants/entitlements (sketch in J.8 — response models pin the JSON:
   `GiftGrantRecord` = `id, definition_id, campaign_id, gift_category, source, status, title,
   creator_note, sender_label, presentation, entitlements[], pending_slot_choices, duration_seconds,
   granted_at_ms, unboxed_at_ms, expires_at_ms, revoked_at_ms, revoke_reason`;
   `GiftSyncResponse` = `entitlement_version, server_now_ms, grants[]`).
2. The five gift RPCs with per-user RLS semantics.
3. Edge Function `mint-gift-receipt` (Deno) holding the ES-256 signing key as a function secret.
4. `cosmetic_catalog_items` **rows** (slot/key/label/art URLs) — data, not schema. Prior audit flags
   that upstream art URLs point at the original owner's raw GitHub paths (data-level dependency);
   re-hosting under TAVRO storage is a follow-up (`BACKEND_MIGRATION_PLAN.md` §S2) — optional Storage
   bucket then, **not needed for MVP**.
5. Gift **codes** generation (owner-side; keep in dashboard/SQL until a TAVRO tool exists).

---

## I. Security & credential-handling assessment

| # | Finding | Class | Evidence | Action (design only) |
|---|---|---|---|---|
| I.1 | **No RLS anywhere; anon key is public in the APK** — without RLS, extracted anon key = full DB read/write | **3** (server) | no SQL in repo; `core/build.gradle.kts:56-57` | Enable RLS on **every** table + per-user policies (K) **before** first real user |
| I.2 | No service-role/secret key in app code ✓ | 1 | grep clean | Keep it that way: secrets only in Edge Function env / dashboard |
| I.3 | Supabase session tokens stored **plaintext** in DataStore (`supabase_access_token`, `supabase_refresh_token`) | **4** | `PreferencesRepository.kt:1678-1703` | Optional hardening: move to EncryptedSharedPreferences (pattern already exists: `GeminiKeyVault`); not MVP-blocking (DataStore is app-sandboxed) |
| I.4 | `allowBackup=true` with **empty** backup rules → DataStore (tokens), Room DB, playlists go to Android cloud backup / device-transfer | **4** | `AndroidManifest.xml:39-41`, empty `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Exclude `tavro_settings` (or at least `supabase_*`) + `databases/` + `user_playlists.json` from cloud-backup & device-transfer rules; or accept risk consciously (documented decision) |
| I.5 | Profile PIN hashes travel to cloud (`pin_hash`, `pin_salt` columns) | 2 | `SupabaseModels.kt:156-157` | Columns are salted hashes (not plaintext PIN) — acceptable; keep them out of logs/backups |
| I.6 | Local backup export strips `supabase_*` prefs ✓ | 1 | `ConfigurationBackupManager.kt:146-155` | none |
| I.7 | `CosmeticSanitizer` allowlists art hosts (`raw.githubusercontent.com`, `tavro.github.io`, `*.supabase.co`, `*.workers.dev`) | 1 | `CosmeticSanitizer.kt:11-19` | Re-host art under TAVRO later (H.4) |
| I.8 | Token authenticator: permanent-rejection detection + retry cap ✓ | 1 | `SupabaseTokenAuthenticator.kt` | none |
| I.9 | Error strings could surface raw server bodies in logs | 2 | e.g. `SupabaseAuthClient.kt:52` includes body in exception | Ensure UI never prints raw bodies; keep server responses out of crash reports (minor) |
| I.10 | Nonce + Play Services checks on Google sign-in ✓ | 1 | `SupabaseSyncManager.kt:395-420` | none |

**Threat-model summary:** with K applied, a leaked anon key yields *zero user data* (RLS denies all
rows without a valid user JWT). The remaining realistic exposures are on-device (root/backup), which
I.3/I.4 address.

---

## J. PostgreSQL schema proposal (verified against TAVRO models)

> All column names below are taken 1:1 from `@SerialName` annotations in `SupabaseModels.kt` /
> `SupabaseGiftClient.kt` selects and from the `on_conflict` keys in `SupabaseRestClient.kt`.
> `updated_at` is **never sent by the client** — the server must default and maintain it (trigger in
> J.2), because delta pulls and watermarks depend on it.
> **Migration order matters:** `profiles` first (FK target), then user-scoped tables, then catalog,
> then RPCs, then RLS (K). Nothing below has been executed — paste-ready for the SQL editor.

### J.1 Core tables (phase 1 — required for cloud sync)

```sql
-- ============================================================
-- TAVRO Supabase schema — Phase 1 (sync)
-- Order: 1) profiles  2) user-scoped tables  3) catalog
-- ============================================================

-- 1) profiles  (FK target for playback/watchlist/playlists/addons)
create table public.profiles (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null,
  name                 text not null default 'Primary',
  profile_type         text not null default 'STANDARD',      -- ADMIN | STANDARD
  avatar_id            text not null default 'default1',
  custom_avatar_url    text,
  pin_hash             text,
  pin_salt             text,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  equipped_cosmetics   jsonb not null default '{}'::jsonb,    -- {slot: cosmetic_key}
  updated_at           timestamptz not null default now(),
  primary key (user_id, profile_id)
);

-- 2) user_accounts (gift entitlement anchor; on_conflict=user_id)
create table public.user_accounts (
  user_id              uuid primary key references auth.users (id) on delete cascade,
  email                text,
  display_name         text,
  avatar_url           text,
  active_profile_id    text not null default 'default_user',
  entitlement_version  integer not null default 0,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now()
);

-- 3) user_settings (per-USER; merge only via RPC; pull ?user_id=eq)
create table public.user_settings (
  user_id        uuid primary key references auth.users (id) on delete cascade,
  settings_json  jsonb not null default '{}'::jsonb,  -- {key: {"val": "...", "ts": 1699999999999}}
  schema_version integer not null default 1,
  updated_at     timestamptz not null default now()
);

-- 4) playback_history  (on_conflict = user_id,profile_id,provider,media_id)
--    media_id is opaque: movies "tt123", episodes "showId::s1_e5" (encodeCloudPlaybackMediaId)
create table public.playback_history (
  user_id               uuid not null references auth.users (id) on delete cascade,
  profile_id            text not null,
  provider              text not null default 'default',
  media_id              text not null,               -- may contain '::sN_eN' — never parse server-side
  title                 text,
  episode_title         text,
  season_number         integer,
  episode_number        integer,
  poster_url            text,
  backdrop_url          text,
  current_position_ms   bigint not null default 0,
  duration_ms           bigint not null default 0,
  is_completed          boolean not null default false,
  is_dismissed          boolean not null default false,
  is_deleted            boolean not null default false,
  media_type            text not null default 'MOVIE',
  episode_data          text,
  last_watched_timestamp bigint not null default 0,   -- client clock (ms) — conflict arbiter
  updated_at            timestamptz not null default now(),
  primary key (user_id, profile_id, provider, media_id),
  foreign key (user_id, profile_id) references public.profiles (user_id, profile_id) on delete cascade
);

-- 5) watchlist  (on_conflict = user_id,profile_id,media_id)
create table public.watchlist (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null,
  media_id             text not null,
  title                text,
  poster_url           text,
  backdrop_url         text,
  media_type           text not null default 'MOVIE',
  rating               double precision,
  release_year         integer,
  status               text not null default 'TO_BE_WATCHED',  -- TO_BE_WATCHED|WATCHING|COMPLETED
  added_timestamp      bigint not null default 0,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now(),
  primary key (user_id, profile_id, media_id),
  foreign key (user_id, profile_id) references public.profiles (user_id, profile_id) on delete cascade
);

-- 6) user_playlists  (on_conflict = user_id,profile_id,playlist_id; items are JSON)
create table public.user_playlists (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null,
  playlist_id          text not null,
  title                text,
  is_system            boolean not null default false,
  items_json           jsonb not null default '[]'::jsonb,
  created_at_ms        bigint not null default 0,
  last_played_at_ms    bigint not null default 0,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now(),
  primary key (user_id, profile_id, playlist_id),
  foreign key (user_id, profile_id) references public.profiles (user_id, profile_id) on delete cascade
);

-- 7) user_addons  (on_conflict = user_id,manifest_url)
create table public.user_addons (
  user_id              uuid not null references auth.users (id) on delete cascade,
  manifest_url         text not null,
  addon_type           text not null default 'stremio',   -- stremio | js_repo
  name                 text,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now(),
  primary key (user_id, manifest_url),
  foreign key (user_id) references public.user_accounts (user_id) on delete cascade
);

-- 8) cosmetic_catalog_items (public catalog; is_active filter used by client)
create table public.cosmetic_catalog_items (
  id                   uuid primary key default gen_random_uuid(),
  slot                 text not null,          -- e.g. frame, avatar_bg, quote_card…
  cosmetic_key         text not null unique,
  label                text not null,
  art_url              text,
  thumbnail_url        text,
  exclusive_per_profile boolean not null default true,
  is_active            boolean not null default true
);
```

**Notes on J.1:**
- FK `profiles(user_id, profile_id)` matches the client comment "Ensure profiles exist in cloud
  before pushing foreign-keyed playback rows" (`SupabaseSyncManager.kt:637`): the client already
  pushes profiles first in every cycle — schema and client agree.
- If you omit `equipped_cosmetics`, the client auto-strips it and retries (pinned by test
  `upsertProfilesBatch strips equipped_cosmetics and retries cleanly on PGRST204`,
  `SupabaseAddonModelAndSerializationTest.kt:491`) — but include it, since pull marks an omitted
  field as "absent" (:568) and cosmetics are a TAVRO feature.
- `rating`/`release_year` nullability follows the Kotlin `Double?`/`Int?` models.

### J.2 `updated_at` maintenance (required)

```sql
create or replace function public.set_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at = now();
  return new;
end; $$;

create trigger trg_profiles_updated before update on public.profiles
  for each row execute function public.set_updated_at();
-- repeat for: user_accounts, user_settings, playback_history,
--             watchlist, user_playlists, user_addons
```

### J.3 Delta indexes (Free-tier friendly: small, targeted)

```sql
create index idx_playback_user_updated on public.playback_history (user_id, updated_at);
create index idx_watchlist_user_updated on public.watchlist (user_id, updated_at);
create index idx_playlists_user_updated on public.user_playlists (user_id, updated_at);
create index idx_addons_user_updated    on public.user_addons (user_id, updated_at);
```

(500 MB quota → hundreds of thousands of rows per user are still trivial; these four indexes cover
every delta query the client issues.)

### J.4 `merge_user_settings(p_incoming_settings jsonb)`

```sql
create or replace function public.merge_user_settings(p_incoming_settings jsonb)
returns void
language sql
security invoker            -- caller's JWT; RLS on user_settings applies
set search_path = public
as $$
  insert into public.user_settings (user_id, settings_json)
  values (auth.uid(), '{}'::jsonb)
  on conflict (user_id) do nothing;

  update public.user_settings u
  set settings_json = (
        select coalesce(jsonb_object_agg(k, v), '{}'::jsonb)
        from (
          select k,
                 case
                   when e.val is null then v          -- existing only
                   when v is null then e.val          -- incoming only (kept below)
                   when (e.val->>'ts')::bigint >= (v->>'ts')::bigint then e.val
                   else v
                 end as val
          from jsonb_each(u.settings_json) as e(k, val)
          full outer join jsonb_each(p_incoming_settings) as i(k, v) using (k)
        ) s(k, val)
      ),
      updated_at = now()
  where u.user_id = auth.uid();
$$;
```

> Per-key LWW on the embedded `ts` (matches `CloudSettingEntry {val, ts}` and the client's
> `mergeUserSettingsEntries`). Keep the body simple in v1: full-outer-merge with `ts` compare.

### J.5 `upsert_playback_history_batch(p_rows jsonb)` and `upsert_user_addons_batch(p_rows jsonb)`

```sql
create or replace function public.upsert_playback_history_batch(p_rows jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare r jsonb; v_uid uuid := auth.uid();
begin
  if v_uid is null then raise exception 'not authenticated'; end if;
  for r in select * from jsonb_array_elements(p_rows) loop
    -- clock-skew guard: ignore rows timestamped > 5 min in the future
    if (r->>'last_watched_timestamp')::bigint > (extract(epoch from now())*1000)::bigint + 300000 then
      continue;
    end if;
    insert into public.playback_history as p (
      user_id, profile_id, provider, media_id, title, episode_title,
      season_number, episode_number, poster_url, backdrop_url,
      current_position_ms, duration_ms, is_completed, is_dismissed,
      is_deleted, media_type, episode_data, last_watched_timestamp
    ) values (
      v_uid,
      coalesce(nullif(r->>'profile_id',''), 'default_user'),
      coalesce(nullif(lower(trim(r->>'provider')),''), 'default'),
      r->>'media_id',
      r->>'title', r->>'episode_title',
      nullif(r->>'season_number','')::int, nullif(r->>'episode_number','')::int,
      r->>'poster_url', r->>'backdrop_url',
      coalesce((r->>'current_position_ms')::bigint,0),
      coalesce((r->>'duration_ms')::bigint,0),
      coalesce((r->>'is_completed')::boolean,false),
      coalesce((r->>'is_dismissed')::boolean,false),
      coalesce((r->>'is_deleted')::boolean,false),
      coalesce(r->>'media_type','MOVIE'),
      r->>'episode_data',
      coalesce((r->>'last_watched_timestamp')::bigint,0)
    )
    on conflict (user_id, profile_id, provider, media_id) do update set
      -- mirror of SyncEfficiencyPolicy.shouldApplyRemotePlayback:
      -- incoming wins if newer; on equal ts keep the FURTHEST position;
      -- never let an incoming non-delete resurrect over a newer local delete
      title                = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.title else p.title end,
      current_position_ms  = case
                               when excluded.last_watched_timestamp > p.last_watched_timestamp then excluded.current_position_ms
                               when excluded.last_watched_timestamp = p.last_watched_timestamp
                                    and excluded.last_watched_timestamp > 0
                                    and excluded.current_position_ms > p.current_position_ms
                                    then excluded.current_position_ms
                               else p.current_position_ms
                             end,
      duration_ms          = greatest(p.duration_ms, excluded.duration_ms),
      is_completed         = case when excluded.last_watched_timestamp >= p.last_watched_timestamp
                                  then (p.is_completed or excluded.is_completed) else p.is_completed end,
      is_dismissed         = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.is_dismissed else p.is_dismissed end,
      is_deleted           = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.is_deleted else p.is_deleted end,
      title                = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.title else p.title end,
      episode_title        = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.episode_title else p.episode_title end,
      poster_url           = coalesce(excluded.poster_url, p.poster_url),
      backdrop_url         = coalesce(excluded.backdrop_url, p.backdrop_url),
      media_type           = case when excluded.last_watched_timestamp >= p.last_watched_timestamp then excluded.media_type else p.media_type end,
      episode_data         = coalesce(excluded.episode_data, p.episode_data),
      last_watched_timestamp = greatest(p.last_watched_timestamp, excluded.last_watched_timestamp);
  end loop;
end; $$;
```

```sql
-- upsert_user_addons_batch: same skeleton; conflict key (user_id, manifest_url);
-- server-side guard per client comment = LWW on client_updated_at_ms + deletion
-- protection: an incoming is_deleted=true only applies when its client_updated_at_ms
-- >= the stored one (a stale delete can never wipe a newer re-add).
```

> These two RPCs exist so **server time** arbitrates (skew) while the client's published policy
> stays authoritative for ordering. REST fallbacks in the client still work if you skip the RPCs
> initially (client tries RPC first, silently falls back on any failure).

### J.6 `pull_sync_bundle(...)`

```sql
create or replace function public.pull_sync_bundle(
  p_playback_since   timestamptz default null,
  p_watchlist_since  timestamptz default null,
  p_playlists_since  timestamptz default null,
  p_addons_since     timestamptz default null,
  p_include_profiles boolean   default true,
  p_include_settings boolean   default true
)
returns jsonb
language sql
security invoker
set search_path = public
as $$
  select jsonb_build_object(
    'profiles', case when p_include_profiles then
      coalesce((select jsonb_agg(to_jsonb(p)) from public.profiles p
                where p.user_id = auth.uid()), '[]'::jsonb) else '[]'::jsonb end,
    'settings', case when p_include_settings then
      coalesce((select to_jsonb(s) from public.user_settings s
                where s.user_id = auth.uid()), 'null'::jsonb) else 'null'::jsonb end,
    'addons', coalesce((select jsonb_agg(to_jsonb(a)) from public.user_addons a
                where a.user_id = auth.uid()
                  and (p_addons_since is null or a.updated_at > p_addons_since)), '[]'::jsonb),
    'playback', coalesce((select jsonb_agg(to_jsonb(b)) from public.playback_history b
                where b.user_id = auth.uid()
                  and (p_playback_since is null or b.updated_at > p_playback_since)), '[]'::jsonb),
    'watchlist', coalesce((select jsonb_agg(to_jsonb(w)) from public.watchlist w
                where w.user_id = auth.uid()
                  and (p_watchlist_since is null or w.updated_at > p_watchlist_since)), '[]'::jsonb),
    'playlists', coalesce((select jsonb_agg(to_jsonb(l)) from public.user_playlists l
                where l.user_id = auth.uid()
                  and (p_playlists_since is null or l.updated_at > p_playlists_since)), '[]'::jsonb)
  );
$$;
```

> Key names `profiles/settings/addons/playback/watchlist/playlists` are pinned by
> `CloudSyncBundle` (`SupabaseModels.kt:187-194`). Because it is `security invoker`, RLS does the
> isolation — no `auth.uid()` juggling per subquery beyond what's shown. PostgREST auto-returns
> 404/PGRST202 if the function doesn't exist yet → client falls back to per-table pulls, so you can
> deploy tables first and the RPC later.

### J.7 Profiles upsert semantics (used by `POST /profiles?on_conflict=user_id,profile_id`)

Plain REST merge-duplicate upsert — no RPC needed. Server just needs the unique constraint from J.1
plus the `updated_at` trigger. Same for `watchlist`, `user_playlists`, `user_accounts`.

### J.8 Gift surface (phase 2 — design sketch, verify field-by-field against `GiftModels.kt` before coding)

```sql
-- gift definitions / codes / grants  (minimal viable shape)
create table public.gift_definitions (
  definition_id uuid primary key default gen_random_uuid(),
  title text not null default 'Creator Gift',
  gift_category text not null default 'goodwill',
  source text not null default 'direct_drop',
  creator_note text,
  sender_label text not null default 'From the Creator',
  presentation jsonb not null default '{}'::jsonb,
  duration_seconds integer,
  expires_at_ms bigint
);
create table public.gift_codes (
  code_hash text primary key,          -- store HASH of the code, never plaintext
  definition_id uuid references public.gift_definitions,
  max_uses integer not null default 1,
  uses integer not null default 0
);
create table public.gift_grants (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  definition_id uuid,
  campaign_id uuid,
  gift_category text not null default 'goodwill',
  source text not null default 'direct_drop',
  status text not null default 'unopened',
  title text not null default 'Creator Gift',
  creator_note text,
  sender_label text not null default 'From the Creator',
  presentation jsonb not null default '{}'::jsonb,
  entitlements jsonb not null default '[]'::jsonb,
  pending_slot_choices jsonb,
  duration_seconds integer,
  granted_at_ms bigint not null default 0,
  unboxed_at_ms bigint,
  expires_at_ms bigint,
  revoked_at_ms bigint,
  revoke_reason text
);
create table public.bmac_supporters (
  id uuid primary key default gen_random_uuid(),
  display_name text not null default 'TAVRO Supporter',
  avatar_url text,
  quote text,
  tier text,
  sort_order integer not null default 0
);
```

RPC bodies (phase 2): `rpc_sync_my_gifts()` → `{entitlement_version, server_now_ms, grants[]}`;
`rpc_redeem_gift_code(p_raw_code)` (hash lookup, single-use, grant insert);
`rpc_unbox_gift(p_grant_id)` (status transition, own-grant only);
`rpc_finalize_grant_choices(p_grant_id, p_selected_cosmetics jsonb)` (apply + clear pending);
`rpc_list_bmac_supporters()` (public read). Edge Function `mint-gift-receipt` signs
`SignedReceiptGrant`-shaped payloads with an ES-256 key generated once — **private key stays in
function secrets**; its SPKI base64 public form goes into `local.properties` as
`GIFT_RECEIPT_PUBLIC_KEY`.

---

## K. RLS & security plan

### K.1 Principles

1. **RLS enabled on every table**, including `cosmetic_catalog_items` (no "public" table left open —
   a missing policy is a data leak, not a nuisance).
2. The app authenticates with `Authorization: Bearer <user jwt>` on all data calls
   (`buildAuthorizedRequest`, `SupabaseRestClient.kt:80-90`) → policies key off `auth.uid()`.
3. **`anon` role gets no row policies** → even with the extracted APK anon key, REST returns zero
   rows (401/empty), while `/auth/v1/*` keeps working (it doesn't use these tables).
4. All user-data RPCs are `security invoker` (section J) — they inherit these policies; no
   `definer` function touches user data except the future `delete-account` / gift-redemption
   functions, which must assert `auth.uid()` explicitly.
5. `service_role` never appears in app code (verified) — it may only live in Edge Function secrets.

### K.2 Policies (append after J tables)

```sql
alter table public.profiles              enable row level security;
alter table public.user_accounts         enable row level security;
alter table public.user_settings         enable row level security;
alter table public.playback_history      enable row level security;
alter table public.watchlist             enable row level security;
alter table public.user_playlists        enable row level security;
alter table public.user_addons           enable row level security;
alter table public.cosmetic_catalog_items enable row level security;
-- phase 2: gift_definitions / gift_codes / gift_grants / bmac_supporters

-- One ALL policy per user table: owner-only CRUD
create policy "own rows" on public.profiles
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);
-- repeat verbatim for: user_accounts, user_settings, playback_history,
-- watchlist, user_playlists, user_addons  (same expression, table name changes)

-- Catalog: every signed-in user may read active cosmetics (no writes from clients)
create policy "catalog read" on public.cosmetic_catalog_items
  for select to authenticated
  using (is_active);

-- Phase 2 gift policies:
-- gift_grants: owner-only select/insert/update (inserts happen inside definer RPCs anyway)
-- gift_codes: no client policies at all (only definer RPC reads hashes)
-- bmac_supporters: select to authenticated (or to anon if the wall must render pre-sign-in)
```

### K.3 Verification (owner, 2 minutes, no secrets pasted in chat)

1. Table Editor → each table → **RLS enabled** badge + policies listed.
2. SQL editor: `select rolname from pg_roles where rolname in ('anon','authenticated');` then test
   as anon is not directly possible in SQL editor — instead, on a device **signed out**, run any
   REST call (or use the app before sign-in): responses must contain no rows.
3. After Google sign-in, Table Editor must show rows with your `user_id`, and a second account must
   see none of them (two-account test).

### K.4 Key management

| Key | Where it lives | Never |
|---|---|---|
| anon / publishable key | APK BuildConfig (public) | — (safe **only** because of K.1) |
| service_role / secret | Edge Function secrets + dashboard only | repo, app, chat, logs |
| Google OAuth **client secret** | Supabase Dashboard → Auth → Providers → Google | app, repo, chat |
| Google OAuth **client id** | `local.properties` (public-ish) | — |
| ES-256 gift signing private key | Edge Function secret | anywhere else |
| `GIFT_RECEIPT_PUBLIC_KEY` (public half) | `local.properties` | — |
| DB password (Supabase-managed) | dashboard | chat, repo |

---

## L. Offline-first sync engine design (current + required work)

### L.1 Already built (do not redesign — extend)

```
local write (Room/JSON/DataStore)
   → mark dirty + tombstone + client_updated_at_ms
   → scheduleSync(1.5s + jitter)          [write paths]
   → syncAll(forceFull=false)
        ├─ pull:  every ≥5 min (cooldown) → pull_sync_bundle(watermarks)
        │         → conflict policy → apply → watermark = max(updated_at)
        └─ push:  dirty-only (hash gate = 0 calls when unchanged)
                  → RPC batch (fallback REST) → markCleanExact only on 2xx
   playback live tier: 15-min heartbeat / 3-s seek debounce / immediate exit flush
   app background (onStop): flushPendingChangesAsync()
   sign-in: watermark reset + restore-first merge + guest-data dirty-marking
```

Failure handling today: any error → `SyncStatus.ERROR` + `syncErrorMessage`, rows stay dirty, next
trigger retries (no data loss; eventual consistency). Session expiry → clean sign-out, no retry loop.

### L.2 Gaps and their designs (classification column from A)

| Gap | Class | Design |
|---|---|---|
| No retry while app closed / no connectivity trigger | **4** | Add **WorkManager** `PeriodicWorkRequest` (e.g. 6 h, `ExistingPeriodWorkPolicy.KEEP`) + `Constraints(NetworkType.CONNECTED)` calling `syncAll(false)`; plus a `ConnectivityManager` callback that fires `flushPendingChangesAsync()` on regained connectivity. Keep the existing debounce for foreground freshness. (WorkManager is free, offline-capable, survives reboot — ideal for TV boxes too.) |
| No exponential backoff on repeated failure | **2** | Track consecutive failures in DataStore; cap retry interval at 30 min (avoid Free-tier egress burn during outages); reset on success. |
| Tombstones never purged | **2** | Retention: after a tombstone's `updated_at` is older than **30 days** and all known devices have pulled past it, hard-delete server-side (scheduled SQL or on-pull cleanup). Prevents unbounded growth against the 500 MB quota. |
| No server-side sync state (`sync_metadata`) | **3 (optional)** | Not required: per-device watermarks + `supabase_last_pull/last_sync_timestamp` already give "last sync" status locally. If a **web/TV client** later needs cross-device status, add `sync_metadata(user_id, device_id, domain, last_pulled_at, last_pushed_at)` — until then, skip (fewer tables = less quota, less RLS to get wrong). |
| No `user_devices` | **3 (optional)** | MVP: Supabase Auth sessions are already per-device and revocable (dashboard → Sessions). Add `user_devices(user_id, device_id, platform, last_seen_at)` only when you want a "manage devices" UI; register opportunistically on sign-in. |
| Conflict policy lives only client-side | **2** | Server RPCs (J.5) mirror it; add a **property test** in CI that feeds the same fixture rows through Kotlin `shouldApplyRemotePlayback` and a documented SQL expectation table, so the two never drift. |
| Favorites concept absent | **3** | Decide: (a) treat **watchlist + status** as favorites (zero work — recommended for MVP), or (b) add a `favorites` boolean column to `watchlist` (client change + column). Do not invent a new table without a client consumer. |
| Idempotent replay after crash between 2xx and `markCleanExact` | 1 (already safe) | Re-push is idempotent (`on_conflict` + LWW) — no action. |
| Clock skew | **1** | Server guards future timestamps (J.5); client tracks server `Date` skew (`serverClockSkewMs`). |

### L.3 Multi-device semantics (already correct)

- Device A and B each hold independent refresh tokens; both push/pull through the same watermarks
  strategy; conflicts resolve LWW-with-protect (F.3).
- New device sign-in → full pull (watermarks reset) → local guest data marked dirty with `now−60 s`
  fallback → push merges (restore-first).
- Different account sign-in on same device → **no** guest-data merge (prevents cross-account bleed).
- Sign-out keeps all local data (documented in the disconnect dialog and true in code).

---

## M. Supabase Free-tier fit (limits verified against official sources)

### M.1 Verified limits (sourced this session)

| Limit | Free value | Source | TAVRO fit |
|---|---|---|---|
| Active projects | **2** (counted across orgs where you're Owner/Admin; paused don't count) | [supabase.com/pricing](https://supabase.com/pricing) | 1 project (`tavro`) → fine |
| Inactivity pause | **paused after ~1 week of low activity**; "a few requests/day" keeps it awake; restore up to 1 year | pricing page | ⚠️ see M.2 |
| Database size | **500 MB** per project (org-averaged billing quota; fixed 2 GB disk; read-only at 95% disk) | [billing docs](https://supabase.com/docs/guides/platform/billing-on-supabase) | text rows → years of headroom; gift art must NOT go in DB |
| Compute | shared CPU, 500 MB RAM | pricing page | batch RPCs + 5-min cooldown designed for this |
| Egress | **5 GB** + 5 GB cached (org-wide) | billing docs | delta pulls + hashes keep this low; watch image hotlinking |
| Monthly active users | **50,000** | billing docs | far beyond MVP |
| File storage | **1 GB**, 50 MB/file | billing docs | MVP needs **0** (no buckets) |
| Edge Functions | 500k invocations/mo | pricing page | gifts mint = trivial volume |
| API requests | unlimited (still counts as egress) | pricing page | ✓ |
| Backups | **none** on Free | billing docs | owner should `supabase db dump` periodically (or rely on local export feature) |
| Logs | 1 day | pricing page | debugging window is short — capture errors client-side (`syncErrorMessage`) |
| Auth emails (built-in SMTP) | **2/hour, every plan, and only delivered to organization team members** | [auth rate limits](https://supabase.com/docs/guides/auth/rate-limits) [1], [custom SMTP doc](https://supabase.com/docs/guides/auth/auth-smtp) [2] | ⚠️ see M.4 |
| Auth rate limits | signup/recover: 30 req/5 min per IP + 60 s per-user windows; token endpoint 150/5 min | rate-limits doc [1] | Google sign-in unaffected; email flows need UX care |

### M.2 The pause trap (and the free workaround)

A paused project stops answering → the app shows sync errors until an owner opens the dashboard and
hits **Resume**. Mitigations (all $0): keep at least the app's own periodic sync hitting the DB
(the L.2 WorkManager 6-h sync doubles as the keep-alive), or set a calendar reminder, or accept
pauses during dormant dev periods (data is preserved; restore ≤ 1 year).

### M.3 What would require money (nothing, for MVP)

Every MVP requirement (auth, Postgres, REST, RPCs, RLS, one Edge Function) is inside Free. Paid
would only be needed for: >2 active projects, >500 MB DB, >1 GB storage (bulk art), custom SMTP
above free-provider limits (many SMTP providers have free tiers too — still $0), email support, or
backups/PITR. **No paid proposal is made.** If you later want daily DB backups, that's the first
paid decision ($25 Pro) — flagging for the future, not now.

### M.4 Email/password reality check (decides D.2)

The built-in email service sends **2 messages/hour** and — critically — **refuses any address that
isn't on the project team** unless you configure custom SMTP [2]. Therefore:

- **Google-only auth (recommended MVP): zero emails, zero SMTP, fully working on Free.**
- **Email/password:** requires a custom SMTP provider (free tiers exist — e.g. Resend/Mailgun/
  Brevo free plans; still $0, but a third-party signup = owner action) before verification and
  password-reset emails reach real users. Plan it as phase 2.

---

## N. Beginner click-by-click Supabase Dashboard setup guide

> Nothing here has been done by this audit. Every step is a manual console action (owner), except
> where marked **[agent-ready]** (I prepare the exact file/content; you paste or run it). No secret
> values are requested in chat — put keys only into `local.properties` / dashboards.

### Step 1 — Create the project (owner, ~3 min)

1. <https://supabase.com/dashboard> → your **TAVRO** organization → **New project**.
2. Name: `TAVRO` · Database password: generate & store in your password manager (**never** paste
   it here) · Region: choose closest to your users (e.g. `ap-south-1` for India).
3. Wait ~2 min for provisioning. Note the **Project ref** (e.g. `tavro`) → URL is
   `https://<ref>.supabase.co`.

### Step 2 — Copy the public keys into the build (owner, ~2 min)

1. Dashboard → **Project Settings → API**: copy **Project URL** and **anon public** key.
2. Create `local.properties` in the repo root (it's git-ignored) with:

```properties
SUPABASE_URL=https://<ref>.supabase.co
SUPABASE_ANON_KEY=<anon-public-key>
GOOGLE_WEB_CLIENT_ID=<from Step 3>
```

(These two Supabase values are publishable — the app ships them anyway. The Google client id is
also non-secret. The **client secret** from Step 3 never enters this file.)

### Step 3 — Google OAuth (owner, ~10 min; two consoles)

**Google Cloud side:**

1. <https://console.cloud.google.com> → create project `TAVRO`.
2. **APIs & Services → OAuth consent screen**: External · app name `TAVRO` · add scopes
   `openid`, `.../auth/userinfo.email`, `.../auth/userinfo.profile` (per the official Supabase
   Google guide) · add yourself as a test user.
3. **Credentials → Create credentials → OAuth client ID → Web application**:
   - Authorized JavaScript origins: `https://<ref>.supabase.co`
   - Authorized redirect URIs: `https://<ref>.supabase.co/auth/v1/callback`
     (this exact shape is what Supabase's docs specify)
4. Still in the same Web client: scroll to **Authorized Android applications** → **Add** →
   package `com.tavro.app` + **debug SHA-1** (`keytool -list -v -keystore ~/.android/debug.keystore`
   alias `androiddebugkey`), and repeat with your **release SHA-1**
   (see `RELEASE_SIGNING.md` §3 / `verify_release_signing.py` reports it).
5. Copy the **Client ID** into `local.properties GOOGLE_WEB_CLIENT_ID`; keep the **Client Secret**
   for step 4 — it goes only into Supabase.

**Supabase side:**

6. Dashboard → **Authentication → Sign In / Providers → Google** → Enable → paste Client ID +
   Client Secret → Save.
7. Dashboard → **Authentication → URL Configuration**: Site URL = `https://sascio.github.io/TAVRO/`
   (matches the Trakt/GitHub-Pages surface already used by TAVRO); leave additional redirects empty
   for MVP.

### Step 4 — Email settings (owner, decision point)

1. Dashboard → **Authentication → Providers → Email**: already enabled. Decide:
   - **MVP = Google only** → additionally set "Confirm email" as-is; do nothing else. (No SMTP
     needed because no emails are sent.)
   - **Phase 2 = email/password** → sign up for a free custom SMTP (your choice; Resend/Mailgun/
     Brevo free tiers) → **Authentication → Emails → SMTP Settings** → fill host/port/user/pass →
     the built-in 2/hour + team-only restriction disappears (30/hour default, configurable).
2. Redirect URL for verification/reset links: add your Site URL (step 3.7) — for a pure Android MVP
   you can also keep "Confirm email" **off** until email auth lands; Google users are already
   verified by Google.

### Step 5 — Database schema **[agent-ready]** (owner pastes; ~5 min)

1. Dashboard → **SQL Editor → New query**.
2. Paste **section J.1 + J.2 + J.3** (phase 1 tables, trigger, indexes) → **Run**.
3. Paste **J.4–J.6** (RPCs) → Run.
4. Paste **K.2** (RLS enable + policies) → Run. *(Never skip this step — see I.1.)*
5. Order is exactly as numbered: profiles → user tables → catalog → trigger → indexes → RPCs → RLS.
   The ready-to-paste combined file is delivered as **[agent-ready]** artifact
   `supabase/migrations/20261209000000_tavro_phase1.sql` when implementation is approved.

### Step 6 — Verify (owner, ~3 min)

1. **Table Editor**: 8 tables present, RLS badge on each, policies listed.
2. **SQL Editor**: `select * from public.profiles;` → 0 rows (correct, you're not signed in).
3. Build the app with Step 2 keys → Settings → Cloud sync → **Sign in with Google** → grant →
   return to app → status should move IDLE→SYNCING→SUCCESS.
4. Table Editor → `profiles` / `user_accounts` → your row appears with your `auth.uid()` uuid.
5. Change a watchlist item offline → go online → row's `updated_at` advances (delta engine works).

### Step 7 — Gifts (phase 2, **[agent-ready]**)

1. SQL editor: phase-2 gift tables + RPCs (J.8).
2. Dashboard → **Edge Functions → Deploy `mint-gift-receipt`** (I supply the Deno source; you run
   `supabase functions deploy mint-gift-receipt` while logged in, or paste via dashboard) → set the
   ES-256 private key as a function secret (generated once by you; public half →
   `GIFT_RECEIPT_PUBLIC_KEY` in `local.properties`).
3. Seed `cosmetic_catalog_items` rows (art re-hosted per H.4 — optional timing).
4. Create gift codes (SQL insert of hashed codes) — owner-only.

### Step 8 — Ongoing hygiene (owner, ~1 min/week)

- Watch **Organization → Usage** for egress/DB size; respond to any Supabase quota email (grace
  period precedes restrictions).
- Periodic `supabase db dump` (Free has no backups).
- Keep the project awake (M.2).

---

## O. Multi-client compatibility (Android phone/tablet → Android TV → Desktop)

| Concern | Android (today) | Android TV (future) | Desktop (future) |
|---|---|---|---|
| REST/auth clients | `core/` module — pure OkHttp + kotlinx.serialization, **no Android-only APIs in Supabase stack** (verified: only `Log`/`Activity` at the edges) | same `core/` artifact compiles as-is | same |
| Sign-in | Credential Manager 3-tier flow + Play Services checks | Play Services usually present on certified TV; `GetGoogleIdOption` may be unsupported on some TVs → fallback: device-code/TV-restricted flow or pre-shared "link device" code. Design note only; Google client needs TV package/SHA if ever a separate app id | Web PKCE flow in a browser window (`grant_type=pkce` or id_token via Google GIS) — `SupabaseAuthClient` already talks raw HTTP, so adding a PKCE function is additive |
| Keys | `local.properties` → BuildConfig | same mechanism (per-flavor) | env vars (`SUPABASE_URL`…) — same `credentialValue()` pattern exists in Gradle; reuse |
| RLS/roles | `authenticated` JWT — identical for every client | identical | identical (add a `desktop` origin to redirect URLs only if using web auth) |
| Background sync | WorkManager (L.2) | WorkManager works on TV (mind OEM battery killers — surface a manual "Sync now" button) | OS scheduler / app-lifetime sync loop |
| Session storage | DataStore (+ optional encryption I.3) | same | OS keychain recommended later |
| Google OAuth client | `com.tavro.app` + 2 SHA-1s | separate Android client id if different applicationId/SHA | Web client origins = your desktop update host or loopback (phase 3) |
| Conflicts across clients | shared LWW policy is **client-agnostic** (server RPCs enforce it — J.5), so a TV writing positions can't fight a phone | ✓ | ✓ |

**Key architectural fact:** the sync contract is plain PostgREST JSON over HTTP with server-enforced
conflict rules — no Android-specific coupling. TAVRO's TV/Desktop ports inherit cloud sync for free
once phase 1 exists. Recommend keeping all future clients on the same Supabase project and the same
RLS policies; add client identity only if a "devices" UI is ever wanted (L.2).

---

## Manual-vs-Agent checklist (final)

### 👤 Manual — owner-only actions (consoles, accounts, approvals; no secrets in chat)

- [ ] Create Supabase project in the TAVRO org; store DB password in password manager (N.1)
- [ ] Copy Project URL + anon key into `local.properties` (N.2)
- [ ] Google Cloud: consent screen + Web OAuth client + Android authorized apps (2 SHA-1s) (N.3)
- [ ] Paste Google Client ID/Secret into Supabase Auth → Providers → Google (N.3)
- [ ] Set Site URL / redirect configuration (N.3.7)
- [ ] Decide: Google-only MVP vs email phase 2 (+ free SMTP signup if email) (N.4 / M.4)
- [ ] Paste the phase-1 SQL into the SQL Editor and Run (N.5) — file supplied by agent
- [ ] Verify RLS + two-account visibility test (K.3 / N.6)
- [ ] On-device test: Google sign-in → SUCCESS status → rows visible in Table Editor (N.6)
- [ ] Trakt/Simkl app registrations (unchanged, outside Supabase) (G)
- [ ] Periodic: `supabase db dump`, usage-page glance, quota emails (N.8)
- [ ] Phase 2 approvals: gift codes seeding, art re-hosting, SMTP credentials, any paid decision
- [ ] All PR/merge/release/tag approvals (PR #22 stays open until you say otherwise)

### 🤖 Agent — ready to execute on approval (no console access needed, no secrets requested)

- [ ] Author `supabase/migrations/…phase1.sql` = J.1+J.2+J.3+J.4–J.6+K.2 as one paste-ready file
  (each statement commented with its client-contract citation)
- [ ] Author phase-2 gift SQL + `mint-gift-receipt` Deno source + seeding helpers (H/J.8)
- [ ] Write `docs/SUPABASE_SETUP.md` = this guide with your project ref filled in (placeholders only)
- [ ] Client work when approved: email/password methods in `SupabaseAuthClient` (D.2), session-token
  encryption (I.3), Auto Backup exclusions (I.4), WorkManager + connectivity retry (L.2),
  account-deletion client + Edge Function (D.2), "Sync now" button/status polish
- [ ] Tests: extend `SupabaseSyncOptimizationTest` with server-policy parity fixtures (L.3);
  never weaken existing tests; never touch `test_identity.py`
- [ ] CI: verify build with placeholder keys stays green (current state) — real keys only in your
  `local.properties` / future repo secrets if you choose
- [ ] Post an evidence-based progress comment on PR #22 after implementation CI is green

### 🚫 Explicitly not done by this audit (per your rules)

No tables/migrations/OAuth clients/buckets created · no app source modified · no PR merged · no tags
or releases · no paid service proposed · no credentials requested or exposed · no workspace reset ·
classification "1" claims backed by code+tests, never by UI alone.

---

*Audit basis: full static trace of the four Supabase stack files + local persistence layer + test
inventory + prior mission docs cross-check + official Supabase pricing/auth/Google/SMTP docs fetched
2026-12-09. Worktree integrity verified (732/732 files byte-identical to origin `7b7ec40`).*
