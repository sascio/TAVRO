-- ============================================================================
-- TAVRO test 03 — the four sync RPCs against the exact Android client contract.
-- Covers: settings merge (partial + LWW + unrelated preserved), playback batch
-- (insert / stale-blocked / newer-wins / GREATEST position / completed sticky /
-- tombstones forward-only / clock-skew guard / forced ownership / duplicate
-- idempotency), addons batch (LWW + delete protection), pull_sync_bundle
-- (key shape, per-user isolation, delta watermarks, tombstone propagation,
-- include flags), and anonymous execute denial.
-- ============================================================================
\set ON_ERROR_STOP on

-- ===========================================================================
-- S1: merge_user_settings — partial updates, per-key LWW, unrelated preserved.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

select public.merge_user_settings('{"alpha":{"val":"1","ts":100},"beta":{"val":"2","ts":100}}'::jsonb);

do $$
declare v jsonb;
begin
  select settings_json into v from public.user_settings where user_id = auth.uid();
  if v -> 'alpha' ->> 'val' <> '1' or v -> 'beta' ->> 'val' <> '2' then
    raise exception 'RPC_FAIL: initial merge missing keys: %', v;
  end if;
  if v -> 'k' is null then
    raise exception 'RPC_FAIL: unrelated pre-existing key k was dropped';
  end if;
end $$;

select public.merge_user_settings('{"alpha":{"val":"2","ts":200},"gamma":{"val":"3","ts":50}}'::jsonb);

do $$
declare v jsonb;
begin
  select settings_json into v from public.user_settings where user_id = auth.uid();
  if v -> 'alpha' ->> 'val' <> '2' then
    raise exception 'RPC_FAIL: newer incoming value not applied: %', v;
  end if;
  if (v -> 'alpha' ->> 'ts')::bigint <> 200 then
    raise exception 'RPC_FAIL: incoming ts not stored: %', v;
  end if;
  if v -> 'beta' ->> 'val' <> '2' then
    raise exception 'RPC_FAIL: partial merge touched unrelated key beta: %', v;
  end if;
  if v -> 'gamma' ->> 'val' <> '3' then
    raise exception 'RPC_FAIL: new key gamma missing: %', v;
  end if;
  if v -> 'k' is null then
    raise exception 'RPC_FAIL: key k dropped by partial merge';
  end if;
end $$;

-- Stale incoming value must NOT clobber the newer stored value.
select public.merge_user_settings('{"alpha":{"val":"stale","ts":50}}'::jsonb);
do $$
declare v jsonb;
begin
  select settings_json into v from public.user_settings where user_id = auth.uid();
  if v -> 'alpha' ->> 'val' <> '2' then
    raise exception 'RPC_FAIL: stale settings value overwrote newer one: %', v;
  end if;
end $$;

-- Tie on ts: incoming wins (deterministic).
select public.merge_user_settings('{"alpha":{"val":"tie","ts":200}}'::jsonb);
do $$
declare v jsonb;
begin
  select settings_json into v from public.user_settings where user_id = auth.uid();
  if v -> 'alpha' ->> 'val' <> 'tie' then
    raise exception 'RPC_FAIL: tie-break did not prefer incoming: %', v;
  end if;
end $$;

-- Empty payload is a no-op (client skips empty maps; server must not error).
select public.merge_user_settings('{}'::jsonb);
select public.merge_user_settings(null);

-- ===========================================================================
-- S2: upsert_playback_history_batch.
-- ===========================================================================
-- Fresh row.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user',
  'provider', 'default',
  'media_id', 'rpc_probe',
  'title', 'RPC Probe',
  'current_position_ms', 500,
  'duration_ms', 10000,
  'is_completed', false,
  'is_dismissed', false,
  'is_deleted', false,
  'media_type', 'MOVIE',
  'last_watched_timestamp', 1000
)));

do $$
declare r record;
begin
  select * into r from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_probe';
  if not found or r.current_position_ms <> 500 or r.last_watched_timestamp <> 1000 then
    raise exception 'RPC_FAIL: fresh playback insert wrong: %', row_to_json(r);
  end if;
end $$;

