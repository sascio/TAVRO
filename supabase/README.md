# TAVRO Supabase backend — Phase 1 (secure foundation)

This directory contains the Phase 1 backend deliverables: schema migrations,
row-level security, the nine client-facing RPCs, the `mint-gift-receipt`
Edge Function, and an automated test suite.

**Status:** the original four migrations and gift function have been deployed to the TAVRO-owned Supabase project. Google and email auth are configured. The newer playback acknowledgement migration is repository-only until deployed and verified; the previous RPC remains compatible. Physical-device checks remain required for each build.

## Layout

```
supabase/
├── config.toml                 # CLI project config (no secrets)
├── migrations/
│   ├── 20261209000001_phase1_core_tables.sql   # 8 core tables, FKs, triggers, grants
│   ├── 20261209000002_phase1_rls.sql           # RLS: owner policies on 7 tables + catalog
│   ├── 20261209000003_phase1_sync_rpcs.sql     # merge_user_settings, playback/addons batch, pull_sync_bundle
│   ├── 20261209000004_phase1_gifts.sql         # gift tables + 4 gift RPCs + supporter wall
│   └── 20261223000005_playback_batch_ack.sql  # accepted keys, backward-compatible
├── functions/mint-gift-receipt/
│   ├── index.ts               # Deno.serve entrypoint (secrets read at runtime)
│   ├── handler.ts             # all logic — identity from verified JWT only
│   └── handler_test.ts        # 10 offline tests (crypto, auth, envelope)
└── tests/                     # SQL suite (TEST-ONLY bootstrap; never deploy it)
    ├── bootstrap_test_env.sql # creates anon/authenticated roles + auth.uid() stub
    ├── run_tests.sh           # bootstrap → migrations → fresh data → test_*.sql
    └── test_01..04_*.sql      # schema/FK, RLS isolation, sync RPCs, gift RPCs
```

## Running the tests locally

SQL suite (needs any PostgreSQL 16 + `psql`):

```bash
createdb tavro_test
TEST_DATABASE_URL=postgres://postgres@127.0.0.1:5432/tavro_test \
  bash supabase/tests/run_tests.sh
```

The runner is repeatable: it re-applies migrations (they are idempotent),
truncates test data, then runs all four suites. Expected final line:
`== RESULT: ALL PASSED ==`.

Edge Function tests (needs Deno 2):

```bash
deno check supabase/functions/mint-gift-receipt/index.ts \
           supabase/functions/mint-gift-receipt/handler.ts
deno test --allow-env supabase/functions/mint-gift-receipt/handler_test.ts
```

CI runs both on every pull request (`.github/workflows/supabase-tests.yml`).
The SQL bootstrap in `tests/bootstrap_test_env.sql` is a **test-only**
environment shim — it must never be applied to a hosted project.

## Deploying to the existing TAVRO Free project (manual)

All credential handling happens in the Supabase dashboard or in local CLI
commands on your own machine. **Never commit secrets, never paste them into
chat, issues, or PR comments.** The repository only ever carries the public
project URL and the publishable (anon) key, which are designed to be public
and are still guarded by RLS.

### 1. Apply the migrations

```bash
supabase login                       # browser auth, on your machine
supabase link --project-ref <PROJECT_REF>
supabase db push                     # applies supabase/migrations/* in order
```

This creates the tables, RLS policies, and RPCs. Existing project data is not
touched: everything is `create ... if not exists` / additive, and no
production tables are dropped or overwritten.

### 2. Google sign-in (dashboard only)

Google Cloud console:

1. Create/use a **Web application** OAuth client (this is the
   `GOOGLE_WEB_CLIENT_ID` the app already ships).
2. Add the Supabase redirect URI shown in
   **Dashboard → Auth → Providers → Google**:
   `https://<PROJECT_REF>.supabase.co/auth/v1/callback`.
3. Add **Authorized Android application** entries to that Web client —
   package `com.tavro.app` plus the SHA-1 of each signing certificate you
   will use (debug and release). This is **required** here: TAVRO's native
   Google button requests an ID token from this Web client, and Google
   refuses tokens for unregistered package/SHA-1 pairs.

Supabase dashboard (**Project Settings → Authentication → Providers → Google**):

1. Paste the Web client ID and client secret there (secret stays in Supabase).
2. **Authentication → URL Configuration**: set Site URL and add
   `https://<PROJECT_REF>.supabase.co/auth/v1/callback` to redirect URLs.

### Email + Password (independent from Google)

The Android Cloud Sync card offers both methods. Keep public email signup
off until a transactional SMTP sender is configured and independently tested;
do not disable **Confirm email** to work around delivery limits. Supabase's
built-in SMTP is for team-only testing, not public signup or recovery.

1. In Authentication, configure a verified transactional sender via custom
   SMTP or a supported Send Email hook. Keep SMTP credentials out of Android
   builds, Git, chat, and CI logs.
2. Keep **Confirm email** on. Set the **Confirm signup** and **Reset password**
   email templates to include the six-digit `{{ .Token }}` code. An email
   containing only a browser link is not compatible with these Android forms.
   Never put tokens in tracking URLs or log them.
3. Enable Email sign-in and new signup only when both templates are ready.
   Validate a fresh signup, email code verification, password sign-in, and
   recovery with a non-team test inbox. Separately test Google sign-in and the
   first cloud pull on a signed Android build. Both methods use the same
   encrypted session storage, initial cloud restore, and row-level policies.
4. Keep the provider setup independent: the Google OAuth client secret is
   dashboard-only; the Android build gets only its public Web Client ID.

### 3. mint-gift-receipt Edge Function (dashboard + local CLI)

