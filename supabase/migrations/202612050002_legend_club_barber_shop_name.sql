update public.business_settings
set
  business_name = 'LEGEND CLUB Barber-Shop',
  updated_at = timezone('utc', now())
where id = true
  and business_name ilike 'Barber%LEGEND CLUB%';
