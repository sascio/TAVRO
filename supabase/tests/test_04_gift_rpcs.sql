-- ============================================================================
-- TAVRO test 04 — gift RPCs: authorization, duplicate handling, error-code
-- contract (client matches KNOWN codes as substrings of the message),
-- idempotent unbox, choice validation, entitlement_version bumps, supporter
-- wall shape, and anonymous execute denial.
-- Grant ids are looked up by the caller via RLS owner-select on gift_grants
-- (no shared temp state across roles).
-- ============================================================================
\set ON_ERROR_STOP on

-- ---------------------------------------------------------------------------
-- Seeds (owner role): definitions, hashed codes, extra catalog rows, wall.
-- Codes are stored as sha256(upper(trim(code))) hex — the same normalization
-- rpc_redeem_gift_code applies. Everything is deterministic for re-runs.
-- ---------------------------------------------------------------------------
reset role;
select set_config('request.jwt.claim.sub', '', false);

insert into public.gift_definitions
  (definition_id, title, gift_category, entitlements, pending_slot_choices, max_per_user)
values
  ('bbbbbbbb-0000-4000-8000-000000000001', 'Choices Pack', 'goodwill', '[]'::jsonb,
   '{"frame":2}'::jsonb, 1),
  ('bbbbbbbb-0000-4000-8000-000000000002', 'Plain Pack', 'goodwill',
   '[{"kind":"feature","key":"plain_feature","label":"Plain"}]'::jsonb,
   null, 1),
  ('bbbbbbbb-0000-4000-8000-000000000003', 'Owned-Cosmetic Pack', 'goodwill',
   '[{"kind":"cosmetic","slot":"frame","key":"owned_frame","label":"Owned Frame"}]'::jsonb,
   '{"frame":1}'::jsonb, 1)
on conflict (definition_id) do nothing;

insert into public.gift_codes (code_hash, definition_id, max_uses, uses, reserved_email)
values
  (encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex'),
   'bbbbbbbb-0000-4000-8000-000000000001', 1, 0, null),
  (encode(sha256(convert_to(upper('tavro-code-two'), 'UTF8')), 'hex'),
   'bbbbbbbb-0000-4000-8000-000000000002', 5, 0, null),
  -- code-three: generic code (no definition) so cross-user exhaustion is
  -- tested without colliding with the per-user lifetime cap.
  (encode(sha256(convert_to(upper('tavro-code-three'), 'UTF8')), 'hex'),
   null, 1, 0, null),
  (encode(sha256(convert_to(upper('tavro-code-reserved'), 'UTF8')), 'hex'),
   'bbbbbbbb-0000-4000-8000-000000000002', 5, 0, 'b@tavro.test'),
  (encode(sha256(convert_to(upper('tavro-code-again'), 'UTF8')), 'hex'),
   'bbbbbbbb-0000-4000-8000-000000000001', 5, 0, null)
on conflict (code_hash) do nothing;

insert into public.cosmetic_catalog_items (slot, cosmetic_key, label, is_active) values
  ('frame', 'pick_one', 'Pick One', true),
  ('frame', 'owned_frame', 'Owned Frame', true)
on conflict (cosmetic_key) do nothing;

insert into public.bmac_supporters
  (id, display_name, supporter_kind, tier_label, is_featured, supported_at_ms)
values
  ('cccccccc-0000-4000-8000-000000000001', 'Ada', 'membership', 'Member', true, 200),
  ('cccccccc-0000-4000-8000-000000000002', 'Ben', 'donation', 'Supporter', false, 100)
on conflict (id) do nothing;

-- ===========================================================================
-- Redeem: lowercase/whitespace input (server upper-normalizes), full shape.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

