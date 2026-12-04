import { CashierPageView } from "@/modules/cashier/cashier-page-view";

export const dynamic = "force-dynamic";

export default async function CashierAppointmentSalePage({ params }: { params: Promise<{ appointmentId: string }> }) {
  const { appointmentId } = await params;
  return <CashierPageView section="cobrar-servicio" appointmentId={appointmentId} />;
}
