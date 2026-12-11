-- Make a newly confirmed booking clear in the barber's notification inbox.
-- The existing appointments_notify_users trigger already calls this function.
create or replace function public.notify_appointment_change()
returns trigger language plpgsql security definer set search_path=''
as $$
declare
  barber_user uuid;
  notification_kind text;
  notification_key text;
  barber_title text;
begin
  notification_kind := case when tg_op = 'INSERT' then 'appointment' else 'appointment_update' end;
  notification_key := 'appointment:' || new.id::text || ':' || new.status || ':' || new.starts_at::text;

  if tg_op = 'INSERT'
     and new.client_id is not null
     and new.client_id is distinct from auth.uid() then
    perform public.create_user_notification(
      new.client_id,
      notification_kind,
      'Nueva cita registrada',
      new.service_name_snapshot || ' · ' || to_char(new.starts_at at time zone 'America/La_Paz', 'DD/MM HH24:MI'),
      jsonb_build_object('dedupe_key', notification_key, 'appointment_id', new.id)
    );
  end if;

  select bp.user_id into barber_user
  from public.barber_profiles bp
  where bp.id = new.barber_id;

  if tg_op = 'INSERT' and new.status = 'confirmed' then
    barber_title := 'Nueva reserva confirmada';
  elsif tg_op = 'INSERT' then
    barber_title := 'Nueva cita asignada';
  elsif new.status = 'confirmed' and old.status is distinct from new.status then
    barber_title := 'Reserva confirmada';
  else
    barber_title := 'Cita actualizada';
  end if;

  if barber_user is not null then
    perform public.create_user_notification(
      barber_user,
      notification_kind,
      barber_title,
      coalesce(new.client_name_snapshot, 'Cliente') || ' · ' || new.service_name_snapshot || ' · ' || to_char(new.starts_at at time zone 'America/La_Paz', 'DD/MM HH24:MI'),
      jsonb_build_object('dedupe_key', notification_key, 'appointment_id', new.id)
    );
  end if;

  return new;
end;
$$;

-- Keep the native screens synchronized after changes made by clients, cashiers,
-- administrators, or another signed-in device.
do $$
declare
  target_table text;
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    foreach target_table in array array[
      'notifications',
      'appointments',
      'business_settings',
      'services',
      'products',
      'profiles',
      'barber_profiles',
      'gallery_posts',
      'barber_earnings',
      'payouts',
      'discount_applications'
    ] loop
      if to_regclass('public.' || quote_ident(target_table)) is not null
         and not exists (
           select 1 from pg_publication_tables
           where pubname = 'supabase_realtime'
             and schemaname = 'public'
             and tablename = target_table
         ) then
        execute format('alter publication supabase_realtime add table public.%I', target_table);
      end if;
    end loop;
  end if;
end;
$$;
