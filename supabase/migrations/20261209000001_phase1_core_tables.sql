-- ============================================================================
-- TAVRO Phase 1 — core tables (client-contract exact)
-- Contract sources (verified 2026-12-09):
--   core/src/main/java/com/tavro/core/sync/supabase/SupabaseModels.kt  (columns/types)
--   core/src/main/java/com/tavro/core/sync/supabase/SupabaseRestClient.kt (on_conflict keys,
--       select projections, delta param `updated_at=gt.<watermark>`)
--   app/src/main/java/com/tavro/data/sync/supabase/SupabaseSyncManager.kt (push order:
--       profiles first — child FKs depend on it; encodeCloudPlaybackMediaId makes media_id opaque)
-- Idempotent: safe to run repeatedly on a fresh project. Never drops or rewrites data.
-- Applied order: 000001 core tables → 000002 RLS → 000003 sync RPCs → 000004 gifts.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1) profiles — push order guarantees this row exists before child-table pushes
--    (SupabaseSyncManager.syncPlaybackDirty / syncAll PHASE 3 push profiles first)
-- ---------------------------------------------------------------------------
create table if not exists public.profiles (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null,
  name                 text not null default 'Primary',
  profile_type         text not null default 'STANDARD',
  avatar_id            text not null default 'default1',
  custom_avatar_url    text,
  pin_hash             text,
  pin_salt             text,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  equipped_cosmetics   jsonb not null default '{}'::jsonb,
  updated_at           timestamptz not null default now(),
  primary key (user_id, profile_id)
);

-- ---------------------------------------------------------------------------
-- 2) user_accounts — on_conflict=user_id (SupabaseRestClient.upsertAccount);
--    entitlement_version is the gift client's cheap version probe
--    (SupabaseGiftClient.fetchAccountEntitlementVersion)
-- ---------------------------------------------------------------------------
create table if not exists public.user_accounts (
  user_id              uuid primary key references auth.users (id) on delete cascade,
  email                text,
  display_name         text,
  avatar_url           text,
  active_profile_id    text not null default 'default_user',
  entitlement_version  integer not null default 0,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- 3) user_settings — per-USER (pull: ?user_id=eq.&limit=1; push: merge RPC only)
--    settings_json shape pinned by CloudSettingEntry {val, ts}:
--      {"some_key": {"val": "...", "ts": 1765300000000}}
-- ---------------------------------------------------------------------------
create table if not exists public.user_settings (
  user_id        uuid primary key references auth.users (id) on delete cascade,
  settings_json  jsonb not null default '{}'::jsonb,
  schema_version integer not null default 1,
  updated_at     timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- 4) playback_history
--    on_conflict = user_id,profile_id,provider,media_id
--    (SupabaseRestClient.upsertPlaybackBatch REST fallback URL).
--    media_id is OPAQUE: the client encodes episodes as "<base>::sN_eM"
--    (SupabaseSyncManager.encodeCloudPlaybackMediaId:1403). Never parse it
--    server-side and never add season/episode to the upsert key.
--    last_watched_timestamp (client clock, ms) is the conflict arbiter.
-- ---------------------------------------------------------------------------
create table if not exists public.playback_history (
  user_id                uuid not null references auth.users (id) on delete cascade,
  profile_id             text not null default 'default_user',
  provider               text not null default 'default',
  media_id               text not null,
  title                  text,
  episode_title          text,
  season_number          integer,
  episode_number         integer,
  poster_url             text,
  backdrop_url           text,
  current_position_ms    bigint not null default 0,
  duration_ms            bigint not null default 0,
  is_completed           boolean not null default false,
  is_dismissed           boolean not null default false,
  is_deleted             boolean not null default false,
  media_type             text not null default 'MOVIE',
  episode_data           text,
  last_watched_timestamp bigint not null default 0,
  updated_at             timestamptz not null default now(),
  primary key (user_id, profile_id, provider, media_id),
  foreign key (user_id, profile_id)
    references public.profiles (user_id, profile_id) on delete cascade
);

-- ---------------------------------------------------------------------------
-- 5) watchlist — on_conflict = user_id,profile_id,media_id
--    status: TO_BE_WATCHED | WATCHING | COMPLETED (client enum, opaque string)
-- ---------------------------------------------------------------------------
create table if not exists public.watchlist (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null default 'default_user',
  media_id             text not null,
  title                text,
  poster_url           text,
  backdrop_url         text,
  media_type           text not null default 'MOVIE',
  rating               double precision,
  release_year         integer,
  status               text not null default 'TO_BE_WATCHED',
  added_timestamp      bigint not null default 0,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now(),
  primary key (user_id, profile_id, media_id),
  foreign key (user_id, profile_id)
    references public.profiles (user_id, profile_id) on delete cascade
);