-- The acknowledgement RPC returns only accepted normalized keys, while
-- preserving the existing endpoint for previously installed Android builds.
do $$
declare fresh jsonb; stale jsonb;
begin
  fresh := public.upsert_playback_history_batch_ack(jsonb_build_array(jsonb_build_object(
    'profile_id', 'primary_profile', 'provider', 'DEFAULT',
    'media_id', 'ack_probe', 'title', 'Ack Probe',
    'current_position_ms', 500, 'last_watched_timestamp', 1000
  )));
  stale := public.upsert_playback_history_batch_ack(jsonb_build_array(jsonb_build_object(
    'profile_id', 'default_user', 'provider', 'default',
    'media_id', 'ack_probe', 'title', 'Ack Probe',
    'current_position_ms', 900, 'last_watched_timestamp', 500
  )));
  if fresh <> '["default_user|default|ack_probe"]'::jsonb or stale <> '[]'::jsonb then
    raise exception 'RPC_FAIL: incorrect acknowledgements fresh=% stale=%', fresh, stale;
  end if;
  -- No impact to the remaining fixture assertions.
  delete from public.playback_history where user_id = auth.uid() and media_id = 'ack_probe';
end $$;

-- Stale push (older ts) must not move position or timestamp.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 99999, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 500
)));
do $$
declare r record;
begin
  select * into r from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_probe';
  if r.current_position_ms <> 500 or r.last_watched_timestamp <> 1000 then
    raise exception 'RPC_FAIL: stale push overwrote newer progress: %', row_to_json(r);
  end if;
end $$;

-- Newer push wins.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 700, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 2000
)));
-- Equal ts with larger position: GREATEST applies.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 900, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 2000
)));
do $$
declare r record;
begin
  select * into r from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_probe';
  if r.current_position_ms <> 900 or r.last_watched_timestamp <> 2000 then
    raise exception 'RPC_FAIL: newer/GREATEST rules wrong: %', row_to_json(r);
  end if;
end $$;

-- Completed state is sticky across a newer non-completed push.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_done', 'title', 'Done',
  'current_position_ms', 100, 'duration_ms', 100,
  'is_completed', true, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 1000
)));
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_done', 'title', 'Done',
  'current_position_ms', 50, 'duration_ms', 100,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 2000
)));
do $$
declare r record;
begin
  select * into r from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_done';
  if r.is_completed <> true then
    raise exception 'RPC_FAIL: completed state lost on newer push: %', row_to_json(r);
  end if;
  -- Position follows the newer timestamp (audit §J.5 reference SQL mirrors
  -- SyncEfficiencyPolicy: incoming wins when ts is strictly newer; GREATEST
  -- only applies on EQUAL ts). The completed flag stays sticky either way.
  if r.current_position_ms <> 50 then
    raise exception 'RPC_FAIL: newer push should carry its own position: %', row_to_json(r);
  end if;
end $$;

-- Tombstone propagates forward; a STALE non-delete cannot resurrect it.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 900, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', true,
  'media_type', 'MOVIE', 'last_watched_timestamp', 3000
)));
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 10, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 1500
)));
do $$
declare r record;
begin
  select * into r from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_probe';
  if r.is_deleted <> true then
    raise exception 'RPC_FAIL: stale push resurrected a tombstoned row: %', row_to_json(r);
  end if;
end $$;

-- Clock-skew guard: rows stamped >5 min in the future are dropped.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_future', 'title', 'Future',
  'current_position_ms', 1, 'duration_ms', 1,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE',
  'last_watched_timestamp', (extract(epoch from now()) * 1000)::bigint + 600000
)));
do $$
declare c int;
begin
  select count(*) into c from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_future';
  if c <> 0 then
    raise exception 'RPC_FAIL: future-stamped (skewed) row was inserted';
  end if;
end $$;

-- Duplicate push of identical row: still exactly one row.
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_dup', 'title', 'Dup',
  'current_position_ms', 1, 'duration_ms', 2,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 100
)));
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_dup', 'title', 'Dup',
  'current_position_ms', 1, 'duration_ms', 2,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 100
)));
do $$
declare c int;
begin
  select count(*) into c from public.playback_history
   where user_id = auth.uid() and media_id = 'rpc_dup';
  if c <> 1 then
    raise exception 'RPC_FAIL: duplicate push produced % rows', c;
  end if;
end $$;

-- ===========================================================================
-- S2b: forged user_id in the payload is IGNORED — rows land on auth.uid().
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000002', false);
set role authenticated;

