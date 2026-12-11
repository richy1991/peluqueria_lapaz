-- Apply the existing fixed incentive when a barber recommendation is added to a service sale.
-- Earnings are still created only after the cashier marks the sale as paid.
drop trigger if exists sale_item_product_recommendation_commission on public.sale_items;

create trigger sale_item_product_recommendation_commission
before insert or update of item_type, recommended_by_barber_id, quantity
on public.sale_items
for each row
execute function public.set_product_sales_commission();
