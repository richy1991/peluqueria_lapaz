-- Enable asynchronous HTTP requests from notification inserts to the FCM function.
create schema if not exists extensions;
create extension if not exists pg_net with schema extensions;

create or replace function public.dispatch_notification_push()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  project_url text;
  supabase_secret_key text;
begin
  select decrypted_secret into project_url
  from vault.decrypted_secrets
  where name = 'legendclub_supabase_project_url';

  select decrypted_secret into supabase_secret_key
  from vault.decrypted_secrets
  where name = 'legendclub_supabase_secret_key';

  -- Keep notification inserts working until the project secrets are provisioned.
  if project_url is null or supabase_secret_key is null then
    raise warning 'Push webhook is inactive: Supabase Vault secrets are not configured.';
    return new;
  end if;

  perform net.http_post(
    url := rtrim(project_url, '/') || '/functions/v1/send-fcm',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'apikey', supabase_secret_key
    ),
    body := jsonb_build_object(
      'type', tg_op,
      'schema', tg_table_schema,
      'table', tg_table_name,
      'record', to_jsonb(new),
      'old_record', null
    ),
    timeout_milliseconds := 5000
  );

  return new;
end;
$$;

revoke all on function public.dispatch_notification_push() from public, anon, authenticated;

drop trigger if exists notifications_dispatch_push on public.notifications;
create trigger notifications_dispatch_push
after insert on public.notifications
for each row execute function public.dispatch_notification_push();
