-- Mobile screens use these events to invalidate their local snapshots and
-- re-read rows through the existing PostgREST RLS policies.
DO $$
DECLARE
  table_name text;
BEGIN
  IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
    FOREACH table_name IN ARRAY ARRAY[
      'profiles',
      'appointments',
      'business_settings',
      'business_hours',
      'gallery_posts',
      'services',
      'barber_profiles',
      'barber_services',
      'products',
      'product_reservations',
      'customer_barber_loyalty_accounts',
      'loyalty_transactions',
      'sales',
      'barber_earnings',
      'payouts'
    ] LOOP
      IF to_regclass('public.' || quote_ident(table_name)) IS NOT NULL
        AND NOT EXISTS (
          SELECT 1
          FROM pg_publication_tables
          WHERE pubname = 'supabase_realtime'
            AND schemaname = 'public'
            AND tablename = table_name
        ) THEN
        EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', table_name);
      END IF;
    END LOOP;
  END IF;
END;
$$;