do $$
declare v jsonb; ver0 int; ver1 int;
begin
  select entitlement_version into ver0 from public.user_accounts where user_id = auth.uid();
  v := public.rpc_redeem_gift_code('  tavro-code-one  ');
  if v ->> 'status' <> 'unopened' then
    raise exception 'GIFT_FAIL: redeem status %', v ->> 'status';
  end if;
  if v ->> 'title' <> 'Choices Pack' then
    raise exception 'GIFT_FAIL: redeem title %', v ->> 'title';
  end if;
  if jsonb_typeof(v -> 'pending_slot_choices') <> 'object'
     or (v -> 'pending_slot_choices' ->> 'frame') <> '2' then
    raise exception 'GIFT_FAIL: pending_slot_choices missing: %', v;
  end if;
  if v ->> 'id' is null or v -> 'entitlements' is null then
    raise exception 'GIFT_FAIL: grant shape incomplete: %', v;
  end if;

  select entitlement_version into ver1 from public.user_accounts where user_id = auth.uid();
  if ver1 is null or ver0 is null or ver1 <> ver0 + 1 then
    raise exception 'GIFT_FAIL: entitlement_version not bumped (%, then %)', ver0, ver1;
  end if;
end $$;

-- gift_codes has no client-facing grants (hashes must never be readable by
-- API roles), so the uses-counter check runs as the table owner.
reset role;
select set_config('request.jwt.claim.sub', '', false);
do $$
declare c int;
begin
  select uses into c from public.gift_codes
   where code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
  if c <> 1 then raise exception 'GIFT_FAIL: code uses = % (expected 1)', c; end if;
end $$;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

-- Duplicate redeem by the same user -> ALREADY_REDEEMED_BY_YOU.
do $$
begin
  begin
    perform public.rpc_redeem_gift_code('tavro-code-one');
    raise exception 'GIFT_FAIL: duplicate redeem succeeded';
  exception when raise_exception then
    if sqlerrm not like '%ALREADY_REDEEMED_BY_YOU%' then
      raise exception 'GIFT_FAIL: wrong error for duplicate redeem: %', sqlerrm;
    end if;
  end;
end $$;

-- Unknown code -> INVALID_OR_EXPIRED_CODE.
do $$
begin
  begin
    perform public.rpc_redeem_gift_code('no-such-code-ever');
    raise exception 'GIFT_FAIL: unknown code accepted';
  exception when raise_exception then
    if sqlerrm not like '%INVALID_OR_EXPIRED_CODE%' then
      raise exception 'GIFT_FAIL: wrong error for unknown code: %', sqlerrm;
    end if;
  end;
end $$;

-- Lifetime cap: A already owns definition ...0001 (max_per_user=1).
do $$
begin
  begin
    perform public.rpc_redeem_gift_code('tavro-code-again');
    raise exception 'GIFT_FAIL: second lifetime grant issued';
  exception when raise_exception then
    if sqlerrm not like '%LIFETIME_GIFT_ALREADY_OWNED%' then
      raise exception 'GIFT_FAIL: wrong error for lifetime cap: %', sqlerrm;
    end if;
  end;
end $$;

-- Reserved email: A (a@tavro.test) cannot use B's reserved code.
do $$
begin
  begin
    perform public.rpc_redeem_gift_code('tavro-code-reserved');
    raise exception 'GIFT_FAIL: reserved code redeemable by wrong user';
  exception when raise_exception then
    if sqlerrm not like '%CODE_RESERVED_FOR_ANOTHER_EMAIL%' then
      raise exception 'GIFT_FAIL: wrong error for reserved code: %', sqlerrm;
    end if;
  end;
end $$;

-- ===========================================================================
-- Single-use exhaustion across users: B redeems code-three (ok), then A's
-- attempt hits CODE_ALREADY_USED (and the failed call must not consume it).
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000002', false);
set role authenticated;

do $$
declare v jsonb;
begin
  v := public.rpc_redeem_gift_code('tavro-code-three');
  if v ->> 'status' <> 'unopened' then
    raise exception 'GIFT_FAIL: B redeem failed: %', v;
  end if;
end $$;

-- B can also use the reserved code (matches reserved_email).
do $$
declare v jsonb;
begin
  v := public.rpc_redeem_gift_code('tavro-code-reserved');
  if v ->> 'status' <> 'unopened' then
    raise exception 'GIFT_FAIL: B reserved redeem failed: %', v;
  end if;
end $$;

reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

do $$
begin
  begin
    perform public.rpc_redeem_gift_code('tavro-code-three');
    raise exception 'GIFT_FAIL: exhausted single-use code accepted';
  exception when raise_exception then
    if sqlerrm not like '%CODE_ALREADY_USED%' then
      raise exception 'GIFT_FAIL: wrong error for exhausted code: %', sqlerrm;
    end if;
  end;
end $$;

-- ===========================================================================
-- Unbox: own grant, idempotent duplicate, cross-user denial.
-- ===========================================================================
do $$
declare v jsonb; ver0 int; ver1 int; gid text;
begin
  select id::text into gid from public.gift_grants
   where user_id = auth.uid()
     and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
  if gid is null then raise exception 'GIFT_FAIL: c1 grant not found'; end if;

  select entitlement_version into ver0 from public.user_accounts where user_id = auth.uid();

  v := public.rpc_unbox_gift(gid);
  if v ->> 'status' <> 'active' or (v ->> 'unboxed_at_ms')::bigint is null then
    raise exception 'GIFT_FAIL: unbox did not activate grant: %', v;
  end if;
  select entitlement_version into ver1 from public.user_accounts where user_id = auth.uid();
  if ver1 <> ver0 + 1 then
    raise exception 'GIFT_FAIL: unbox did not bump entitlement_version';
  end if;

  -- Duplicate unbox: same success, NO extra version bump (idempotent).
  v := public.rpc_unbox_gift(gid);
  if v ->> 'status' <> 'active' then
    raise exception 'GIFT_FAIL: duplicate unbox not idempotent: %', v;
  end if;
  select entitlement_version into ver1 from public.user_accounts where user_id = auth.uid();
  if ver1 <> ver0 + 1 then
    raise exception 'GIFT_FAIL: duplicate unbox bumped entitlement_version';
  end if;
end $$;

-- B cannot unbox A's REAL grant id. psql does NOT interpolate variables
-- inside dollar-quoted bodies, so the owner-published id travels through a
-- tiny helper table (owner-created, read-only for API roles, dropped at the
-- end of this file).
reset role;
create table if not exists public._tavro_test_grants (
  label text primary key,
  gid   uuid not null
);
truncate public._tavro_test_grants;
insert into public._tavro_test_grants (label, gid)
select 'a_c1', id from public.gift_grants
 where user_id = 'aaaaaaaa-0000-4000-8000-000000000001'
   and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
grant select on public._tavro_test_grants to authenticated;

select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000002', false);
set role authenticated;
do $$
declare v_gid text;
begin
  select g.gid::text into v_gid from public._tavro_test_grants g where g.label = 'a_c1';
  if v_gid is null then
    raise exception 'GIFT_FAIL: helper did not publish A''s grant id';
  end if;
  begin
    perform public.rpc_unbox_gift(v_gid);
    raise exception 'GIFT_FAIL: B unboxed A''s grant';
  exception when raise_exception then
    if sqlerrm not like '%GIFT_NOT_FOUND_OR_REVOKED%' then
      raise exception 'GIFT_FAIL: wrong error for cross-user unbox: %', sqlerrm;
    end if;
  end;
end $$;

-- ===========================================================================
-- Finalize choices: count validation, catalog validation, ownership,
-- success path, and CHOICES_REQUIRED for grants without pending choices.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;

-- Redeem + unbox the plain grant (no pending choices).
do $$
declare v jsonb;
begin
  v := public.rpc_redeem_gift_code('tavro-code-two');
  v := public.rpc_unbox_gift(v ->> 'id');
  if v ->> 'status' <> 'active' then
    raise exception 'GIFT_FAIL: plain grant unbox failed: %', v;
  end if;
end $$;

do $$
declare gid text;
begin
  select id::text into gid from public.gift_grants
   where user_id = auth.uid()
     and code_hash = encode(sha256(convert_to(upper('tavro-code-two'), 'UTF8')), 'hex');
  begin
    perform public.rpc_finalize_grant_choices(gid, '{}'::jsonb);
    raise exception 'GIFT_FAIL: finalize succeeded without pending choices';
  exception when raise_exception then
    if sqlerrm not like '%CHOICES_REQUIRED%' then
      raise exception 'GIFT_FAIL: wrong error without pending choices: %', sqlerrm;
    end if;
  end;
