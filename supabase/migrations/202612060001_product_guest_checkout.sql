-- Conserva los datos del cliente nuevo en las ventas de productos y su comprobante.
create or replace function public.register_counter_product_sale_batch_mixed(
  product_lines jsonb,
  target_client_id uuid,
  guest_name text,
  guest_phone text,
  recommended_by_barber_id uuid,
  manual_discount numeric,
  payment_splits jsonb,
  promotion_code text
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  result jsonb;
  sale_identifier uuid;
  guest_claim text;
begin
  if target_client_id is null and length(trim(coalesce(guest_name, ''))) < 3 then
    raise exception 'Registra el nombre completo del titular';
  end if;
  if length(coalesce(guest_phone, '')) > 40 then
    raise exception 'El teléfono no puede superar 40 caracteres';
  end if;

  result := public.register_counter_product_sale_batch_mixed(
    product_lines,
    target_client_id,
    recommended_by_barber_id,
    manual_discount,
    promotion_code,
    payment_splits
  );

  if coalesce((result ->> 'duplicate')::boolean, false) then
    return result;
  end if;

  sale_identifier := nullif(result ->> 'sale_id', '')::uuid;
  if sale_identifier is null then
    raise exception 'No se pudo identificar la venta de productos';
  end if;

  if target_client_id is null then
    guest_claim := upper(substr(encode(extensions.gen_random_bytes(8), 'hex'), 1, 10));
    update public.sales
      set guest_name = nullif(trim(guest_name), ''),
          guest_phone = nullif(trim(guest_phone), ''),
          claim_code = guest_claim
      where id = sale_identifier and client_id is null;
    result := result || jsonb_build_object('claim_code', guest_claim);
  end if;

  return result;
end;
$$;

revoke all on function public.register_counter_product_sale_batch_mixed(jsonb,uuid,text,text,uuid,numeric,jsonb,text) from public;
grant execute on function public.register_counter_product_sale_batch_mixed(jsonb,uuid,text,text,uuid,numeric,jsonb,text) to authenticated;
