import { redirect } from "next/navigation";
import { Bell } from "lucide-react";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { ClientSecondaryPage } from "@/modules/client/client-secondary-page";
import { ClientNotificationInbox } from "@/modules/client/notification-inbox";

export const dynamic = "force-dynamic";

export default async function ClientNotificationsPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/login?next=%2Fmi-cuenta%2Fnotificaciones");

  const capabilities = await getUserCapabilities(user.id);
  if (capabilities.barber) redirect("/barbero/notificaciones");
  if (capabilities.isAdmin) redirect("/admin");
  if (capabilities.isCashier) redirect("/caja");

  const { data, error } = await supabase.from("notifications")
    .select("id,title,body,read_at,created_at")
    .eq("user_id", user.id)
    .order("created_at", { ascending: false })
    .limit(100);

  return <ClientSecondaryPage title="Notificaciones" eyebrow="CENTRO DE AVISOS">
    <section className="portal-card client-secondary-card client-full-notifications">
      <div className="portal-title"><Bell /><div><small>CENTRO DE AVISOS</small><h2>Tus notificaciones</h2></div></div>
      <p>Revisa las novedades de tus reservas, mensajes y puntos. Mantén presionado un aviso para seleccionarlo.</p>
      {error ? <p role="alert">No se pudieron cargar tus notificaciones.</p> : <ClientNotificationInbox userId={user.id} items={data ?? []} />}
    </section>
  </ClientSecondaryPage>;
}
