-- ============================================================================
-- TAVRO Phase 1 — gift + catalog surface (9th RPC family)
-- Contracts verified against core/.../gifts/SupabaseGiftClient.kt and
-- app/.../gifts/GiftManager.kt:
--   rpc_sync_my_gifts()                     -> {entitlement_version, server_now_ms, grants[]}
--   rpc_redeem_gift_code(p_raw_code)        -> GiftGrantRecord
--   rpc_unbox_gift(p_grant_id)              -> GiftGrantRecord (idempotent)
--   rpc_finalize_grant_choices(p_grant_id, p_selected_cosmetics) -> GiftGrantRecord
--   rpc_list_bmac_supporters()              -> {server_now_ms, members_count,
--                                               donators_count, supporters[]}
-- Error contract: the client matches KNOWN codes by substring of the error
-- message (SupabaseGiftClient.parseApiException), so every raise embeds the
-- exact code token, e.g. 'CODE_ALREADY_USED: ...'.
-- Gift codes are stored as sha256(upper(trim(code))) hex — never plaintext.
-- Idempotent: create table if not exists / create or replace / drop policy.
-- ============================================================================

create table if not exists public.gift_definitions (
  definition_id        uuid primary key default gen_random_uuid(),
  campaign_id          text,
  title                text not null default 'Creator Gift',
  gift_category        text not null default 'goodwill',
  source               text not null default 'direct_drop',
  creator_note         text,
  sender_label         text not null default 'From the Creator',
  presentation         jsonb not null default '{}'::jsonb,
  entitlements         jsonb not null default '[]'::jsonb,
  pending_slot_choices jsonb,
  duration_seconds     integer,
  expires_at_ms        bigint,
  max_per_user         integer not null default 1,
  created_at           timestamptz not null default now(),
  constraint gift_definitions_category_check
    check (gift_category in ('goodwill', 'supporter', 'campaign', 'creator'))
);

create table if not exists public.gift_codes (
  code_hash      text primary key,
  definition_id  uuid references public.gift_definitions (definition_id) on delete set null,
  max_uses       integer not null default 1,
  uses           integer not null default 0,
  reserved_email text,
  created_at     timestamptz not null default now(),
  constraint gift_codes_uses_check check (uses >= 0 and uses <= max_uses)
);

create table if not exists public.gift_grants (
  id                   uuid primary key default gen_random_uuid(),
  user_id              uuid not null references auth.users (id) on delete cascade,
  definition_id        uuid references public.gift_definitions (definition_id) on delete set null,
  code_hash            text,
  campaign_id          text,
  gift_category        text not null default 'goodwill',
  source               text not null default 'direct_drop',
  status               text not null default 'unopened',
  title                text not null default 'Creator Gift',
  creator_note         text,
  sender_label         text not null default 'From the Creator',
  presentation         jsonb not null default '{}'::jsonb,
  entitlements         jsonb not null default '[]'::jsonb,
  pending_slot_choices jsonb,
  duration_seconds     integer,
  granted_at_ms        bigint not null default 0,
  unboxed_at_ms        bigint,
  expires_at_ms        bigint,
  revoked_at_ms        bigint,
  revoke_reason        text,
  created_at           timestamptz not null default now(),
  constraint gift_grants_status_check
    check (status in ('unopened', 'active', 'revoked'))
);

-- Same user can claim a multi-use code at most once (duplicate-op guard).
create unique index if not exists uq_gift_grants_code_user
  on public.gift_grants (code_hash, user_id)
  where code_hash is not null;
create index if not exists idx_gift_grants_user_status
  on public.gift_grants (user_id, status);

create table if not exists public.bmac_supporters (
  id             uuid primary key default gen_random_uuid(),
  display_name   text not null default 'TAVRO Supporter',
  supporter_kind text not null default 'donation',
  tier_label     text not null default 'Supporter',
  badge_key      text,
  accent_hex     text,
  public_note    text,
  avatar_url     text,
  provider       text not null default 'bmac',
  is_featured    boolean not null default false,
  supported_at_ms bigint not null default 0,
  expires_at_ms  bigint,
  constraint bmac_supporters_kind_check
    check (supporter_kind in ('donation', 'membership'))
);

-- RLS: gift internals are server-only (definer RPCs / SQL-editor seeds).
-- gift_grants additionally allows its owner to SELECT (invoker sync RPC).
alter table public.gift_definitions enable row level security;
alter table public.gift_codes       enable row level security;
alter table public.gift_grants      enable row level security;
alter table public.bmac_supporters  enable row level security;

