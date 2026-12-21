-- ============================================================================
-- TAVRO Phase 1 — the four sync RPCs (exact client contracts)
-- Signatures/payloads verified against:
--   SupabaseRestClient.mergeUserSettingsEntries   -> merge_user_settings(p_incoming_settings)
--   SupabaseRestClient.upsertPlaybackBatch        -> upsert_playback_history_batch(p_rows)
--   SupabaseRestClient.upsertAddonsBatch          -> upsert_user_addons_batch(p_rows)
--   SupabaseRestClient.pullSyncBundle             -> pull_sync_bundle(p_playback_since,
--       p_watchlist_since, p_playlists_since, p_addons_since,
--       p_include_profiles, p_include_settings)
-- All four are `security invoker`: the caller's JWT + RLS (000002) enforce
-- isolation; the functions never trust a user_id from the payload.
-- Missing-function behavior: PostgREST answers 404/PGRST202 and the client
-- gracefully falls back to per-table REST (SupabaseRestClient.kt:666-668).
-- Idempotent: create or replace; grants are re-issuable.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1) merge_user_settings — per-key LWW on the embedded ts.
--    Partial updates only touch keys present in p_incoming_settings;
--    unrelated settings are never overwritten. Ties: incoming wins.
--    Payload shape pinned by CloudSettingEntry {val, ts}:
--      {"key": {"val": "value", "ts": 1765300000000}}
-- ---------------------------------------------------------------------------
create or replace function public.merge_user_settings(p_incoming_settings jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;
  if p_incoming_settings is null or jsonb_typeof(p_incoming_settings) <> 'object'
     or p_incoming_settings = '{}'::jsonb then
    return;
  end if;

  insert into public.user_settings (user_id, settings_json)
  values (v_uid, '{}'::jsonb)
  on conflict (user_id) do nothing;

  update public.user_settings u
  set settings_json = (
        select coalesce(jsonb_object_agg(k, v), '{}'::jsonb)
        from (
          select
            coalesce(s.k, i.k) as k,
            case
              when s.v is null then i.v                                 -- incoming only (new key)
              when i.v is null then s.v                                 -- stored only (untouched)
              when coalesce((i.v ->> 'ts')::bigint, 0)
                 >= coalesce((s.v ->> 'ts')::bigint, 0) then i.v        -- incoming newer or tie
              else s.v                                                  -- stored newer: keep
            end as v
          from jsonb_each(u.settings_json) as s(k, v)
          full outer join jsonb_each(p_incoming_settings) as i(k, v)
            on s.k = i.k
        ) merged(k, v)
      ),
      updated_at = now()
  where u.user_id = v_uid;
end;
$$;

-- ---------------------------------------------------------------------------
-- 2) upsert_playback_history_batch — server-clock arbitration + GREATEST
--    progress rules mirroring SyncEfficiencyPolicy.shouldApplyRemotePlayback:
--      * payload user_id is IGNORED (forced to auth.uid()) — a client can
--        never write another user's rows even before RLS rejects it;
--      * rows timestamped >5 min in the future are dropped (clock skew);
--      * newer last_watched_timestamp wins; equal timestamps keep the
--        furthest position (GREATEST); is_completed is never lost;
--      * stale devices cannot overwrite newer progress or resurrect
--        tombstones (older is_deleted ignored).
--    media_id stays opaque ("<base>::sN_eM" episode encoding is the
--    client's business; the upsert key never includes season/episode).
-- ---------------------------------------------------------------------------
create or replace function public.upsert_playback_history_batch(p_rows jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_now_ms bigint;
  r jsonb;
  v_profile text;
  v_provider text;
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;
  if p_rows is null or jsonb_typeof(p_rows) <> 'array' then
    return;
  end if;
  v_now_ms := (extract(epoch from now()) * 1000)::bigint;

  for r in select * from jsonb_array_elements(p_rows) loop
    if (r ->> 'last_watched_timestamp')::bigint is null
       or (r ->> 'last_watched_timestamp')::bigint > v_now_ms + 300000 then
      continue; -- clock skew guard: refuse future-stamped rows
    end if;

    v_profile := coalesce(nullif(trim(coalesce(r ->> 'profile_id', '')), ''), 'default_user');
    if v_profile = 'primary_profile' then
      v_profile := 'default_user';
    end if;
    v_provider := coalesce(nullif(lower(trim(coalesce(r ->> 'provider', ''))), ''), 'default');

    insert into public.playback_history as p (
      user_id, profile_id, provider, media_id, title, episode_title,
      season_number, episode_number, poster_url, backdrop_url,
      current_position_ms, duration_ms, is_completed, is_dismissed,
      is_deleted, media_type, episode_data, last_watched_timestamp
    ) values (
      v_uid,
      v_profile,
      v_provider,
      r ->> 'media_id',
      r ->> 'title',
      r ->> 'episode_title',
      nullif(r ->> 'season_number', '')::integer,
      nullif(r ->> 'episode_number', '')::integer,
      r ->> 'poster_url',
      r ->> 'backdrop_url',
      coalesce((r ->> 'current_position_ms')::bigint, 0),
      coalesce((r ->> 'duration_ms')::bigint, 0),
      coalesce((r ->> 'is_completed')::boolean, false),
      coalesce((r ->> 'is_dismissed')::boolean, false),
      coalesce((r ->> 'is_deleted')::boolean, false),
      coalesce(nullif(r ->> 'media_type', ''), 'MOVIE'),
      r ->> 'episode_data',
      coalesce((r ->> 'last_watched_timestamp')::bigint, 0)
    )
    on conflict (user_id, profile_id, provider, media_id) do update set
      title = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.title, p.title)
        else p.title end,
      episode_title = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.episode_title, p.episode_title)
        else p.episode_title end,
      season_number = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.season_number, p.season_number)
        else p.season_number end,
      episode_number = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.episode_number, p.episode_number)
        else p.episode_number end,
      poster_url = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.poster_url, p.poster_url)
        else p.poster_url end,
      backdrop_url = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.backdrop_url, p.backdrop_url)
        else p.backdrop_url end,
      current_position_ms = case
        when excluded.last_watched_timestamp > p.last_watched_timestamp
          then excluded.current_position_ms
        when excluded.last_watched_timestamp = p.last_watched_timestamp
          then greatest(p.current_position_ms, excluded.current_position_ms)
        else p.current_position_ms end,
      duration_ms = greatest(p.duration_ms, excluded.duration_ms),
      is_completed = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then (p.is_completed or excluded.is_completed)   -- completed state is sticky
        else p.is_completed end,
      is_dismissed = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then excluded.is_dismissed
        else p.is_dismissed end,
      is_deleted = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then excluded.is_deleted                          -- tombstones propagate forward only
        else p.is_deleted end,
      media_type = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then excluded.media_type
        else p.media_type end,
      episode_data = case
        when excluded.last_watched_timestamp >= p.last_watched_timestamp
          then coalesce(excluded.episode_data, p.episode_data)
        else p.episode_data end,
      last_watched_timestamp = greatest(p.last_watched_timestamp, excluded.last_watched_timestamp);
  end loop;
