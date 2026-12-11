import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, Bell } from "lucide-react";
import { PanelExperience } from "@/modules/panel/panel-experience";
import { ClientNotificationInbox } from "@/modules/client/notification-inbox";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";

export const dynamic = "force-dynamic";

export default async function BarberNotificationsPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/login?next=%2Fbarbero%2Fnotificaciones");
  const capabilities = await getUserCapabilities(user.id);
  if (!capabilities.barber) redirect(capabilities.isAdmin ? "/admin" : capabilities.isCashier ? "/caja" : "/mi-cuenta");

  const { data, error } = await supabase.from("notifications")
    .select("id,title,body,read_at,created_at")
    .eq("user_id", user.id)
    .order("created_at", { ascending: false })
    .limit(100);

  return <PanelExperience surface="barber" accountUserId={user.id} accountRole="barber" chatInHeader>
    <main className="portal-shell panel-client-shell client-secondary-page barber-notification-page">
      <header className="client-secondary-hero">
        <Link className="client-secondary-back" href="/barbero/perfil" aria-label="Volver a mi perfil"><ArrowLeft /></Link>
        <h1>Notificaciones</h1>
        <Link className="client-secondary-home" href="/barbero">Inicio</Link>
      </header>
      <div className="client-secondary-content">
        <section className="portal-card client-secondary-card client-full-notifications">
          <div className="portal-title"><Bell /><div><small>CENTRO DE AVISOS</small><h2>Tus notificaciones</h2></div></div>
          <p>Revisa reservas, mensajes y liquidaciones. Mantén presionado un aviso para seleccionarlo.</p>
          {error ? <p role="alert">No se pudieron cargar tus notificaciones.</p> : <ClientNotificationInbox userId={user.id} items={data ?? []} />}
        </section>
      </div>
    </main>
  </PanelExperience>;
}
