import { notFound, redirect } from "next/navigation";
import { PanelExperience } from "@/modules/panel/panel-experience";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { CashierSettlementDetail, type SettlementDetail, type SettlementHistory } from "@/modules/cashier";
import { DEFAULT_BUSINESS_TIMEZONE } from "@/lib/business-hours";
import { businessDateKey } from "@/lib/business-time";

export const dynamic = "force-dynamic";

export default async function SettlementPage({ params }: { params: Promise<{ barberId: string }> }) {
  const [{ barberId }, supabase] = await Promise.all([params, createClient()]);
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/login");
  const capabilities = await getUserCapabilities(user.id);
  if (!capabilities.isCashier) notFound();

  const [businessSettingsResult, operatorProfileResult] = await Promise.all([
    supabase.from("business_settings").select("timezone").eq("id", true).maybeSingle(),
    supabase.from("profiles").select("full_name").eq("id", user.id).maybeSingle(),
  ]);
  const businessSettings = businessSettingsResult.data;
  const businessTimezone = String(businessSettings?.timezone ?? DEFAULT_BUSINESS_TIMEZONE);
  const workDate = businessDateKey(new Date(), businessTimezone);
  const [barberResult, shiftResult, detailResult, historyResult] = await Promise.all([
    supabase.from("barber_profiles").select("id,display_name").eq("id", barberId).eq("active", true).maybeSingle(),
    supabase.from("cash_shifts").select("id").eq("opened_by", user.id).eq("status", "open").maybeSingle(),
    supabase.rpc("cashier_get_barber_settlement_detail_v3", { target_barber: barberId, work_date: workDate }),
    supabase.from("payouts").select("id,period_start,commission_amount,incentive_amount,deduction_amount,total_amount,status,paid_at,includes_accumulated_incentives").eq("barber_id", barberId).order("created_at", { ascending: false }),
  ]);

  if (!barberResult.data) notFound();
  if (detailResult.error) throw new Error(`No se pudo cargar la liquidación: ${detailResult.error.message}`);

  return <PanelExperience surface="cashier" chatInHeader><CashierSettlementDetail key={`${detailResult.data?.barber?.id ?? barberId}:${detailResult.data?.work_date ?? workDate}:${detailResult.data?.commission_total ?? 0}:${detailResult.data?.incentive_total ?? 0}`}
    userName={String(operatorProfileResult.data?.full_name ?? user.email?.split("@")[0] ?? "Caja")}
    userEmail={user.email ?? "Caja"}
    capabilities={capabilities}
    shiftOpen={Boolean(shiftResult.data)}
    detail={detailResult.data as unknown as SettlementDetail}
    history={(historyResult.data ?? []) as SettlementHistory[]}
    timezone={businessTimezone}
  /></PanelExperience>;
}
