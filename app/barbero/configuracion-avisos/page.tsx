import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, Bell, Smartphone } from "lucide-react";
import { PanelExperience } from "@/modules/panel/panel-experience";
import { PreferencesForm } from "@/modules/client/preferences-form";
import { PushNotificationSetup } from "@/components/push-notification-setup";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";

export const dynamic = "force-dynamic";

export default async function BarberNotificationSettingsPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/login?next=%2Fbarbero%2Fconfiguracion-avisos");
  const capabilities = await getUserCapabilities(user.id);
  if (!capabilities.barber) redirect(capabilities.isAdmin ? "/admin" : capabilities.isCashier ? "/caja" : "/mi-cuenta");
  const { data: preferences } = await supabase.from("notification_preferences")
    .select("appointment_notifications,promotion_notifications,chat_notifications,system_notifications,muted_all")
    .eq("user_id", user.id)
    .maybeSingle();

  return <PanelExperience surface="barber" accountUserId={user.id} accountRole="barber" chatInHeader>
    <main className="portal-shell panel-client-shell client-secondary-page barber-notification-page">
      <header className="client-secondary-hero">
        <Link className="client-secondary-back" href="/barbero/perfil" aria-label="Volver a mi perfil"><ArrowLeft /></Link>
        <h1>Configuración de avisos</h1>
        <Link className="client-secondary-home" href="/barbero">Inicio</Link>
      </header>
      <div className="client-secondary-content client-history-list">
        <section className="portal-card client-secondary-card"><div className="portal-title"><Bell /><div><small>PERSONALIZACIÓN</small><h2>Tipos de avisos</h2></div></div><p>Elige qué novedades quieres recibir en tu cuenta.</p><PreferencesForm userId={user.id} current={preferences} /></section>
        <section className="portal-card client-secondary-card"><div className="portal-title"><Smartphone /><div><small>ESTE NAVEGADOR</small><h2>Avisos en este dispositivo</h2></div></div><p>Permite avisos push cuando no estés usando la página. El navegador controla el permiso de sonido.</p><PushNotificationSetup userId={user.id} /></section>
      </div>
    </main>
  </PanelExperience>;
}
