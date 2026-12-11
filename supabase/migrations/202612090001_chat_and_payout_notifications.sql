-- Notify the other members of a conversation when a message is sent.
create or replace function public.notify_message_participants()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  recipient_user uuid;
begin
  for recipient_user in
    select participant.user_id
    from public.conversation_participants participant
    where participant.conversation_id = new.conversation_id
      and participant.user_id is distinct from new.sender_id
  loop
    perform public.create_user_notification(
      recipient_user,
      'message',
      'Nuevo mensaje',
      left(new.body, 180),
      jsonb_build_object(
        'dedupe_key', 'message:' || new.id::text,
        'message_id', new.id,
        'conversation_id', new.conversation_id
      )
    );
  end loop;
  return new;
end;
$$;

drop trigger if exists messages_notify_participants on public.messages;
create trigger messages_notify_participants
after insert on public.messages
for each row execute function public.notify_message_participants();

-- Notify a barber when a cashier marks a payout as paid.
create or replace function public.notify_barber_payout_paid()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  barber_user uuid;
begin
  if new.status = 'paid' and old.status is distinct from new.status then
    select barber.user_id into barber_user
    from public.barber_profiles barber
    where barber.id = new.barber_id;

    if barber_user is not null then
      perform public.create_user_notification(
        barber_user,
        'payout',
        'Liquidación pagada',
        'Recibiste Bs ' || trim(to_char(new.total_amount, 'FM999999990.00')),
        jsonb_build_object(
          'dedupe_key', 'payout:' || new.id::text || ':' || coalesce(new.paid_at::text, now()::text),
          'payout_id', new.id,
          'amount', new.total_amount
        )
      );
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists payouts_notify_barber_paid on public.payouts;
create trigger payouts_notify_barber_paid
after update of status on public.payouts
for each row execute function public.notify_barber_payout_paid();

-- Give the barber a clear message when a client cancels an appointment.
create or replace function public.notify_appointment_change()
returns trigger
language plpgsql
security definer
set search_path = ''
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

  select barber.user_id into barber_user
  from public.barber_profiles barber
  where barber.id = new.barber_id;

  if tg_op = 'INSERT' and new.status = 'confirmed' then
    barber_title := 'Nueva reserva confirmada';
  elsif tg_op = 'INSERT' then
    barber_title := 'Nueva cita asignada';
  elsif new.status = 'confirmed' and old.status is distinct from new.status then
    barber_title := 'Reserva confirmada';
  elsif new.status = 'canceled' and old.status is distinct from new.status then
    barber_title := case
      when new.client_id = auth.uid() then 'Cita cancelada por el cliente'
      else 'Cita cancelada'
    end;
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
