import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { Activity, Banknote, CalendarClock, Clock3, History, Images, UserRoundPen } from "lucide-react";
import { Brand } from "@/components/brand";
import { ModeSwitcher } from "@/components/mode-switcher";
import { PanelExperience, PanelMobileLogout, PanelMobileMenuButton, PanelMobileScrim, PanelMobileSidebarClose, PanelResponsiveSidebar, PanelThemeSelector, PanelViewportPortal } from "@/modules/panel/panel-experience";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { DEFAULT_BUSINESS_TIMEZONE } from "@/lib/business-hours";
import { businessDayRange, zonedDateTimeToDate } from "@/lib/business-time";
import { AppointmentStatusActions } from "./appointment-status-actions";
import { PublicProfileManager } from "./public-profile-manager";
import { BARBER_NAVIGATION, type BarberSection } from "./contracts";
import { StaggerContainer } from "@/components/stagger-animations";
import { PanelBottomNavigation, type PanelNavigationItem } from "@/components/panel-bottom-navigation";
import { BarberBalancePanel } from "./barber-balance-panel";
import { TypewriterHeading } from "@/components/typewriter-heading";
import { publicMediaUrl } from "@/lib/public-media";
import { Bell, BadgeCheck, CircleAlert, Mail, Phone, Settings2 } from "lucide-react";

export const dynamic = "force-dynamic";

const sectionInfo: Record<BarberSection, { eyebrow: string; title: string; description: string }> = {
  agenda: { eyebrow: "TU ESTACIÓN", title: "Inicio", description: "Agenda, atenciones y el resumen de tu jornada." },
  perfil: { eyebrow: "CUENTA PERSONAL", title: "Mi perfil", description: "Consulta tus datos y tu presentación profesional." },
  balance: { eyebrow: "CONTROL PERSONAL", title: "Balance económico", description: "Comisiones acumuladas por servicios y ventas." },
  trabajos: { eyebrow: "PORTAFOLIO", title: "Mis trabajos", description: "Tus publicaciones y sus imágenes." },
};

const barberNavigationIcons = { agenda: CalendarClock, perfil: UserRoundPen, balance: Banknote, trabajos: Images } as const;

function BarberMobileNavigation({ section }: { section: BarberSection }) {
  const replaceNavigation = section !== "agenda";
  const items: PanelNavigationItem[] = BARBER_NAVIGATION.map(item => {
    const Icon = barberNavigationIcons[item.id];
    return { ...item, icon: <Icon /> };
  });
  return <PanelViewportPortal><PanelBottomNavigation items={items} activeId={section} replace={replaceNavigation} className="barber-bottom-nav" ariaLabel="Accesos rápidos de peluquero" /></PanelViewportPortal>;
}
function groupAppointmentsByBusinessDay<T extends { starts_at: string }>(appointments: T[], timezone: string) {
  const groups = new Map<string, T[]>();
  const keyFormatter = new Intl.DateTimeFormat("en-US", {
    timeZone: timezone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  });

  for (const appointment of appointments) {
    const parts = keyFormatter.formatToParts(new Date(appointment.starts_at));
    const part = (type: Intl.DateTimeFormatPartTypes) => parts.find(item => item.type === type)?.value ?? "";
    const key = `${part("year")}-${part("month")}-${part("day")}`;
    const dayAppointments = groups.get(key) ?? [];
    dayAppointments.push(appointment);
    groups.set(key, dayAppointments);
  }

  return [...groups.entries()].map(([key, dayAppointments]) => ({
    key,
    label: new Intl.DateTimeFormat("es-BO", {
      weekday: "long",
      day: "numeric",
      month: "long",
      timeZone: timezone,
    }).format(new Date(dayAppointments[0].starts_at)),
    appointments: dayAppointments,
  }));
}

function appointmentStatusLabel(status: string) {
  return ({
    requested: "Solicitada",
    confirmed: "Confirmada",
    in_progress: "En atención",
    pending_payment: "Pendiente de pago",
    pending_client_confirmation: "Cambio pendiente de confirmar",
  } as Record<string, string>)[status] ?? status;
}