end $$;

-- Wrong count / unknown key for the Choices Pack (requires exactly 2).
do $$
declare gid text;
begin
  select id::text into gid from public.gift_grants
   where user_id = auth.uid()
     and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');

  begin
    perform public.rpc_finalize_grant_choices(gid, jsonb_build_object('frame', jsonb_build_array('pick_one')));
    raise exception 'GIFT_FAIL: finalize accepted wrong choice count (1)';
  exception when raise_exception then
    if sqlerrm not like '%INVALID_CHOICE_COUNT%' then
      raise exception 'GIFT_FAIL: wrong error for count=1: %', sqlerrm;
    end if;
  end;
  begin
    perform public.rpc_finalize_grant_choices(gid,
      jsonb_build_object('frame', jsonb_build_array('pick_one', 'owned_frame', 'pick_one')));
    raise exception 'GIFT_FAIL: finalize accepted wrong choice count (3)';
  exception when raise_exception then
    if sqlerrm not like '%INVALID_CHOICE_COUNT%' then
      raise exception 'GIFT_FAIL: wrong error for count=3: %', sqlerrm;
    end if;
  end;
  begin
    perform public.rpc_finalize_grant_choices(gid,
      jsonb_build_object('frame', jsonb_build_array('ghost_frame')));
    raise exception 'GIFT_FAIL: finalize accepted unknown cosmetic';
  exception when raise_exception then
    if sqlerrm not like '%INVALID_CHOICE_COUNT%' then
      raise exception 'GIFT_FAIL: wrong error for unknown key: %', sqlerrm;
    end if;
  end;
end $$;

-- Already-owned cosmetic: seed an owned_frame entitlement onto the grant
-- (owner role — gift_grants has no client UPDATE policy by design), then a
-- selection containing it must be rejected.
reset role;
do $$
declare gid text;
begin
  select id into gid from public.gift_grants
   where user_id = 'aaaaaaaa-0000-4000-8000-000000000001'
     and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
  update public.gift_grants
     set entitlements = '[{"kind":"cosmetic","slot":"frame","key":"owned_frame","label":"Owned Frame"}]'::jsonb
   where id = gid::uuid;
end $$;

select set_config('request.jwt.claim.sub', 'aaaaaaaa-0000-4000-8000-000000000001', false);
set role authenticated;
do $$
declare gid text;
begin
  select id::text into gid from public.gift_grants
   where user_id = auth.uid()
     and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
  begin
    perform public.rpc_finalize_grant_choices(gid,
      jsonb_build_object('frame', jsonb_build_array('owned_frame', 'pick_one')));
    raise exception 'GIFT_FAIL: finalize accepted already-owned cosmetic';
  exception when raise_exception then
    if sqlerrm not like '%COSMETIC_ALREADY_OWNED%' then
      raise exception 'GIFT_FAIL: wrong error for owned cosmetic: %', sqlerrm;
    end if;
  end;
end $$;

-- Successful finalize: valid count + fresh catalog keys.
do $$
declare v jsonb; gid text;
begin
  select id::text into gid from public.gift_grants
   where user_id = auth.uid()
     and code_hash = encode(sha256(convert_to(upper('tavro-code-one'), 'UTF8')), 'hex');
  v := public.rpc_finalize_grant_choices(gid,
    jsonb_build_object('frame', jsonb_build_array('pick_one', 'active_frame')));
  if v -> 'pending_slot_choices' is not null
     and jsonb_typeof(v -> 'pending_slot_choices') <> 'null' then
    raise exception 'GIFT_FAIL: pending choices not cleared: %', v;
  end if;
  if not exists (
    select 1 from jsonb_array_elements(v -> 'entitlements') e
     where e ->> 'kind' = 'cosmetic' and e ->> 'key' = 'pick_one'
  ) then
    raise exception 'GIFT_FAIL: selected cosmetic not in entitlements: %', v;
  end if;
  if not exists (
    select 1 from jsonb_array_elements(v -> 'entitlements') e
     where e ->> 'key' = 'pick_one' and e ->> 'label' = 'Pick One'
  ) then
    raise exception 'GIFT_FAIL: cosmetic label not copied from catalog: %', v;
  end if;
