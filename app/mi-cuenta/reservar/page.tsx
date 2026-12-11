import Link from "next/link";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { getClientBookingData } from "@/lib/public-data";
import { PanelExperience } from "@/modules/panel/panel-experience";
import { BookingFlow } from "@/modules/booking/booking-flow";
import { Brand } from "@/components/brand";

export const dynamic = "force-dynamic";

export default async function ClientBookingPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect(`/login?next=${encodeURIComponent("/mi-cuenta/reservar")}`);

  const capabilities = await getUserCapabilities(user.id);
  if (capabilities.isAdmin) redirect("/admin");
  if (capabilities.isCashier) redirect("/caja");
  if (capabilities.barber) redirect("/barbero");

  const { data: activeAppointment } = await supabase.from("appointments")
    .select("id")
    .eq("client_id", user.id)
    .gte("starts_at", new Date().toISOString())
    .in("status", ["requested", "confirmed", "in_progress", "pending_payment", "pending_client_confirmation", "needs_reschedule"])
    .limit(1)
    .maybeSingle();
  if (activeAppointment) redirect("/mi-cuenta");

  const [booking, profile] = await Promise.all([
    getClientBookingData(),
    supabase.from("profiles").select("full_name,phone").eq("id", user.id).maybeSingle(),
  ]);

  const accountName = profile.data?.full_name?.trim() || user.user_metadata?.full_name || user.email?.split("@")[0] || "Cliente";
  const accountEmail = user.email ?? "";
  const accountInitials = accountName.split(/\s+/).slice(0, 2).map((part: string) => part[0]).join("").toUpperCase();

  return <PanelExperience surface="client" accountUserId={user.id} accountRole="client" chatInHeader>
    {booking?.services.length && booking.barbers.length
      ? <Suspense fallback={<main className="booking-loading">Preparando horarios…</main>}>
          <BookingFlow
            {...booking}
            clientMode
            defaultReturnPath="/mi-cuenta"
            initialUser={{ name: accountName, email: accountEmail, initials: accountInitials, phone: profile.data?.phone }}
          />
        </Suspense>
      : <main className="booking-shell client-booking-shell booking-unavailable">
          <header className="booking-topbar"><Brand /><Link className="close-booking" href="/mi-cuenta">Volver al inicio</Link></header>
          <section><h1>Agenda no disponible</h1><p>No pudimos cargar los servicios y peluqueros. Inténtalo de nuevo en unos minutos.</p><Link href="/mi-cuenta">Volver al inicio</Link></section>
        </main>}
  </PanelExperience>;
}
