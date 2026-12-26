-- ============================================================================
-- TAVRO test 02 — Row Level Security isolation.
-- Proves, at the database layer:
--   * User A sees exactly their own rows and nobody else's (SELECT)
--   * User B cannot UPDATE or DELETE User A's rows (0 rows affected)
--   * User B cannot INSERT rows owned by User A (WITH CHECK rejection)
--   * Unauthenticated (anon) role has zero access: no table reads, no RPCs
--   * Shared catalog: authenticated sees active rows read-only, no writes
-- Runs as postgres between role switches (RESET ROLE before every SET ROLE).
-- ============================================================================
\set ON_ERROR_STOP on

-- ---------------------------------------------------------------------------
-- Seed both users' data as table owner (RLS does not apply to owner).
-- ---------------------------------------------------------------------------
insert into auth.users (id, email) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'a@tavro.test'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'b@tavro.test')
on conflict (id) do nothing;

insert into public.profiles (user_id, profile_id, name) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'A Primary'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'default_user', 'B Primary')
on conflict (user_id, profile_id) do nothing;

insert into public.user_accounts (user_id, email, active_profile_id) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'a@tavro.test', 'default_user'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'b@tavro.test', 'default_user')
on conflict (user_id) do nothing;

insert into public.user_settings (user_id, settings_json) values
  ('aaaaaaaa-0000-4000-8000-000000000001', '{"k":{"val":"a","ts":1}}'::jsonb),
  ('aaaaaaaa-0000-4000-8000-000000000002', '{"k":{"val":"b","ts":1}}'::jsonb)
on conflict (user_id) do nothing;

insert into public.playback_history
  (user_id, profile_id, provider, media_id, title, last_watched_timestamp)
values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'default', 'rls_probe', 'A Ep', 100),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'default_user', 'default', 'rls_probe', 'B Ep', 100)
on conflict (user_id, profile_id, provider, media_id) do nothing;

insert into public.watchlist (user_id, profile_id, media_id, title) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'rls_probe', 'A Mov'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'default_user', 'rls_probe', 'B Mov')
on conflict (user_id, profile_id, media_id) do nothing;

insert into public.user_playlists (user_id, profile_id, playlist_id, title) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'pl1', 'A List'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'default_user', 'pl1', 'B List')
on conflict (user_id, profile_id, playlist_id) do nothing;

insert into public.user_addons (user_id, manifest_url, name) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'https://a.test/manifest.json', 'A Addon'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'https://b.test/manifest.json', 'B Addon')
on conflict (user_id, manifest_url) do nothing;

insert into public.cosmetic_catalog_items (slot, cosmetic_key, label, is_active) values
  ('frame', 'active_frame', 'Active Frame', true),
  ('frame', 'hidden_frame', 'Hidden Frame', false);

-- Expected row counts per user in this file:
--   A: profiles 1, playback 2 (tt1::s1_e2 + rls_probe), watchlist 2
--      (trigger_probe + rls_probe), settings 1, playlists 1, addons 1, accounts 1
--   B: profiles 1, playback 1, watchlist 1, settings 1, playlists 1, addons 1, accounts 1

-- ===========================================================================
-- Scenario 1: authenticated as A — sees ONLY A's rows.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

do $$
declare c int;
begin
  select count(*) into c from public.profiles;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % profiles (expected 1)', c; end if;
  select count(*) into c from public.playback_history;
  if c <> 2 then raise exception 'RLS_FAIL: A sees % playback rows (expected 2)', c; end if;
  select count(*) into c from public.watchlist;
  if c <> 2 then raise exception 'RLS_FAIL: A sees % watchlist rows (expected 2)', c; end if;
  select count(*) into c from public.user_settings;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % settings rows (expected 1)', c; end if;
  select count(*) into c from public.user_playlists;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % playlists (expected 1)', c; end if;
  select count(*) into c from public.user_addons;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % addons (expected 1)', c; end if;
  select count(*) into c from public.user_accounts;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % accounts (expected 1)', c; end if;
  if exists (select 1 from public.profiles where user_id <> auth.uid()) then
    raise exception 'RLS_FAIL: A can see another user''s profile row';
  end if;
end $$;

-- ===========================================================================
-- Scenario 2: authenticated as B — CANNOT read, update, delete, or fake-insert
-- User A's rows.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000002', false);
set role authenticated;

-- SELECT A's rows as B: must be empty.
do $$
declare c int;
begin
  select count(*) into c from public.profiles
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s profiles', c; end if;
  select count(*) into c from public.playback_history
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s playback rows', c; end if;
  select count(*) into c from public.watchlist
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s watchlist rows', c; end if;
  select count(*) into c from public.user_settings
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s settings rows', c; end if;
  select count(*) into c from public.user_playlists
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s playlists', c; end if;
  select count(*) into c from public.user_addons
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s addons', c; end if;
  select count(*) into c from public.user_accounts
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 0 then raise exception 'RLS_FAIL: B can SELECT % of A''s account rows', c; end if;
end $$;