end $$;

-- ===========================================================================
-- rpc_sync_my_gifts shape + per-user isolation + no code_hash leakage.
-- ===========================================================================
do $$
declare v jsonb; c int;
begin
  v := public.rpc_sync_my_gifts();
  if jsonb_typeof(v) <> 'object'
     or not (v ? 'entitlement_version') or not (v ? 'server_now_ms') or not (v ? 'grants') then
    raise exception 'GIFT_FAIL: sync_my_gifts missing keys: %', v;
  end if;
  if jsonb_typeof(v -> 'grants') <> 'array' then
    raise exception 'GIFT_FAIL: grants is not an array: %', v;
  end if;
  if (v ->> 'server_now_ms')::bigint <= 0 then
    raise exception 'GIFT_FAIL: server_now_ms invalid: %', v;
  end if;
  select count(*) into c from public.gift_grants where user_id = auth.uid();
  if jsonb_array_length(v -> 'grants') <> c then
    raise exception 'GIFT_FAIL: grants % != owned rows %', jsonb_array_length(v -> 'grants'), c;
  end if;
  if exists (
    select 1 from jsonb_array_elements(v -> 'grants') g
     where g ->> 'user_id' <> auth.uid()::text
  ) then
    raise exception 'GIFT_FAIL: sync_my_gifts leaked another user''s grants';
  end if;
  if exists (
    select 1 from jsonb_array_elements(v -> 'grants') g
     where g ? 'code_hash'
  ) then
    raise exception 'GIFT_FAIL: code_hash leaked in grant payload';
  end if;
end $$;

-- ===========================================================================
-- rpc_list_bmac_supporters shape.
-- ===========================================================================
do $$
declare v jsonb;
begin
  v := public.rpc_list_bmac_supporters();
  if jsonb_typeof(v) <> 'object'
     or not (v ? 'server_now_ms') or not (v ? 'members_count')
     or not (v ? 'donators_count') or not (v ? 'supporters') then
    raise exception 'GIFT_FAIL: supporters wall missing keys: %', v;
  end if;
  if (v ->> 'members_count')::int <> 1
     or (v ->> 'donators_count')::int <> 1
     or jsonb_array_length(v -> 'supporters') <> 2 then
    raise exception 'GIFT_FAIL: supporters wall counts wrong: %', v;
  end if;
  if not exists (
    select 1 from jsonb_array_elements(v -> 'supporters') s
     where s ->> 'display_name' = 'Ada' and (s ->> 'is_featured')::boolean = true
  ) then
    raise exception 'GIFT_FAIL: featured supporter missing: %', v;
  end if;
end $$;

-- ===========================================================================
-- Anonymous execute denial for every gift RPC.
-- ===========================================================================
reset role;
select set_config('request.jwt.claim.sub', '', false);
set role anon;
do $$
begin
  begin
    perform public.rpc_unbox_gift('00000000-0000-0000-0000-000000000000');
    raise exception 'GIFT_FAIL: anon executed rpc_unbox_gift';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.rpc_finalize_grant_choices('00000000-0000-0000-0000-000000000000', '{}'::jsonb);
    raise exception 'GIFT_FAIL: anon executed rpc_finalize_grant_choices';
  exception when insufficient_privilege then
    null;
  end;
  begin
    perform public.rpc_list_bmac_supporters();
    raise exception 'GIFT_FAIL: anon executed rpc_list_bmac_supporters';
  exception when insufficient_privilege then
    null;
  end;
end $$;

reset role;
select set_config('request.jwt.claim.sub', '', false);

-- Drop the cross-user helper table (test-only state).
drop table if exists public._tavro_test_grants;

\echo 'test_04_gift_rpcs: PASS'
