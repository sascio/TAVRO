-- ============================================================================
-- TAVRO Phase 1 — Row Level Security (MANDATORY before first real user)
-- The anon/publishable key ships inside the APK (core/build.gradle.kts
-- SUPABASE_ANON_KEY). Every private table is isolated to its authenticated
-- owner via auth.uid(); the shared catalog is read-only for authenticated
-- users. No anonymous access to any row (table grants for anon were revoked
-- in 000001; RLS is defense in depth for authenticated cross-user isolation).
-- Idempotent: drop-if-exists + create patterns; safe to re-run.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- Helper: explicit SELECT / INSERT / UPDATE / DELETE policies per table.
-- Ownership predicate is identical everywhere: auth.uid() = user_id.
-- ---------------------------------------------------------------------------
create or replace function public.tavro_install_owner_policies(p_table text)
returns void
language plpgsql
as $$
begin
  execute format('drop policy if exists "%s_select_own" on public.%I', p_table, p_table);
  execute format('drop policy if exists "%s_insert_own" on public.%I', p_table, p_table);
  execute format('drop policy if exists "%s_update_own" on public.%I', p_table, p_table);
  execute format('drop policy if exists "%s_delete_own" on public.%I', p_table, p_table);

  execute format(
    'create policy "%1$s_select_own" on public.%2$I for select to authenticated using (auth.uid() = user_id)',
    p_table, p_table);
  execute format(
    'create policy "%1$s_insert_own" on public.%2$I for insert to authenticated with check (auth.uid() = user_id)',
    p_table, p_table);
  execute format(
    'create policy "%1$s_update_own" on public.%2$I for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id)',
    p_table, p_table);
  execute format(
    'create policy "%1$s_delete_own" on public.%2$I for delete to authenticated using (auth.uid() = user_id)',
    p_table, p_table);
end;
$$;

alter table public.profiles              enable row level security;
alter table public.user_accounts         enable row level security;
alter table public.user_settings         enable row level security;
alter table public.playback_history      enable row level security;
alter table public.watchlist             enable row level security;
alter table public.user_playlists        enable row level security;
alter table public.user_addons           enable row level security;
alter table public.cosmetic_catalog_items enable row level security;

select public.tavro_install_owner_policies('profiles');
select public.tavro_install_owner_policies('user_accounts');
select public.tavro_install_owner_policies('user_settings');
select public.tavro_install_owner_policies('playback_history');
select public.tavro_install_owner_policies('watchlist');
select public.tavro_install_owner_policies('user_playlists');
select public.tavro_install_owner_policies('user_addons');

-- Shared catalog: narrow, read-only, authenticated-only, active rows only.
-- (Client query already filters is_active=eq.true; the policy enforces it.)
drop policy if exists "cosmetic_catalog_select_active" on public.cosmetic_catalog_items;
create policy "cosmetic_catalog_select_active"
  on public.cosmetic_catalog_items
  for select to authenticated
  using (is_active);
-- No INSERT/UPDATE/DELETE policies: clients can never write the catalog.

-- Deliberately NOT FORCE ROW LEVEL SECURITY: the SQL-editor seed workflow
-- runs as table owner `postgres` and must be able to insert catalog/gift
-- rows. Every API path (PostgREST) uses the `authenticated` / `anon` roles,
-- which the policies above govern — verified by supabase/tests/test_02_rls.sql.

drop function if exists public.tavro_install_owner_policies(text);