end;
$$;

-- ---------------------------------------------------------------------------
-- 3) upsert_user_addons_batch — LWW on client_updated_at_ms.
--    Stale rows (including stale deletions) can never clobber newer state;
--    duplicate pushes of the same row are idempotent (client dedupes first:
--    SupabaseRestClient.upsertAddonsBatch groups by user::manifest_url).
-- ---------------------------------------------------------------------------
create or replace function public.upsert_user_addons_batch(p_rows jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  r jsonb;
  v_type text;
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;
  if p_rows is null or jsonb_typeof(p_rows) <> 'array' then
    return;
  end if;

  for r in select * from jsonb_array_elements(p_rows) loop
    v_type := coalesce(nullif(lower(trim(coalesce(r ->> 'addon_type', ''))), ''), 'stremio');
    if v_type not in ('stremio', 'js_repo') then
      v_type := 'stremio';
    end if;

    insert into public.user_addons as a (
      user_id, manifest_url, addon_type, name, is_deleted, client_updated_at_ms
    ) values (
      v_uid,
      r ->> 'manifest_url',
      v_type,
      r ->> 'name',
      coalesce((r ->> 'is_deleted')::boolean, false),
      coalesce((r ->> 'client_updated_at_ms')::bigint, 0)
    )
    on conflict (user_id, manifest_url) do update set
      addon_type = case
        when excluded.client_updated_at_ms >= a.client_updated_at_ms then excluded.addon_type
        else a.addon_type end,
      name = case
        when excluded.client_updated_at_ms >= a.client_updated_at_ms
          then coalesce(excluded.name, a.name)
        else a.name end,
      is_deleted = case
        when excluded.client_updated_at_ms >= a.client_updated_at_ms then excluded.is_deleted
        else a.is_deleted end,
      client_updated_at_ms = greatest(a.client_updated_at_ms, excluded.client_updated_at_ms);
  end loop;
end;
$$;

-- ---------------------------------------------------------------------------
-- 4) pull_sync_bundle — single-RPC delta pull.
--    Return keys are pinned by CloudSyncBundle (SupabaseModels.kt:187-194):
--      {profiles, settings, addons, playback, watchlist, playlists}
--    Delta contract: rows with updated_at > <domain>_since (ISO watermark the
--    client stored from a previous pull/push). Null watermark = full domain.
--    Tombstones (is_deleted=true) flow through automatically because the
--    delete bumps updated_at (000001 trigger).
--    security invoker + RLS = per-user isolation by construction.
-- ---------------------------------------------------------------------------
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
    'profiles',
      case when coalesce(p_include_profiles, false) then
        coalesce(
          (select jsonb_agg(to_jsonb(p)) from public.profiles p
            where p.user_id = auth.uid()),
          '[]'::jsonb)
      else '[]'::jsonb end,
    'settings',
      case when coalesce(p_include_settings, false) then
        coalesce(
          (select to_jsonb(s) from public.user_settings s
            where s.user_id = auth.uid()),
          'null'::jsonb)
      else 'null'::jsonb end,
    'addons',
      coalesce(
        (select jsonb_agg(to_jsonb(a)) from public.user_addons a
          where a.user_id = auth.uid()
            and (p_addons_since is null or a.updated_at > p_addons_since)),
        '[]'::jsonb),
    'playback',
      coalesce(
        (select jsonb_agg(to_jsonb(b)) from public.playback_history b
          where b.user_id = auth.uid()
            and (p_playback_since is null or b.updated_at > p_playback_since)),
        '[]'::jsonb),
    'watchlist',
      coalesce(
        (select jsonb_agg(to_jsonb(w)) from public.watchlist w
          where w.user_id = auth.uid()
            and (p_watchlist_since is null or w.updated_at > p_watchlist_since)),
        '[]'::jsonb),
    'playlists',
      coalesce(
        (select jsonb_agg(to_jsonb(l)) from public.user_playlists l
          where l.user_id = auth.uid()
            and (p_playlists_since is null or l.updated_at > p_playlists_since)),
        '[]'::jsonb)
  );
$$;

-- ---------------------------------------------------------------------------
-- Execute grants: the app always calls RPCs with a user JWT
-- (buildAuthorizedRequest throws GOOGLE_SIGNIN_REQUIRED without one).
-- Revoke PUBLIC/anon defaults so no RPC is reachable anonymously.
-- NOTE: revoke/grant statements must repeat the FULL argument list.
-- ---------------------------------------------------------------------------
revoke execute on function public.merge_user_settings(jsonb) from public, anon;
revoke execute on function public.upsert_playback_history_batch(jsonb) from public, anon;
revoke execute on function public.upsert_user_addons_batch(jsonb) from public, anon;
revoke execute on function public.pull_sync_bundle(timestamptz, timestamptz, timestamptz, timestamptz, boolean, boolean) from public, anon;
grant execute on function public.merge_user_settings(jsonb) to authenticated;
grant execute on function public.upsert_playback_history_batch(jsonb) to authenticated;
grant execute on function public.upsert_user_addons_batch(jsonb) to authenticated;
grant execute on function public.pull_sync_bundle(timestamptz, timestamptz, timestamptz, timestamptz, boolean, boolean) to authenticated;