-- UPDATE A's rows as B: 0 rows affected.
do $$
declare n int;
begin
  update public.profiles set name = 'HACKED'
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B updated % of A''s profiles', n; end if;

  update public.watchlist set title = 'HACKED'
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B updated % of A''s watchlist rows', n; end if;

  update public.playback_history set current_position_ms = 999999999
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B updated % of A''s playback rows', n; end if;

  update public.user_settings set settings_json = '{}'::jsonb
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B updated % of A''s settings rows', n; end if;
end $$;

-- DELETE A's rows as B: 0 rows affected.
do $$
declare n int;
begin
  delete from public.watchlist
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B deleted % of A''s watchlist rows', n; end if;

  delete from public.playback_history
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B deleted % of A''s playback rows', n; end if;

  delete from public.user_playlists
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'RLS_FAIL: B deleted % of A''s playlists', n; end if;
end $$;

-- INSERT a row that claims to belong to A: WITH CHECK must reject (42501).
do $$
begin
  begin
    insert into public.profiles (user_id, profile_id, name)
    values ('aaaaaaaa-0000-4000-8000-000000000001', 'evil_profile', 'Spoofed');
    raise exception 'RLS_FAIL: B inserted a profile owned by A';
  exception when insufficient_privilege then
    null; -- expected
  end;

  begin
    insert into public.watchlist (user_id, profile_id, media_id, title)
    values ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'evil', 'Spoofed');
    raise exception 'RLS_FAIL: B inserted a watchlist row owned by A';
  exception when insufficient_privilege then
    null;
  end;
end $$;

-- Verify A's data is intact after all of B's attempts (back as owner).
reset role;
do $$
declare c int;
begin
  select count(*) into c from public.profiles
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001' and name = 'HACKED';
  if c <> 0 then raise exception 'RLS_FAIL: A''s profile was modified by B'; end if;
  select count(*) into c from public.profiles
   where profile_id = 'evil_profile';
  if c <> 0 then raise exception 'RLS_FAIL: spoofed profile row persisted'; end if;
  select count(*) into c from public.watchlist
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 2 then raise exception 'RLS_FAIL: A watchlist row count changed to %', c; end if;
  select count(*) into c from public.playback_history
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001';
  if c <> 2 then raise exception 'RLS_FAIL: A playback row count changed to %', c; end if;
end $$;

-- ===========================================================================
-- Scenario 3: anonymous (anon role) — zero access to every private table
-- and zero execute rights on RPCs.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', '', false);
set role anon;

do $$
begin
  begin
    perform count(*) from public.profiles;
    raise exception 'RLS_FAIL: anon could read profiles';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform count(*) from public.playback_history;
    raise exception 'RLS_FAIL: anon could read playback_history';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform count(*) from public.watchlist;
    raise exception 'RLS_FAIL: anon could read watchlist';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform count(*) from public.user_settings;
    raise exception 'RLS_FAIL: anon could read user_settings';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform count(*) from public.gift_grants;
    raise exception 'RLS_FAIL: anon could read gift_grants';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.pull_sync_bundle();
    raise exception 'RLS_FAIL: anon could execute pull_sync_bundle';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.rpc_sync_my_gifts();
    raise exception 'RLS_FAIL: anon could execute rpc_sync_my_gifts';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.rpc_redeem_gift_code('anything');
    raise exception 'RLS_FAIL: anon could execute rpc_redeem_gift_code';
  exception when insufficient_privilege then
    null;
  end;
end $$;

-- ===========================================================================
-- Scenario 4: shared catalog — authenticated read-only, active rows only.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

do $$
declare c int;
begin
  select count(*) into c from public.cosmetic_catalog_items;
  if c <> 1 then raise exception 'RLS_FAIL: A sees % catalog rows (expected 1 active)', c; end if;
  if exists (select 1 from public.cosmetic_catalog_items where is_active = false) then
    raise exception 'RLS_FAIL: inactive catalog row visible';
  end if;

  begin
    insert into public.cosmetic_catalog_items (slot, cosmetic_key, label)
    values ('frame', 'evil_frame', 'Evil');
    raise exception 'RLS_FAIL: authenticated user inserted into catalog';
  exception when insufficient_privilege then
    null;
  end;

  update public.cosmetic_catalog_items set label = 'TAMPERED' where is_active = false;
  if exists (select 1 from public.cosmetic_catalog_items where label = 'TAMPERED') then
    raise exception 'RLS_FAIL: authenticated user updated catalog row';
  end if;
end $$;

reset role;
select set_config('request.jwt.claim.sub', '', false);

\echo 'test_02_rls: PASS'
