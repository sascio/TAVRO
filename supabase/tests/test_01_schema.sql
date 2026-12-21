-- ============================================================================
-- TAVRO test 01 — fresh migration, schema shape, FK integrity, unique keys,
-- updated_at trigger, duplicate-operation idempotency.
-- Runs as the table owner (postgres). Fails with SCHEMA_FAIL on any problem.
-- ============================================================================
\set ON_ERROR_STOP on

-- Fixed identities shared across test files.

-- All phase-1 + gift tables must exist after fresh migrations.
do $$
begin
  if to_regclass('public.profiles') is null
     or to_regclass('public.user_accounts') is null
     or to_regclass('public.user_settings') is null
     or to_regclass('public.playback_history') is null
     or to_regclass('public.watchlist') is null
     or to_regclass('public.user_playlists') is null
     or to_regclass('public.user_addons') is null
     or to_regclass('public.cosmetic_catalog_items') is null
     or to_regclass('public.gift_definitions') is null
     or to_regclass('public.gift_codes') is null
     or to_regclass('public.gift_grants') is null
     or to_regclass('public.bmac_supporters') is null then
    raise exception 'SCHEMA_FAIL: one or more tables missing after migration';
  end if;
end $$;

-- Contract columns (spot-check the ones the client selects/writes by name).
do $$
declare
  c text;
begin
  for c in
    select unnest(array[
      'playback_history.last_watched_timestamp',
      'playback_history.current_position_ms',
      'playback_history.is_dismissed',
      'playback_history.episode_data',
      'watchlist.client_updated_at_ms',
      'watchlist.release_year',
      'user_playlists.items_json',
      'user_playlists.last_played_at_ms',
      'user_addons.addon_type',
      'user_settings.settings_json',
      'user_settings.schema_version',
      'profiles.equipped_cosmetics',
      'profiles.pin_salt',
      'user_accounts.entitlement_version',
      'cosmetic_catalog_items.exclusive_per_profile'
    ])
  loop
    if not exists (
      select 1 from information_schema.columns
       where table_schema = 'public'
         and table_name = split_part(c, '.', 1)
         and column_name = split_part(c, '.', 2)
    ) then
      raise exception 'SCHEMA_FAIL: missing column %', c;
    end if;
  end loop;
end $$;

-- ---------------------------------------------------------------------------
-- Users + parent profile rows (FK prerequisites).
-- ---------------------------------------------------------------------------
insert into auth.users (id, email) values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'a@tavro.test'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'b@tavro.test')
on conflict (id) do nothing;

insert into public.profiles (user_id, profile_id, name)
values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'A Primary'),
  ('aaaaaaaa-0000-4000-8000-000000000002', 'default_user', 'B Primary')
on conflict (user_id, profile_id) do nothing;

-- ---------------------------------------------------------------------------
-- FK integrity: child rows referencing a missing profile must be rejected.
-- ---------------------------------------------------------------------------
do $$
begin
  begin
    insert into public.playback_history
      (user_id, profile_id, provider, media_id, title, last_watched_timestamp)
    values
      ('aaaaaaaa-0000-4000-8000-000000000001', 'ghost_profile', 'default', 'tt1', 'T', 1);
    raise exception 'SCHEMA_FAIL: FK on playback_history(profile) not enforced';
  exception when foreign_key_violation then
    null; -- expected
  end;

  begin
    insert into public.watchlist
      (user_id, profile_id, media_id, title)
    values
      ('aaaaaaaa-0000-4000-8000-000000000001', 'ghost_profile', 'tt1', 'T');
    raise exception 'SCHEMA_FAIL: FK on watchlist(profile) not enforced';
  exception when foreign_key_violation then
    null;
  end;
end $$;

-- ---------------------------------------------------------------------------
-- on_conflict upsert keys: duplicate pushes collapse to one row.
-- ---------------------------------------------------------------------------
insert into public.playback_history
  (user_id, profile_id, provider, media_id, title, current_position_ms, last_watched_timestamp)
values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'default', 'tt1::s1_e2', 'Ep', 1000, 100)
on conflict (user_id, profile_id, provider, media_id)
  do update set current_position_ms = excluded.current_position_ms,
                last_watched_timestamp = excluded.last_watched_timestamp;

insert into public.playback_history
  (user_id, profile_id, provider, media_id, title, current_position_ms, last_watched_timestamp)
values
  ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'default', 'tt1::s1_e2', 'Ep', 2000, 200)
on conflict (user_id, profile_id, provider, media_id)
  do update set current_position_ms = excluded.current_position_ms,
                last_watched_timestamp = excluded.last_watched_timestamp;

do $$
declare c int;
begin
  select count(*) into c from public.playback_history
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001' and media_id = 'tt1::s1_e2';
  if c <> 1 then
    raise exception 'SCHEMA_FAIL: duplicate upsert produced % rows (expected 1)', c;
  end if;
end $$;

-- ---------------------------------------------------------------------------
-- updated_at trigger: a real UPDATE (separate transaction) must advance it.
-- ---------------------------------------------------------------------------
do $$
declare v timestamptz;
begin
  insert into public.watchlist (user_id, profile_id, media_id, title, client_updated_at_ms)
  values ('aaaaaaaa-0000-4000-8000-000000000001', 'default_user', 'trigger_probe', 'Probe', 1)
  returning updated_at into v;
  create temporary table if not exists _tavro_probe (ts timestamptz);
  truncate _tavro_probe;
  insert into _tavro_probe values (v);
end $$;

select pg_sleep(0.02);

do $$
declare v0 timestamptz; v1 timestamptz;
begin
  select ts into v0 from _tavro_probe;
  update public.watchlist set title = 'Probe2'
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001' and media_id = 'trigger_probe';
  select updated_at into v1 from public.watchlist
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001' and media_id = 'trigger_probe';
  if v1 is null or v1 <= v0 then
    raise exception 'SCHEMA_FAIL: updated_at trigger did not advance (before %, after %)', v0, v1;
  end if;
end $$;

-- ---------------------------------------------------------------------------
-- Cascade: deleting a user removes their rows (on delete cascade).
-- ---------------------------------------------------------------------------
insert into auth.users (id, email)
values ('aaaaaaaa-0000-4000-8000-000000000009', 'cascade@tavro.test')
on conflict (id) do nothing;
insert into public.profiles (user_id, profile_id, name)
values ('aaaaaaaa-0000-4000-8000-000000000009', 'default_user', 'Cascade')
on conflict (user_id, profile_id) do nothing;
insert into public.watchlist (user_id, profile_id, media_id, title)
values ('aaaaaaaa-0000-4000-8000-000000000009', 'default_user', 'c1', 'X');

delete from auth.users where id = 'aaaaaaaa-0000-4000-8000-000000000009';

do $$
declare c int;
begin
  select count(*) into c from public.watchlist
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000009';
  if c <> 0 then
    raise exception 'SCHEMA_FAIL: cascade delete left % orphan watchlist rows', c;
  end if;
end $$;

\echo 'test_01_schema: PASS'