drop policy if exists "gift_grants_select_own" on public.gift_grants;
create policy "gift_grants_select_own"
  on public.gift_grants for select to authenticated
  using (auth.uid() = user_id);
-- No policies on gift_definitions / gift_codes / bmac_supporters: direct
-- table access is denied to anon AND authenticated (verified in tests).

grant select on public.gift_grants to authenticated;
-- Default privileges (test bootstrap AND some hosted setups) can hand anon a
-- blanket grant: revoke it explicitly so anonymous SELECT is denied outright
-- (RLS would already return zero rows, this is defense in depth).
revoke all on public.gift_grants from anon;
revoke all on public.gift_definitions, public.gift_codes, public.bmac_supporters from anon, authenticated;

-- ---------------------------------------------------------------------------
-- entitlement_version bump (gift mutations must invalidate the client's
-- cheap version probe: GiftManager.syncWithServer compares it before re-pull)
-- ---------------------------------------------------------------------------
create or replace function public.tavro_bump_entitlement_version(p_uid uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.user_accounts (user_id, entitlement_version, client_updated_at_ms)
  values (p_uid, 1, (extract(epoch from now()) * 1000)::bigint)
  on conflict (user_id) do update
    set entitlement_version = public.user_accounts.entitlement_version + 1,
        client_updated_at_ms = excluded.client_updated_at_ms;
end;
$$;

-- ---------------------------------------------------------------------------
-- rpc_sync_my_gifts — invoker (RLS owner-select on gift_grants).
-- ---------------------------------------------------------------------------
create or replace function public.rpc_sync_my_gifts()
returns jsonb
language sql
security invoker
set search_path = public
as $$
  select jsonb_build_object(
    'entitlement_version',
      coalesce((select a.entitlement_version from public.user_accounts a
                 where a.user_id = auth.uid()), 0),
    'server_now_ms', (extract(epoch from now()) * 1000)::bigint,
    'grants',
      coalesce(
        (select jsonb_agg(to_jsonb(g) - 'code_hash' - 'created_at'
                          order by g.granted_at_ms desc, g.id)
           from public.gift_grants g
          where g.user_id = auth.uid()),
        '[]'::jsonb)
  );
$$;

-- ---------------------------------------------------------------------------
-- rpc_redeem_gift_code — definer (reads gift_codes which has no client
-- policies). Ownership ALWAYS comes from auth.uid(), never from input.
-- ---------------------------------------------------------------------------
create or replace function public.rpc_redeem_gift_code(p_raw_code text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_code text;
  v_hash text;
  v_code_row public.gift_codes%rowtype;
  v_def public.gift_definitions%rowtype;
  v_email text;
  v_owned integer;
  v_grant public.gift_grants%rowtype;
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;

  v_code := nullif(trim(coalesce(p_raw_code, '')), '');
  if v_code is null then
    raise exception 'INVALID_OR_EXPIRED_CODE: enter a gift code first' using errcode = 'P0001';
  end if;
  v_hash := encode(sha256(convert_to(upper(v_code), 'UTF8')), 'hex');

  select * into v_code_row from public.gift_codes where code_hash = v_hash;
  if not found then
    raise exception 'INVALID_OR_EXPIRED_CODE: this code is invalid, revoked, or unavailable' using errcode = 'P0001';
  end if;

  if v_code_row.reserved_email is not null then
    select lower(u.email) into v_email from auth.users u where u.id = v_uid;
    if v_email is null or lower(v_code_row.reserved_email) <> v_email then
      raise exception 'CODE_RESERVED_FOR_ANOTHER_EMAIL: this code is reserved for a different account' using errcode = 'P0001';
    end if;
  end if;

  if exists (
    select 1 from public.gift_grants g
     where g.code_hash = v_hash and g.user_id = v_uid and g.status <> 'revoked'
  ) then
    raise exception 'ALREADY_REDEEMED_BY_YOU: you already redeemed this code' using errcode = 'P0001';
  end if;

  if v_code_row.definition_id is not null then
    select * into v_def from public.gift_definitions where definition_id = v_code_row.definition_id;
    if found and v_def.max_per_user > 0 then
      select count(*) into v_owned from public.gift_grants g
       where g.user_id = v_uid
         and g.definition_id = v_code_row.definition_id
         and g.status <> 'revoked';
      if v_owned >= v_def.max_per_user then
        raise exception 'LIFETIME_GIFT_ALREADY_OWNED: you already own everything in this gift' using errcode = 'P0001';
      end if;
    end if;
  end if;

  begin
    insert into public.gift_grants (
      user_id, definition_id, code_hash, campaign_id, gift_category, source,
      status, title, creator_note, sender_label, presentation, entitlements,
      pending_slot_choices, duration_seconds, granted_at_ms, expires_at_ms
    ) values (
      v_uid,
      v_code_row.definition_id,
      v_hash,
      v_def.campaign_id,
      coalesce(v_def.gift_category, 'goodwill'),
      coalesce(v_def.source, 'direct_drop'),
      'unopened',
      coalesce(v_def.title, 'Creator Gift'),
      v_def.creator_note,
      coalesce(v_def.sender_label, 'From the Creator'),
      coalesce(v_def.presentation, '{}'::jsonb),
      coalesce(v_def.entitlements, '[]'::jsonb),
      v_def.pending_slot_choices,
      v_def.duration_seconds,
      (extract(epoch from now()) * 1000)::bigint,
      v_def.expires_at_ms
    )
    returning * into v_grant;
  exception when unique_violation then
    raise exception 'ALREADY_REDEEMED_BY_YOU: you already redeemed this code' using errcode = 'P0001';
  end;

  update public.gift_codes
     set uses = uses + 1
   where code_hash = v_hash and uses < max_uses;
  if not found then
    raise exception 'CODE_ALREADY_USED: this single-use code was already claimed' using errcode = 'P0001';
  end if;

  perform public.tavro_bump_entitlement_version(v_uid);
  return to_jsonb(v_grant) - 'code_hash' - 'created_at';
end;
$$;

-- ---------------------------------------------------------------------------
-- rpc_unbox_gift — own grant only; unopened→active; duplicate unbox is a
-- no-op success (idempotent); cross-user / unknown ids are indistinguishable.
-- ---------------------------------------------------------------------------
create or replace function public.rpc_unbox_gift(p_grant_id text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_grant public.gift_grants%rowtype;
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;

  select * into v_grant from public.gift_grants g
   where g.id::text = coalesce(nullif(trim(p_grant_id), ''), '-')
     and g.user_id = v_uid
     for update;

  if not found then
    raise exception 'GIFT_NOT_FOUND_OR_REVOKED: this gift pack was revoked or is not yours' using errcode = 'P0001';
  end if;
  if v_grant.status = 'revoked' then
    raise exception 'GIFT_REVOKED: this gift is no longer active' using errcode = 'P0001';
  end if;
  if v_grant.status = 'active' then
    return to_jsonb(v_grant) - 'code_hash' - 'created_at'; -- duplicate unbox: idempotent success
  end if;

  update public.gift_grants
     set status = 'active',
         unboxed_at_ms = (extract(epoch from now()) * 1000)::bigint
   where id = v_grant.id
  returning * into v_grant;

  perform public.tavro_bump_entitlement_version(v_uid);
  return to_jsonb(v_grant) - 'code_hash' - 'created_at';
end;
$$;

-- ---------------------------------------------------------------------------
-- rpc_finalize_grant_choices — own ACTIVE grant only.
-- Validates: pending choices exist (CHOICES_REQUIRED), exact count per slot
-- and catalog membership per key (INVALID_CHOICE_COUNT), no double-ownership
-- (COSMETIC_ALREADY_OWNED). Selected cosmetics are appended to entitlements
-- as {kind:"cosmetic", slot, key, label, art_url, thumbnail_url,
--      exclusive_per_profile} — the shape GiftEntitlementSerializer reads.
-- ---------------------------------------------------------------------------
create or replace function public.rpc_finalize_grant_choices(
  p_grant_id text,
  p_selected_cosmetics jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_grant public.gift_grants%rowtype;
  v_slot text;
  v_required integer;
  v_selected jsonb;
  v_key text;
  v_i integer;
  v_cat public.cosmetic_catalog_items%rowtype;
  v_new_entitlements jsonb;
begin
  if v_uid is null then
    raise exception 'GOOGLE_SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;

  select * into v_grant from public.gift_grants g
   where g.id::text = coalesce(nullif(trim(p_grant_id), ''), '-')
     and g.user_id = v_uid
     for update;
  if not found or v_grant.status <> 'active' then
    raise exception 'GIFT_NOT_FOUND_OR_REVOKED: this gift pack is unavailable' using errcode = 'P0001';
  end if;
  if v_grant.pending_slot_choices is null
     or jsonb_typeof(v_grant.pending_slot_choices) <> 'object'
     or v_grant.pending_slot_choices = '{}'::jsonb then
    raise exception 'CHOICES_REQUIRED: choose your rewards before unlocking this pack' using errcode = 'P0001';
  end if;
  if p_selected_cosmetics is null or jsonb_typeof(p_selected_cosmetics) <> 'object' then
    raise exception 'INVALID_CHOICE_COUNT: select the required number of rewards for every category' using errcode = 'P0001';
  end if;

  v_new_entitlements := coalesce(v_grant.entitlements, '[]'::jsonb);

  for v_slot, v_required in
    select k, (v)::integer from jsonb_each(v_grant.pending_slot_choices) as t(k, v)
  loop
    v_selected := p_selected_cosmetics -> v_slot;
    if v_selected is null
       or jsonb_typeof(v_selected) <> 'array'
       or jsonb_array_length(v_selected) <> v_required then
      raise exception 'INVALID_CHOICE_COUNT: select the required number of rewards for every category' using errcode = 'P0001';
    end if;

    for v_i in 0 .. jsonb_array_length(v_selected) - 1 loop
      v_key := nullif(trim(v_selected ->> v_i), '');
      if v_key is null then
        raise exception 'INVALID_CHOICE_COUNT: empty cosmetic key' using errcode = 'P0001';
      end if;

      select * into v_cat from public.cosmetic_catalog_items c
       where c.cosmetic_key = v_key and c.slot = v_slot and c.is_active;
      if not found then
        raise exception 'INVALID_CHOICE_COUNT: unknown cosmetic in selection' using errcode = 'P0001';
      end if;

      if exists (
        select 1 from jsonb_array_elements(v_new_entitlements) e
         where e ->> 'kind' = 'cosmetic' and e ->> 'key' = v_key
      ) then
        raise exception 'COSMETIC_ALREADY_OWNED: one of your selections is already unlocked' using errcode = 'P0001';
      end if;

      v_new_entitlements := v_new_entitlements || jsonb_build_array(jsonb_build_object(
        'kind', 'cosmetic',
        'slot', v_slot,
        'key', v_key,
        'label', v_cat.label,
        'art_url', v_cat.art_url,
        'thumbnail_url', v_cat.thumbnail_url,
        'exclusive_per_profile', v_cat.exclusive_per_profile
      ));
    end loop;
  end loop;

  update public.gift_grants
     set entitlements = v_new_entitlements,
         pending_slot_choices = null
   where id = v_grant.id
  returning * into v_grant;

  perform public.tavro_bump_entitlement_version(v_uid);
  return to_jsonb(v_grant) - 'code_hash' - 'created_at';
end;
$$;

-- ---------------------------------------------------------------------------
-- rpc_list_bmac_supporters — definer (table has no client policies: a
-- deliberately narrow public-read window through ONE function).
-- Response shape pinned by BmacSupportersWallResponse.
-- ---------------------------------------------------------------------------
create or replace function public.rpc_list_bmac_supporters()
returns jsonb
language sql
security definer
set search_path = public
as $$
  select jsonb_build_object(
    'server_now_ms', (extract(epoch from now()) * 1000)::bigint,
    'members_count', (select count(*) from public.bmac_supporters
                       where supporter_kind = 'membership'),
    'donators_count', (select count(*) from public.bmac_supporters
                        where supporter_kind <> 'membership'),
    'supporters', coalesce(
      (select jsonb_agg(to_jsonb(s) order by s.is_featured desc, s.supported_at_ms desc)
         from public.bmac_supporters s),
      '[]'::jsonb)
  );
$$;

-- ---------------------------------------------------------------------------
-- Execute grants: authenticated only (the app requires a user JWT for every
-- gift call — SupabaseGiftClient.buildAuthorizedRequest throws
-- GOOGLE_SIGNIN_REQUIRED without a token).
-- ---------------------------------------------------------------------------
revoke execute on function public.rpc_sync_my_gifts() from public, anon;
revoke execute on function public.rpc_redeem_gift_code(text) from public, anon;
revoke execute on function public.rpc_unbox_gift(text) from public, anon;
revoke execute on function public.rpc_finalize_grant_choices(text, jsonb) from public, anon;
revoke execute on function public.rpc_list_bmac_supporters() from public, anon;
revoke execute on function public.tavro_bump_entitlement_version(uuid) from public, anon, authenticated;
grant execute on function public.rpc_sync_my_gifts() to authenticated;
grant execute on function public.rpc_redeem_gift_code(text) to authenticated;
grant execute on function public.rpc_unbox_gift(text) to authenticated;
grant execute on function public.rpc_finalize_grant_choices(text, jsonb) to authenticated;
grant execute on function public.rpc_list_bmac_supporters() to authenticated;
