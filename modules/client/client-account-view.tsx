import Link from "next/link";
import { redirect } from "next/navigation";
import { formatBookingDateTime } from "@/lib/business-time";
import { Home, Images, PackageCheck, Star, UserRound } from "lucide-react";
import type { ReactNode } from "react";
import { BusinessStatus } from "@/components/business-status";
import { ProductCatalog } from "@/components/product-catalog";
import { GalleryCatalog } from "@/components/gallery-catalog";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { getPublicGallery, getPublicProducts, type PublicGalleryItem } from "@/lib/public-data";
import { DEFAULT_BUSINESS_TIMEZONE, resolveBusinessStatus, type BusinessHour } from "@/lib/business-hours";
import { StaggerContainer } from "@/components/stagger-animations";
import { PanelBottomNavigation, type PanelNavigationItem } from "@/components/panel-bottom-navigation";
import {
  PanelExperience,
  PanelViewportPortal,
} from "@/modules/panel/panel-experience";
import { CLIENT_NAVIGATION, type ClientSection } from "./contracts";
import { ClientHomeView } from "./client-home-view";
import { ClientFloatingHeader } from "./client-floating-header";
import { ClientPointsView } from "./client-points-view";
import { ClientProfileScreen } from "./client-profile-screen";

export async function ClientAccountView({ section }: { section: ClientSection }) {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) {
    const destination = section === "inicio" ? "/mi-cuenta" : `/mi-cuenta/${section}`;
    redirect(`/login?next=${encodeURIComponent(destination)}`);
  }
  const capabilities = await getUserCapabilities(user.id);
  if (capabilities.isAdmin) redirect("/admin");
  if (capabilities.isCashier) redirect("/caja");
  if (capabilities.barber) redirect("/barbero");

  if (section === "productos") {
    const [{ data, error }, products, settings] = await Promise.all([
      supabase.from("product_reservations").select("id,quantity,price_snapshot,expires_at,products(name)")
        .eq("client_id", user.id).eq("status", "reserved").gt("expires_at", new Date().toISOString()).order("created_at", { ascending: false }),
      getPublicProducts(),
      supabase.from("business_settings").select("timezone").eq("id", true).maybeSingle(),
    ]);
    const timezone = settings.data?.timezone ?? DEFAULT_BUSINESS_TIMEZONE;
    const reservations = (data ?? []).map((item) => {
      const relation = item.products as { name?: string } | { name?: string }[] | null;
      const product = Array.isArray(relation) ? relation[0] : relation;
      return {
        id: item.id,
        productName: product?.name ?? "Producto",
        quantity: item.quantity,
        unitPrice: Number(item.price_snapshot),
        expiresAt: item.expires_at,
        expiresLabel: formatBookingDateTime(new Date(item.expires_at), timezone),
      };
    });

    return <ClientSectionFrame userId={user.id} section={section} className="client-products-screen" eyebrow="CATÁLOGO" title="Productos" description="Revisa fotos, presentación, existencias y precios. Aparta artículos durante 24 horas.">
      <section id="productos" aria-label="Catálogo de productos">
        <ProductCatalog products={products} reservations={reservations} reservationsError={Boolean(error)} />
      </section>
    </ClientSectionFrame>;
  }

  if (section === "puntos") {
    await supabase.rpc("refresh_my_barber_loyalty");
    const [profile, balances, movements, settings] = await Promise.all([
      supabase.from("profiles").select("referral_code").eq("id", user.id).maybeSingle(),
      supabase.from("customer_barber_loyalty_accounts").select("barber_id,balance,lifetime_earned,lifetime_redeemed,barber_profiles(display_name)").eq("user_id", user.id).order("balance", { ascending: false }),
      supabase.from("loyalty_transactions").select("id,points,reason,created_at,barber_id_snapshot,barber_profiles(display_name)").eq("user_id", user.id).or("barber_id.not.is.null,barber_id_snapshot.not.is.null").order("created_at", { ascending: false }).limit(20),
      supabase.from("business_settings").select("timezone").eq("id", true).maybeSingle(),
    ]);

    return <ClientSectionFrame userId={user.id} section={section} className="client-points-screen" eyebrow="FIDELIZACIÓN" title="Puntos y recompensas" description="Cada peluquero mantiene su propio saldo. Consulta tus cuentas y movimientos aquí.">
      <ClientPointsView
        balances={balances.data ?? []}
        movements={movements.data ?? []}
        referralCode={profile.data?.referral_code}
        timezone={settings.data?.timezone ?? DEFAULT_BUSINESS_TIMEZONE}
        balancesUnavailable={Boolean(balances.error)}
        movementsUnavailable={Boolean(movements.error)}
      />
    </ClientSectionFrame>;
  }

  if (section === "inicio") await supabase.rpc("refresh_my_barber_loyalty");
  const requestTime = new Date().toISOString();
  const [profile, appointments, businessSettings, businessHours, gallery, unreadNotifications] = await Promise.all([
    section === "inicio" || section === "perfil" ? supabase.from("profiles").select("full_name,email,phone,avatar_url,status,no_show_count,is_blacklisted,is_blocked").eq("id", user.id).maybeSingle() : Promise.resolve({ data: null }),
    section === "inicio" ? supabase.from("appointments").select("id,starts_at,status,price_snapshot,service_name_snapshot,barber_name_snapshot,barber_profiles!appointments_barber_id_fkey(display_name)").eq("client_id", user.id).gte("starts_at", requestTime).in("status", ["requested", "confirmed", "in_progress", "pending_payment", "pending_client_confirmation", "needs_reschedule"]).order("starts_at", { ascending: true }).limit(1) : Promise.resolve({ data: [] }),
    supabase.from("business_settings").select("business_status,status_message,timezone").eq("id", true).maybeSingle(),
    supabase.from("business_hours").select("*").order("weekday"),
    section === "inicio" || section === "galeria" ? getPublicGallery() : Promise.resolve([]),
    section === "inicio" ? supabase.from("notifications").select("id", { count: "exact", head: true }).eq("user_id", user.id).is("read_at", null) : Promise.resolve({ count: 0 }),
  ]);

  const clientBusinessHours = (businessHours.data ?? []) as BusinessHour[];
  const clientBusinessTimezone = String(businessSettings.data?.timezone ?? DEFAULT_BUSINESS_TIMEZONE);
  const clientConfiguredStatus = String(businessSettings.data?.business_status ?? "open");
  const clientInitialStatus = resolveBusinessStatus(clientConfiguredStatus, clientBusinessHours, clientBusinessTimezone);
  const businessStatus = <BusinessStatus configuredStatus={clientConfiguredStatus} initialStatus={clientInitialStatus} statusMessage={String(businessSettings.data?.status_message ?? "")} timezone={clientBusinessTimezone} hours={clientBusinessHours} variant="client" />;

  if (section === "inicio") {
    return <PanelExperience surface="client" accountUserId={user.id} accountRole="client" chatInHeader>
      <ClientHomeView
        profile={profile.data}
        accountEmail={user.email}
        appointment={appointments.data?.[0]}
        unreadNotificationCount={unreadNotifications.count ?? 0}
        timezone={clientBusinessTimezone}
        businessStatus={businessStatus}
        works={gallery}
      />
      <PanelViewportPortal><ClientMainNavigation section={section} replaceNavigation={false} variant="mobile" /></PanelViewportPortal>
    </PanelExperience>;
  }

  if (section === "perfil") {
    return <PanelExperience surface="client" accountUserId={user.id} accountRole="client" chatInHeader>
      <ClientProfileScreen profile={profile.data} accountEmail={user.email} />
      <PanelViewportPortal><ClientMainNavigation section={section} replaceNavigation variant="mobile" /></PanelViewportPortal>
    </PanelExperience>;
  }

  return <PanelExperience surface="client" accountUserId={user.id} accountRole="client" chatInHeader><main className="portal-shell panel-client-shell">
    <ClientFloatingHeader eyebrow="PORTAFOLIO DEL EQUIPO" title="Trabajos Legend" description="Estilos publicados por los peluqueros de LEGEND CLUB." />

    <StaggerContainer className="portal-grid client-section-grid client-gallery-page">
      <section className="portal-card portal-wide"><div className="portal-title"><Images /><div><small>PORTAFOLIO DEL EQUIPO</small><h2>Trabajos Legend</h2></div></div><GalleryCatalog items={gallery as PublicGalleryItem[]} /></section>
    </StaggerContainer>

  </main>
  <PanelViewportPortal>
    <ClientMainNavigation section={section} replaceNavigation variant="mobile" />
  </PanelViewportPortal></PanelExperience>;
}

