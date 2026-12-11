-- The Android client keeps one account-scoped Realtime channel and invalidates
-- its cached screens from these table changes. RLS still controls which rows
-- each authenticated user is allowed to receive.
do $$
declare
  target_table text;
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    foreach target_table in array array[
      'appointments',
      'barber_earnings',
      'barber_profiles',
      'business_hours',
      'business_settings',
      'customer_barber_loyalty_accounts',
      'discount_applications',
      'gallery_posts',
      'loyalty_transactions',
      'notifications',
      'payouts',
      'profiles',
      'product_reservations',
      'products',
      'sales',
      'services'
    ] loop
      if to_regclass('public.' || quote_ident(target_table)) is not null
         and not exists (
           select 1
           from pg_publication_tables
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