select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000001',   -- forged: claims to be A
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'spoof_probe', 'title', 'Spoof',
  'current_position_ms', 1, 'duration_ms', 1,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 100
)));
do $$
declare c int;
begin
  select count(*) into c from public.playback_history
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001' and media_id = 'spoof_probe';
  if c <> 0 then
    raise exception 'RPC_FAIL: forged user_id wrote into victim''s rows';
  end if;
  select count(*) into c from public.playback_history
   where user_id = auth.uid() and media_id = 'spoof_probe';
  if c <> 1 then
    raise exception 'RPC_FAIL: forged payload did not land on caller (got %)', c;
  end if;
end $$;

-- ===========================================================================
-- S3: upsert_user_addons_batch — LWW + deletion protection + idempotency.
-- ===========================================================================
select public.upsert_user_addons_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000002',
  'manifest_url', 'https://rpc.test/manifest.json',
  'addon_type', 'stremio',
  'name', 'RPC Addon',
  'is_deleted', false,
  'client_updated_at_ms', 100
)));
-- Stale delete attempt: ignored entirely.
select public.upsert_user_addons_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000002',
  'manifest_url', 'https://rpc.test/manifest.json',
  'addon_type', 'stremio',
  'name', 'Stale',
  'is_deleted', true,
  'client_updated_at_ms', 50
)));
do $$
declare r record;
begin
  select * into r from public.user_addons
   where user_id = auth.uid() and manifest_url = 'https://rpc.test/manifest.json';
  if not found or r.is_deleted or r.name <> 'RPC Addon' or r.client_updated_at_ms <> 100 then
    raise exception 'RPC_FAIL: stale addon delete applied: %', row_to_json(r);
  end if;
end $$;
-- Newer delete: applied.
select public.upsert_user_addons_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000002',
  'manifest_url', 'https://rpc.test/manifest.json',
  'addon_type', 'stremio',
  'name', 'RPC Addon',
  'is_deleted', true,
  'client_updated_at_ms', 200
)));
do $$
declare r record;
begin
  select * into r from public.user_addons
   where user_id = auth.uid() and manifest_url = 'https://rpc.test/manifest.json';
  if not r.is_deleted or r.client_updated_at_ms <> 200 then
    raise exception 'RPC_FAIL: newer addon delete not applied: %', row_to_json(r);
  end if;
end $$;

-- ===========================================================================
-- S4: pull_sync_bundle — shape, isolation, delta, tombstones, flags.
-- ===========================================================================
do $$
declare
  b jsonb;
  c_bundle int;
  c_table int;
begin
  b := public.pull_sync_bundle();
  if jsonb_typeof(b) <> 'object'
     or not (b ? 'profiles') or not (b ? 'settings') or not (b ? 'addons')
     or not (b ? 'playback') or not (b ? 'watchlist') or not (b ? 'playlists') then
    raise exception 'RPC_FAIL: bundle missing contract keys: %', b;
  end if;

  select count(*) into c_table from public.playback_history where user_id = auth.uid();
  select jsonb_array_length(b -> 'playback') into c_bundle;
  if c_bundle <> c_table then
    raise exception 'RPC_FAIL: bundle playback % != table %', c_bundle, c_table;
  end if;

  select count(*) into c_table from public.watchlist where user_id = auth.uid();
  select jsonb_array_length(b -> 'watchlist') into c_bundle;
  if c_bundle <> c_table then
    raise exception 'RPC_FAIL: bundle watchlist % != table %', c_bundle, c_table;
  end if;

  select jsonb_array_length(b -> 'profiles') into c_bundle;
  if c_bundle <> 1 then
    raise exception 'RPC_FAIL: bundle profiles % != 1', c_bundle;
  end if;
  if jsonb_typeof(b -> 'settings') <> 'object' then
    raise exception 'RPC_FAIL: settings should be an object for this user: %', b;
  end if;
  if (b -> 'profiles' -> 0 ->> 'user_id') <> auth.uid()::text then
    raise exception 'RPC_FAIL: bundle leaked another user''s profile: %', b;
  end if;
end $$;

