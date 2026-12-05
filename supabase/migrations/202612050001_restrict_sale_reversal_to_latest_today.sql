-- Restrict cashier refunds to the most recent payment of the current business day.
-- The trigger also protects direct table updates and alternate RPC call paths.
create or replace function public.ensure_latest_today_sale_reversal()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  business_timezone text;
  business_today date;
  day_start timestamptz;
  next_day_start timestamptz;
  latest_sale_id uuid;
begin
  select coalesce(nullif(settings.timezone, ''), 'America/La_Paz')
    into business_timezone
  from public.business_settings as settings
  where settings.id = true;

  business_timezone := coalesce(business_timezone, 'America/La_Paz');
  business_today := timezone(business_timezone, now())::date;
  day_start := business_today::timestamp at time zone business_timezone;
  next_day_start := (business_today + 1)::timestamp at time zone business_timezone;

  select sale.id
    into latest_sale_id
  from public.sales as sale
  where sale.status in ('paid', 'refunded')
    and sale.paid_at >= day_start
    and sale.paid_at < next_day_start
  order by sale.paid_at desc, sale.created_at desc, sale.id desc
  limit 1;

  if latest_sale_id is distinct from new.id then
    raise exception 'Solo se puede revertir el último cobro del día actual.';
  end if;

  return new;
end;
$$;

revoke all on function public.ensure_latest_today_sale_reversal() from public;
revoke all on function public.ensure_latest_today_sale_reversal() from anon;
revoke all on function public.ensure_latest_today_sale_reversal() from authenticated;

drop trigger if exists sales_restrict_reversal_to_latest_today on public.sales;
create trigger sales_restrict_reversal_to_latest_today
  before update of status on public.sales
  for each row
  when (old.status = 'paid' and new.status = 'refunded')
  execute function public.ensure_latest_today_sale_reversal();