export async function BarberView({ section }: { section: BarberSection }) {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/admin/login");
  const capabilities = await getUserCapabilities(user.id);
  if (!capabilities.barber) notFound();

  const { data: businessSettings } = await supabase.from("business_settings").select("timezone").eq("id", true).maybeSingle();
  const businessTimezone = String(businessSettings?.timezone ?? DEFAULT_BUSINESS_TIMEZONE);
  const now = new Date();
  const requestTime = now.toISOString();
  const { date: workDate, start, end } = businessDayRange(now, businessTimezone);
  const weekEnd = new Date(end.getTime() + 6 * 24 * 60 * 60 * 1000);
  const monthStart = zonedDateTimeToDate(`${workDate.slice(0, 8)}01T00:00:00`, businessTimezone);
  const [appointmentsResult, weekAppointmentsResult, earnings, payouts, profileResult, galleryResult, accountProfileResult, servicesResult, productsResult, discounts, unreadNotificationsResult] = await Promise.all([
    supabase.from("appointments").select("id,service_id,starts_at,ends_at,status,service_name_snapshot,client_name_snapshot,notes,reference_image_path").eq("barber_id", capabilities.barber.id).gte("starts_at", start.toISOString()).lt("starts_at", end.toISOString()).order("starts_at"),
    section === "agenda" ? supabase.from("appointments").select("id,starts_at,status,service_name_snapshot,client_name_snapshot").eq("barber_id", capabilities.barber.id).gte("starts_at", requestTime).lt("starts_at", weekEnd.toISOString()).order("starts_at") : Promise.resolve({ data: [] }),
    section === "balance" ? supabase.from("barber_earnings").select("id,kind,amount,status,created_at,sale_items(name_snapshot,quantity)").eq("barber_id", capabilities.barber.id).order("created_at", { ascending: false }) : Promise.resolve({ data: [] }),
    section === "balance" ? supabase.from("payouts").select("id,period_start,period_end,commission_amount,incentive_amount,reimbursement_amount,deduction_amount,total_amount,status,paid_at").eq("barber_id", capabilities.barber.id).order("created_at", { ascending: false }).limit(20) : Promise.resolve({ data: [] }),
    ["perfil", "trabajos"].includes(section) ? supabase.from("barber_profiles").select("id,display_name,bio,specialties,photo_path").eq("id", capabilities.barber.id).single() : Promise.resolve({ data: null }),
    ["perfil", "trabajos"].includes(section) ? supabase.from("gallery_posts").select("id,title,description,status,source_type,source_url,created_at,image_path,image_paths").eq("barber_id", capabilities.barber.id).eq("created_by", user.id).order("created_at", { ascending: false }).limit(30) : Promise.resolve({ data: [] }),
    section === "perfil" ? supabase.from("profiles").select("email,phone,status,no_show_count,is_blacklisted,is_blocked").eq("id", user.id).maybeSingle() : Promise.resolve({ data: null }),
    section === "agenda" ? supabase.from("services").select("id,name,price").eq("status", "active").order("name") : Promise.resolve({ data: [] }),
    section === "agenda" ? supabase.from("products").select("id,name,price,stock").eq("status", "active").gt("stock", 0).order("name") : Promise.resolve({ data: [] }),
    section === "balance" ? supabase.from("discount_applications").select("id,name_snapshot,eligible_base,discount_amount,barber_discount_share,business_discount_share,created_at").eq("barber_id",capabilities.barber.id).gte("created_at",monthStart.toISOString()).order("created_at",{ascending:false}).limit(30) : Promise.resolve({ data: [] }),
    section === "agenda" ? supabase.from("notifications").select("id", { count: "exact", head: true }).eq("user_id", user.id).is("read_at", null) : Promise.resolve({ count: 0 }),
  ]);

  const appointments = appointmentsResult.data ?? [];
  const weekAppointmentsResultData = weekAppointmentsResult.data ?? [];
  const appointmentIds = [...new Set([...appointments, ...weekAppointmentsResultData].map(item => item.id))];
  const appointmentClientsResult = section === "agenda" && appointmentIds.length
    ? await supabase.rpc("get_barber_appointment_clients", { target_appointment_ids: appointmentIds })
    : { data: [] };
  const appointmentClientRows = (appointmentClientsResult.data ?? []) as Array<{ appointment_id: string; full_name: string | null; phone: string | null; is_blacklisted: boolean }>;
  const clientByAppointmentId = new Map(appointmentClientRows.map(item => [item.appointment_id, item] as const));
  const active = appointments.filter((item) => !["canceled", "completed", "no_show", "needs_reschedule"].includes(item.status));
  const weekAppointments = weekAppointmentsResultData.filter(item => !["canceled", "completed", "no_show", "needs_reschedule"].includes(item.status));
  const weekAppointmentGroups = groupAppointmentsByBusinessDay(weekAppointments, businessTimezone);
  const nextAppointment = weekAppointments.find(item => new Date(item.starts_at).getTime() >= now.getTime());
  const info = section === "agenda"
    ? { ...sectionInfo.agenda, title: `Hola, ${capabilities.barber.display_name || "peluquero"}` }
    : sectionInfo[section];
  const replaceNavigation = section !== "agenda";

  return <PanelExperience surface="barber" accountUserId={user.id} accountRole="barber" chatInHeader><main className="dash-workspace barber-portal">
    <header className="admin-header dash-header">
      <PanelMobileMenuButton />
      <div className="dash-brand"><Brand linked={false} subtitle="BARBER-SHOP" /><span className="dash-live"><i /> AGENDA SINCRONIZADA</span></div>
      <ModeSwitcher current="barber" isAdmin={capabilities.isAdmin} hasBarber isCashier={capabilities.isCashier} showClient={false} />
      <div className="dash-user"><span className="dash-avatar">{(user.email ?? "LC").slice(0, 2).toUpperCase()}</span><span>{user.email}<small>Peluquero · {capabilities.barber.display_name}</small></span></div>
    </header>
    <div className="admin-layout barber-layout">
      <PanelResponsiveSidebar>
      <aside className="admin-nav dash-sidebar">
        <div className="dash-sidebar-head"><p>MI ESTACIÓN</p><PanelMobileSidebarClose /></div>
        <nav>
          <Link replace={replaceNavigation} className={section === "agenda" ? "active" : ""} href="/barbero"><CalendarClock /><span>Inicio</span>{section === "agenda" && <i />}</Link>
          <Link replace={replaceNavigation} className={section === "trabajos" ? "active" : ""} href="/barbero/trabajos"><Images /><span>Publicar trabajos</span>{section === "trabajos" && <i />}</Link>
          <Link replace={replaceNavigation} className={section === "balance" ? "active" : ""} href="/barbero/balance"><Banknote /><span>Balance</span>{section === "balance" && <i />}</Link>
          <Link replace={replaceNavigation} className={section === "perfil" ? "active" : ""} href="/barbero/perfil"><UserRoundPen /><span>Perfil</span>{section === "perfil" && <i />}</Link>
        </nav>
        <div className="dash-sidebar-foot"><PanelThemeSelector /><PanelMobileLogout /></div>
      </aside>
      <PanelMobileScrim />
      </PanelResponsiveSidebar>
      <section className="barber-content">
        <section className="portal-hero dash-role-hero"><div><p className="eyebrow">{info.eyebrow}</p><TypewriterHeading text={info.title} /><p>{info.description}</p></div><div className="barber-pulse"><span><i />{active.length} citas activas</span>{section === "agenda" ? <Clock3 /> : section === "balance" ? <Banknote /> : section === "trabajos" ? <Images /> : <UserRoundPen />}{section === "agenda" && <Link className="barber-notification-link" href="/barbero/notificaciones" aria-label={unreadNotificationsResult.count ? `Notificaciones, ${unreadNotificationsResult.count} sin leer` : "Notificaciones"}><Bell />{Boolean(unreadNotificationsResult.count) && <span>{(unreadNotificationsResult.count ?? 0) > 99 ? "99+" : unreadNotificationsResult.count}</span>}</Link>}</div></section>
        <StaggerContainer className="portal-grid dash-portal-grid">
          {section === "agenda" && <>
            <section className="portal-card"><div className="portal-title"><Activity /><h2>Resumen de hoy</h2></div><strong className="daily-appointment-count">{active.length}</strong><p>cita(s) pendientes o en proceso.</p></section>
            <section className="portal-card"><div className="portal-title"><Clock3 /><h2>Próxima cita</h2></div>{nextAppointment ? <div className="next-appointment"><strong>{nextAppointment.service_name_snapshot}</strong><span>{new Intl.DateTimeFormat("es-BO", { weekday: "short", day: "numeric", month: "short", timeStyle: "short", timeZone: businessTimezone }).format(new Date(nextAppointment.starts_at))}</span></div> : <p className="portal-empty">No tienes citas próximas en los siguientes 7 días.</p>}</section>
            <section className="portal-card portal-wide"><div className="portal-title"><CalendarClock /><div><small>HOY</small><h2>Cola de clientes</h2></div></div><div className="portal-list agenda-list">{active.length ? active.map((item) => { const client = clientByAppointmentId.get(item.id); return <article key={item.id}><span className="agenda-time">{new Intl.DateTimeFormat("es-BO", { timeStyle: "short", timeZone: businessTimezone }).format(new Date(item.starts_at))}</span><div><strong>{client?.full_name ?? item.client_name_snapshot ?? "Cliente"}</strong><span>{item.service_name_snapshot} · {appointmentStatusLabel(item.status)}</span>{client?.phone && <small>{client.phone}</small>}{client?.is_blacklisted && <small className="portal-warning">Alerta de inasistencias</small>}</div><AppointmentStatusActions id={item.id} status={item.status} defaultServiceId={item.service_id ?? ""} services={servicesResult.data ?? []} products={productsResult.data ?? []} /></article>; }) : <p className="portal-empty">No hay citas activas para hoy.</p>}</div></section>
            <section className="portal-card portal-wide"><div className="portal-title"><History /><div><small>PRÓXIMOS 7 DÍAS</small><h2>Agenda semanal</h2></div></div>{weekAppointmentGroups.length ? <div className="agenda-week">{weekAppointmentGroups.map(group => <section className="agenda-day-group" key={group.key}><header className="agenda-day-heading"><h3>{group.label}</h3><span>{group.appointments.length} {group.appointments.length === 1 ? "cita" : "citas"}</span></header><div className="portal-list agenda-list agenda-day-list">{group.appointments.map(item => { const client = clientByAppointmentId.get(item.id); return <article key={item.id}><span className="agenda-time">{new Intl.DateTimeFormat("es-BO", { timeStyle: "short", timeZone: businessTimezone }).format(new Date(item.starts_at))}</span><div><strong>{client?.full_name ?? item.client_name_snapshot ?? "Cliente"}</strong><span>{item.service_name_snapshot} · {appointmentStatusLabel(item.status)}</span>{client?.phone && <small>{client.phone}</small>}</div></article>; })}</div></section>)}</div> : <p className="portal-empty">No tienes citas próximas esta semana.</p>}</section>
          </>}

          {section === "perfil" && profileResult.data && <section className="portal-card portal-wide barber-account-profile">
            <PublicProfileManager userId={user.id} profile={profileResult.data} gallery={galleryResult.data ?? []} view="profile" timezone={businessTimezone} />
            <section className="barber-account-details" aria-labelledby="barber-account-heading">
              <div className="portal-title"><BadgeCheck /><div><small>CUENTA PERSONAL</small><h2 id="barber-account-heading">Tu cuenta</h2></div></div>
              <dl>
                <div><dt><Mail /> Correo</dt><dd>{accountProfileResult.data?.email ?? user.email ?? "Pendiente de registrar"}</dd></div>
                <div><dt><Phone /> Teléfono</dt><dd>{accountProfileResult.data?.phone ?? "Pendiente de registrar"}</dd></div>
                <div><dt><BadgeCheck /> Estado</dt><dd><span className="barber-account-status" data-active={accountProfileResult.data?.status === "active"}>{accountProfileResult.data?.status === "active" ? "Activo" : accountProfileResult.data?.status ?? "Pendiente"}</span></dd></div>
                <div><dt><CircleAlert /> Inasistencias</dt><dd>{accountProfileResult.data?.no_show_count ?? 0}</dd></div>
              </dl>
              {accountProfileResult.data?.is_blacklisted && <p className="portal-warning">La cuenta tiene una alerta por inasistencias.</p>}
              {accountProfileResult.data?.is_blocked && <p className="portal-warning">Las nuevas reservas están bloqueadas. Contacta al administrador.</p>}
              <div className="barber-account-links">
                <Link href="/barbero/notificaciones"><Bell /> Notificaciones</Link>
                <Link href="/barbero/configuracion-avisos"><Settings2 /> Configurar avisos</Link>
              </div>
              <section className="barber-account-preferences" aria-label="Preferencias y ayuda">
                <div><strong>Preferencias y ayuda</strong><small>Personaliza la apariencia de la aplicación.</small></div>
                <PanelThemeSelector compact />
                <PanelMobileLogout />
              </section>
            </section>
          </section>}

          {section === "trabajos" && profileResult.data && <section className="portal-card portal-wide"><PublicProfileManager userId={user.id} profile={profileResult.data} gallery={galleryResult.data ?? []} view="gallery" timezone={businessTimezone} /></section>}

          {section === "balance" && <BarberBalancePanel earnings={earnings.data ?? []} payouts={payouts.data ?? []} discounts={discounts.data ?? []} timezone={businessTimezone} />}
        </StaggerContainer>
      </section>
    </div>
    <BarberMobileNavigation section={section} />
  </main></PanelExperience>;
}