-- Delta: capture the freshest watermark across ALL of the caller's playback
-- rows (max(updated_at)), then update one row in a LATER transaction so the
-- strict `updated_at > watermark` comparison selects exactly that row.
do $$
declare v timestamptz;
begin
  select max(updated_at) into v from public.playback_history
   where user_id = auth.uid();
  create temporary table if not exists _tavro_wm (ts timestamptz);
  truncate _tavro_wm;
  insert into _tavro_wm values (v);
end $$;

select pg_sleep(0.02);

select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000002',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe Updated',
  'current_position_ms', 1234, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', false,
  'media_type', 'MOVIE', 'last_watched_timestamp', 9000
)));

do $$
declare
  b jsonb;
  wm timestamptz;
begin
  select ts into wm from _tavro_wm;
  b := public.pull_sync_bundle(p_playback_since => wm);
  if jsonb_array_length(b -> 'playback') <> 1
     or (b -> 'playback' -> 0 ->> 'media_id') <> 'rpc_probe' then
    raise exception 'RPC_FAIL: delta pull wrong (expected only rpc_probe): %', b;
  end if;
  if (b -> 'playback' -> 0 ->> 'current_position_ms') <> '1234' then
    raise exception 'RPC_FAIL: delta row not fresh: %', b;
  end if;
end $$;

-- Tombstone flows through the delta (the delete bumps updated_at, so the
-- tombstoned row must appear with is_deleted=true for other devices).
select public.upsert_playback_history_batch(jsonb_build_array(jsonb_build_object(
  'user_id', 'aaaaaaaa-0000-4000-8000-000000000002',
  'profile_id', 'default_user', 'provider', 'default',
  'media_id', 'rpc_probe', 'title', 'RPC Probe',
  'current_position_ms', 1234, 'duration_ms', 10000,
  'is_completed', false, 'is_dismissed', false, 'is_deleted', true,
  'media_type', 'MOVIE', 'last_watched_timestamp', 9500
)));
do $$
declare b jsonb;
begin
  b := public.pull_sync_bundle(p_playback_since => (select ts from _tavro_wm));
  if jsonb_array_length(b -> 'playback') < 1
     or not exists (
       select 1 from jsonb_array_elements(b -> 'playback') e
        where e ->> 'media_id' = 'rpc_probe' and (e ->> 'is_deleted')::boolean = true
     ) then
    raise exception 'RPC_FAIL: tombstone missing from delta bundle: %', b;
  end if;
end $$;

-- Include flags.
do $$
declare b jsonb;
begin
  b := public.pull_sync_bundle(p_include_profiles => false, p_include_settings => false);
  if jsonb_array_length(b -> 'profiles') <> 0 then
    raise exception 'RPC_FAIL: p_include_profiles=false returned profiles: %', b;
  end if;
  if jsonb_typeof(b -> 'settings') <> 'null' then
    raise exception 'RPC_FAIL: p_include_settings=false returned settings: %', b;
  end if;
end $$;

-- Per-user isolation: B's bundle never contains A's rows.
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000002', false);
set role authenticated;
do $$
declare b jsonb; c_bundle int; c_table int;
begin
  b := public.pull_sync_bundle();
  select count(*) into c_table from public.playback_history where user_id = auth.uid();
  select jsonb_array_length(b -> 'playback') into c_bundle;
  if c_bundle <> c_table then
    raise exception 'RPC_FAIL: B bundle playback % != table %', c_bundle, c_table;
  end if;
  if exists (
    select 1 from jsonb_array_elements(b -> 'profiles') e
     where e ->> 'user_id' = 'aaaaaaaa-0000-4000-8000-000000000001'
  ) then
    raise exception 'RPC_FAIL: B bundle contains A''s profiles';
  end if;
end $$;

-- ===========================================================================
-- S5: anonymous execute denial for sync RPCs.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', '', false);
set role anon;
do $$
begin
  begin
    perform public.upsert_playback_history_batch('[]'::jsonb);
    raise exception 'RPC_FAIL: anon executed upsert_playback_history_batch';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.upsert_user_addons_batch('[]'::jsonb);
    raise exception 'RPC_FAIL: anon executed upsert_user_addons_batch';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.merge_user_settings('{}'::jsonb);
    raise exception 'RPC_FAIL: anon executed merge_user_settings';
  exception when insufficient_privilege then
    null;
  end;
end $$;

reset role;
select set_config('request.jwt.claim.sub', '', false);

\echo 'test_03_sync_rpcs: PASS'