-- ---------------------------------------------------------------------------
-- 6) user_playlists — the audited "collections" table.
--    The client upserts whole playlist rows (on_conflict=user_id,profile_id,playlist_id)
--    with items embedded as items_json; a normalized collection_items table would
--    break the contract, so collection items intentionally live inside items_json.
-- ---------------------------------------------------------------------------
create table if not exists public.user_playlists (
  user_id              uuid not null references auth.users (id) on delete cascade,
  profile_id           text not null default 'default_user',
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
  foreign key (user_id, profile_id)
    references public.profiles (user_id, profile_id) on delete cascade
);

-- ---------------------------------------------------------------------------
-- 7) user_addons — on_conflict = user_id,manifest_url
--    (FK only to auth.users: addon pushes are not preceded by an account
--     upsert in every path, so an accounts FK would create false failures)
-- ---------------------------------------------------------------------------
create table if not exists public.user_addons (
  user_id              uuid not null references auth.users (id) on delete cascade,
  manifest_url         text not null,
  addon_type           text not null default 'stremio',
  name                 text,
  is_deleted           boolean not null default false,
  client_updated_at_ms bigint not null default 0,
  updated_at           timestamptz not null default now(),
  primary key (user_id, manifest_url)
);

-- ---------------------------------------------------------------------------
-- 8) cosmetic_catalog_items — shared read-only catalog
--    (SupabaseGiftClient.fetchCosmeticCatalog: ?is_active=eq.true&select=...)
-- ---------------------------------------------------------------------------
create table if not exists public.cosmetic_catalog_items (
  id                   uuid primary key default gen_random_uuid(),
  slot                 text not null,
  cosmetic_key         text not null unique,
  label                text not null,
  art_url              text,
  thumbnail_url        text,
  exclusive_per_profile boolean not null default true,
  is_active            boolean not null default true
);

-- ---------------------------------------------------------------------------
-- updated_at maintenance — the client NEVER sends updated_at
-- (SupabaseRestClient.normalizePostgrestObject strips it); delta pulls and
-- all four watermarks read this column, so the server must maintain it.
-- ---------------------------------------------------------------------------
create or replace function public.tavro_set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists trg_profiles_updated on public.profiles;
create trigger trg_profiles_updated
  before update on public.profiles
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_user_accounts_updated on public.user_accounts;
create trigger trg_user_accounts_updated
  before update on public.user_accounts
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_user_settings_updated on public.user_settings;
create trigger trg_user_settings_updated
  before update on public.user_settings
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_playback_history_updated on public.playback_history;
create trigger trg_playback_history_updated
  before update on public.playback_history
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_watchlist_updated on public.watchlist;
create trigger trg_watchlist_updated
  before update on public.watchlist
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_user_playlists_updated on public.user_playlists;
create trigger trg_user_playlists_updated
  before update on public.user_playlists
  for each row execute function public.tavro_set_updated_at();

drop trigger if exists trg_user_addons_updated on public.user_addons;
create trigger trg_user_addons_updated
  before update on public.user_addons
  for each row execute function public.tavro_set_updated_at();

-- ---------------------------------------------------------------------------
-- Delta-pull indexes: every watermark query filters (user_id, updated_at)
-- ---------------------------------------------------------------------------
create index if not exists idx_playback_history_user_updated
  on public.playback_history (user_id, updated_at);
create index if not exists idx_watchlist_user_updated
  on public.watchlist (user_id, updated_at);
create index if not exists idx_user_playlists_user_updated
  on public.user_playlists (user_id, updated_at);
create index if not exists idx_user_addons_user_updated
  on public.user_addons (user_id, updated_at);
create index if not exists idx_profiles_user_updated
  on public.profiles (user_id, updated_at);

-- ---------------------------------------------------------------------------
-- Grants: authenticated only. anon gets NOTHING (the publishable/anon key
-- ships inside the APK, so zero table privileges for anon is the outer layer;
-- RLS is the inner layer — see 000002).
-- ---------------------------------------------------------------------------
grant usage on schema public to authenticated;
grant select, insert, update, delete on
  public.profiles, public.user_accounts, public.user_settings,
  public.playback_history, public.watchlist, public.user_playlists,
  public.user_addons
  to authenticated;
grant select on public.cosmetic_catalog_items to authenticated;
revoke all on
  public.profiles, public.user_accounts, public.user_settings,
  public.playback_history, public.watchlist, public.user_playlists,
  public.user_addons, public.cosmetic_catalog_items
  from anon;