function ClientSectionFrame({ userId, section, eyebrow, title, description, className, children }: {
  userId: string;
  section: "productos" | "puntos";
  eyebrow: string;
  title: string;
  description: string;
  className: string;
  children: ReactNode;
}) {
  return <PanelExperience surface="client" accountUserId={userId} accountRole="client" chatInHeader>
    <main className={`portal-shell panel-client-shell client-section-screen ${className}`}>
      <ClientFloatingHeader eyebrow={eyebrow} title={title} description={description} />
      <div className="client-section-width">
        {children}
      </div>
    </main>
    <PanelViewportPortal><ClientMainNavigation section={section} replaceNavigation variant="mobile" /></PanelViewportPortal>
  </PanelExperience>;
}

const clientNavigationIcons = { inicio: Home, productos: PackageCheck, puntos: Star, perfil: UserRound } as const;

function ClientMainNavigation({ section, replaceNavigation, variant }: { section: ClientSection; replaceNavigation: boolean; variant: "desktop" | "mobile" }) {
  if (variant === "mobile") {
    const items: PanelNavigationItem[] = CLIENT_NAVIGATION.map(item => {
      const Icon = clientNavigationIcons[item.id];
      return { ...item, icon: <Icon /> };
    });
    return <PanelBottomNavigation items={items} activeId={section === "galeria" ? "inicio" : section} replace={replaceNavigation} className="client-bottom-nav" ariaLabel="Navegación principal" />;
  }

  return <nav className="client-desktop-nav" aria-label="Navegación del cliente">
    {CLIENT_NAVIGATION.map(item => { const Icon = clientNavigationIcons[item.id]; const active = section === item.id; return <Link key={item.id} href={item.href} replace={replaceNavigation} aria-label={item.label} aria-current={active ? "page" : undefined} className={active ? "active" : ""}><Icon /><span>{item.label}</span><i /></Link>; })}
  </nav>;
}