Generate the ES-256 signing keypair **on your machine** (never commit it):

```bash
openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -out gift-receipt-key.pem
openssl pkey -in gift-receipt-key.pem -pubout -out gift-receipt-pub.pem
```

Set the function secrets (values stay on your machine / Supabase):

```bash
supabase secrets set \
  GIFT_RECEIPT_PRIVATE_KEY_PEM="$(cat gift-receipt-key.pem)" \
  GIFT_RECEIPT_KID="v1" \
  SUPABASE_SERVICE_ROLE_KEY="<service-role key from dashboard → Settings → API>"
# Optional but recommended — enables local JWT verification (no auth API hop):
supabase secrets set SUPABASE_JWT_SECRET="<JWT secret from dashboard → Settings → API>"

supabase functions deploy mint-gift-receipt
```

The public half is not secret, but its format matters: `Es256ReceiptVerifier`
expects **raw SPKI base64** (single line, no PEM headers). Convert and put it
into `local.properties` as `GIFT_RECEIPT_PUBLIC_KEY` (git-ignored) so the app
can verify receipts offline:

```bash
openssl pkey -in gift-receipt-key.pem -pubout -outform DER | base64
```

A PEM value here makes every receipt fail with `PUBLIC_KEY_MISSING`.

### 4. App build configuration (git-ignored `local.properties`)

```properties
SUPABASE_URL=https://<PROJECT_REF>.supabase.co
SUPABASE_ANON_KEY=<publishable/anon key — public by design, RLS-guarded>
GOOGLE_WEB_CLIENT_ID=<web OAuth client id from step 2>
GIFT_RECEIPT_PUBLIC_KEY=<raw SPKI base64, one line — no PEM headers>
```

These map to `BuildConfig` fields in `core/build.gradle.kts`. The app never
holds a service-role or secret key.

## What was built (contract summary)

| Area | Contents |
| --- | --- |
| Tables | `profiles`, `user_accounts`, `user_settings`, `playback_history`, `watchlist`, `user_playlists`, `user_addons`, `cosmetic_catalog_items`, `gift_definitions`, `gift_codes`, `gift_grants`, `bmac_supporters` — composite FKs mirror the client's push order; `media_id` stays opaque (episode suffix intact); `updated_at` triggers server-side (clients strip it on write). |
| RLS | Owner policies (`auth.uid() = user_id`, `to authenticated`) on every private table; catalog is select-active-only; `anon` has no grants on private tables (explicit revokes incl. `gift_grants`); gift code hashes are never readable by API roles. |
| Sync RPCs | `merge_user_settings(p_incoming_settings)` per-key LWW; `upsert_playback_history_batch(p_rows)` clock-skew guard, GREATEST position on ties, sticky `is_deleted`/`is_completed`; `upsert_user_addons_batch(p_rows)` LWW incl. stale-delete protection; `pull_sync_bundle(...)` delta watermarks + tombstones. |
| Gift RPCs | `rpc_sync_my_gifts()`, `rpc_redeem_gift_code(p_raw_code)` (SHA-256 code hashing, reservation/max-uses/lifetime caps, client-matched error codes), `rpc_unbox_gift(p_grant_id)` (idempotent), `rpc_finalize_grant_choices(p_grant_id, p_selected_cosmetics)`, `rpc_list_bmac_supporters()`. |
| Edge Function | `mint-gift-receipt`: verifies the caller's Supabase Auth JWT (HS256 locally when `SUPABASE_JWT_SECRET` is set, else `/auth/v1/user`), derives `sub` only from the verified token (request body is never parsed for identity), signs `{v, kid, aud:"tavro", sub, ver, iat_ms, refresh_after_ms, exp_ms, active_grants}` with ES-256 over the payload string. |

## Free-tier compatibility

Tested against the official Free plan limits: 2 projects, 500 MB database,
5 GB egress + 5 GB cache, 50k MAU, 1 GB storage, 500k Edge Function
invocations/month, unlimited API requests. Notes:

- No paid services are introduced. The Edge Function only runs on
  entitlement version changes (the client probes versions first and tolerates
  mint failures), so invocation counts stay low.
- Free projects **pause after ~1 week of inactivity** — occasional use (or a
  scheduled dashboard visit) keeps the project awake.
- Free plan has **no automated backups**; `supabase db dump` is the manual
  escape hatch.
- Built-in SMTP is limited to team addresses; use a verified custom sender
  before launching public email authentication.

## Security invariants (do not regress)

- Service-role key and JWT secret exist only in function secrets — never in
  this repo, the app, or logs.
- Every private table is RLS-protected; the app relies on policies, not
  client-side filtering.
- Android stores Supabase session tokens AES-256-GCM encrypted via the
  Android Keystore (`v1.` blobs), migrates legacy plaintext passively, and
  never falls back to writing plaintext.
- `backup_rules.xml` / `data_extraction_rules.xml` exclude `datastore/`,
  `databases/`, and the Trakt/Simkl auth preference files from cloud backup
  and device transfer while keeping non-sensitive data backed up.

## Verification status

- SQL suite (schema/FK, RLS A-vs-B isolation, anonymous denial, sync RPC
  compatibility, gift RPC authorization/idempotency): **ALL PASSED** locally
  on PostgreSQL 16.2 (fresh + repeat runs) and in CI (postgres:16 service).
- Edge Function: `deno check` clean, 10/10 tests pass locally and in CI.
- Android: full `TAVRO CI` green with 992 unit tests (0 failures), including
  token-encryption, legacy-migration, and backup-rule tests.
- **Not yet verified:** deployment to a hosted project and end-to-end
  Google sign-in + sync on a physical device. That is the next step after the
  manual dashboard configuration above.
