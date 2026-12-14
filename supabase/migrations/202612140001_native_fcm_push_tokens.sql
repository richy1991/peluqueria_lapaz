-- Store one active FCM registration per Android installation.
create table if not exists public.device_push_tokens (
  token text primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists device_push_tokens_user_id_idx
  on public.device_push_tokens(user_id);

alter table public.device_push_tokens enable row level security;

-- Tokens are intentionally unavailable through the client Data API. The app
-- registers and removes its own token through the authenticated RPCs below;
-- only the Edge Function reads tokens to send push messages.
revoke all on table public.device_push_tokens from public, anon, authenticated;
grant select, delete on table public.device_push_tokens to service_role;

create or replace function public.register_device_push_token(p_token text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_user_id uuid := auth.uid();
  normalized_token text := btrim(p_token);
begin
  if current_user_id is null then
    raise exception 'Authentication is required to register a push token.'
      using errcode = '28000';
  end if;

  if normalized_token is null or length(normalized_token) < 20 or octet_length(normalized_token) > 2048 then
    raise exception 'The FCM registration token is invalid.'
      using errcode = '22023';
  end if;

  insert into public.device_push_tokens as existing (token, user_id, created_at, updated_at)
  values (normalized_token, current_user_id, now(), now())
  on conflict (token) do update
    set user_id = excluded.user_id,
        updated_at = now();
end;
$$;

create or replace function public.unregister_device_push_token(p_token text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_user_id uuid := auth.uid();
begin
  if current_user_id is null then
    raise exception 'Authentication is required to remove a push token.'
      using errcode = '28000';
  end if;

  if p_token is null or btrim(p_token) = '' then
    return;
  end if;

  delete from public.device_push_tokens
  where token = btrim(p_token)
    and user_id = current_user_id;
end;
$$;

revoke all on function public.register_device_push_token(text) from public, anon;
revoke all on function public.unregister_device_push_token(text) from public, anon;
grant execute on function public.register_device_push_token(text) to authenticated;
grant execute on function public.unregister_device_push_token(text) to authenticated;
