-- Preserve the existing void RPC for installed clients; new clients receive
-- the precise keys accepted by the existing conflict-safe write policy.
create or replace function public.upsert_playback_history_batch_ack(p_rows jsonb)
returns jsonb
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  r jsonb;
  v_profile text;
  v_provider text;
  v_accepted jsonb := '[]'::jsonb;
begin
  if v_uid is null then
    raise exception 'SIGNIN_REQUIRED: sign in required' using errcode = 'P0001';
  end if;
  if p_rows is null or jsonb_typeof(p_rows) <> 'array' then
    return v_accepted;
  end if;
  perform public.upsert_playback_history_batch(p_rows);
  for r in select * from jsonb_array_elements(p_rows) loop
    v_profile := coalesce(nullif(trim(coalesce(r ->> 'profile_id', '')), ''), 'default_user');
    if v_profile = 'primary_profile' then v_profile := 'default_user'; end if;
    v_provider := coalesce(nullif(lower(trim(coalesce(r ->> 'provider', ''))), ''), 'default');
    if (r ->> 'last_watched_timestamp')::bigint <= (extract(epoch from now()) * 1000)::bigint + 300000
       and exists (
       select 1 from public.playback_history p
       where p.user_id = v_uid and p.profile_id = v_profile and p.provider = v_provider
         and p.media_id = r ->> 'media_id'
         and p.last_watched_timestamp = (r ->> 'last_watched_timestamp')::bigint
    ) then
      v_accepted := v_accepted || jsonb_build_array(v_profile || '|' || v_provider || '|' || (r ->> 'media_id'));
    end if;
  end loop;
  return v_accepted;
end;
$$;

revoke all on function public.upsert_playback_history_batch_ack(jsonb) from public, anon;
grant execute on function public.upsert_playback_history_batch_ack(jsonb) to authenticated;
