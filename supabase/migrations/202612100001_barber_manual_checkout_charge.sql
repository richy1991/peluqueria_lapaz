alter table public.appointment_checkout_details
  add column if not exists extra_charge_amount numeric(10,2),
  add column if not exists extra_charge_description text;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'appointment_checkout_extra_charge_valid'
      and conrelid = 'public.appointment_checkout_details'::regclass
  ) then
    alter table public.appointment_checkout_details
      add constraint appointment_checkout_extra_charge_valid check (
        (extra_charge_amount is null and extra_charge_description is null)
        or (
          extra_charge_amount > 0
          and extra_charge_amount <= 10000
          and extra_charge_description is not null
          and length(trim(extra_charge_description)) between 3 and 160
        )
      );
  end if;
end;
$$;

create or replace function public.send_appointment_to_cashier_v2(
  target_appointment_id uuid,
  actual_service uuid default null,
  suggested_product uuid default null,
  suggested_quantity integer default 1,
  checkout_note text default null,
  charge_amount numeric default null,
  charge_description text default null
) returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  cleaned_description text := nullif(trim(charge_description), '');
begin
  if (charge_amount is null) <> (cleaned_description is null) then
    raise exception 'Completa el monto y el detalle del cargo extra';
  end if;
  if charge_amount is not null and (
    charge_amount <= 0
    or charge_amount > 10000
    or round(charge_amount, 2) <> charge_amount
    or length(cleaned_description) not between 3 and 160
  ) then
    raise exception 'El cargo extra debe tener un detalle de 3 a 160 caracteres y un monto mayor a Bs 0';
  end if;

  perform public.send_appointment_to_cashier(
    target_appointment_id,
    actual_service,
    null,
    suggested_product,
    suggested_quantity,
    checkout_note
  );

  update public.appointment_checkout_details
  set extra_charge_amount = charge_amount,
      extra_charge_description = cleaned_description,
      updated_at = now()
  where appointment_id = target_appointment_id;

  if not found then
    raise exception 'No se pudo guardar el detalle de la atención';
  end if;

  if charge_amount is not null then
    insert into public.audit_logs(actor_id, action, entity, entity_id, data)
    values (
      auth.uid(),
      'appointment_extra_charge_added',
      'appointments',
      target_appointment_id::text,
      jsonb_build_object('amount', charge_amount, 'description', cleaned_description)
    );
  end if;
end;
$$;

revoke all on function public.send_appointment_to_cashier_v2(uuid,uuid,uuid,integer,text,numeric,text) from public;
grant execute on function public.send_appointment_to_cashier_v2(uuid,uuid,uuid,integer,text,numeric,text) to authenticated;
alter function public.send_appointment_to_cashier_v2(uuid,uuid,uuid,integer,text,numeric,text) set search_path = '';

create or replace function public.set_barber_extra_charge_commission()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.item_type = 'custom_charge' and new.checkout_line_key = 'barber-extra-charge' then
    new.commission_percent_snapshot := 50;
    new.commission_amount := round(new.quantity * new.unit_price_snapshot * 0.5, 2);
  end if;
  return new;
end;
$$;

drop trigger if exists sale_items_barber_extra_charge_commission on public.sale_items;
create trigger sale_items_barber_extra_charge_commission
  before insert on public.sale_items
  for each row execute function public.set_barber_extra_charge_commission();
