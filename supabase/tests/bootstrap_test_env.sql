-- ============================================================================
-- TAVRO test-only bootstrap: mimics the Supabase managed environment so the
-- phase-1 migrations can run unmodified against a plain PostgreSQL in CI.
--
-- !!! This file is TEST-ONLY (supabase/tests/run_tests.sh). It is NOT a
-- !!! migration, must never be applied to a real Supabase project (it would
-- !!! replace auth.uid() there), and is excluded from supabase/migrations/.
-- ============================================================================

-- Roles PostgREST uses on every Supabase project.
do $$
begin
  if not exists (select 1 from pg_roles where rolname = 'anon') then
    create role anon nologin;
  end if;
  if not exists (select 1 from pg_roles where rolname = 'authenticated') then
    create role authenticated nologin;
  end if;
  if not exists (select 1 from pg_roles where rolname = 'service_role') then
    create role service_role nologin bypassrls;
  end if;
end
$$;

grant usage on schema public to anon, authenticated, service_role;
alter default privileges in schema public
  grant all on tables to anon, authenticated, service_role;
alter default privileges in schema public
  grant all on functions to anon, authenticated, service_role;
alter default privileges in schema public
  grant usage, select on sequences to anon, authenticated, service_role;

-- Minimal auth schema: FK target (auth.users) + auth.uid() reading the JWT
-- claim PostgREST sets (request.jwt.claim.sub) — same contract as Supabase.
create schema if not exists auth;

create table if not exists auth.users (
  id                 uuid primary key,
  email              text,
  raw_user_meta_data jsonb not null default '{}'::jsonb,
  created_at         timestamptz not null default now()
);

create or replace function auth.uid()
returns uuid
language sql
stable
as $$
  select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid
$$;

grant usage on schema auth to anon, authenticated, service_role;
grant execute on function auth.uid() to public;
