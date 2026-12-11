-- Let the signed-in account refresh notification settings changed on another device.
do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime')
     and to_regclass('public.notification_preferences') is not null
     and not exists (
       select 1
       from pg_publication_tables
       where pubname = 'supabase_realtime'
         and schemaname = 'public'
         and tablename = 'notification_preferences'
     ) then
    alter publication supabase_realtime add table public.notification_preferences;
  end if;
end;
$$;
