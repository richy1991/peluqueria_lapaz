import Link from "next/link";
import { ArrowRight, Bell, CalendarCheck, CalendarDays, Clock3, UserRound } from "lucide-react";
import type { ReactNode } from "react";
import { CancelAppointmentButton, ConfirmReassignmentButton } from "./appointment-actions";
import type { ClientProfile } from "./client-profile-view";
import { PendingPaymentAppointmentDialog } from "./pending-payment-appointment-dialog";
import { WorkCarousel } from "./work-carousel";
import { StaggerContainer } from "@/components/stagger-animations";
import { ClientFloatingHeader } from "./client-floating-header";

type Appointment = {
  id: string;
  starts_at: string;
  status: string;
  price_snapshot: number | string;
  service_name_snapshot: string;
  barber_name_snapshot: string | null;
  barber_profiles: unknown;
};

const labels: Record<string, string> = {
  requested: "Solicitada",
  confirmed: "Confirmada",
  pending_client_confirmation: "Confirma el cambio",
  pending_payment: "Pendiente de pago",
  in_progress: "En curso",
  needs_reschedule: "Por reprogramar",
};

export function ClientHomeView({ profile, accountEmail, appointment, timezone, businessStatus, works, unreadNotificationCount = 0 }: {
  profile: ClientProfile | null;
  accountEmail?: string;
  appointment?: Appointment;
  timezone: string;
  businessStatus: ReactNode;
  works: Array<{ id: string; title: string; image: string }>;
  unreadNotificationCount?: number;
}) {
  const name = profile?.full_name?.trim() || (profile?.email || accountEmail)?.split("@")[0] || "Cliente";

  return (
    <main className="portal-shell panel-client-shell client-account-home">
      <ClientFloatingHeader
        eyebrow="TU CUENTA"
        title={`Hola, ${name}`}
        className="client-home-page-hero"
        contentAfter={businessStatus}
        actions={<Link className="client-notification-link" href="/mi-cuenta/notificaciones" aria-label={unreadNotificationCount ? `Notificaciones, ${unreadNotificationCount} sin leer` : "Notificaciones"}>
          <Bell size={18} aria-hidden="true" />
          {unreadNotificationCount > 0 && <span>{unreadNotificationCount > 99 ? "99+" : unreadNotificationCount}</span>}
        </Link>}
      />

      <StaggerContainer className="client-account-width client-account-content" delays={[80, 180]}>
          <section className="client-account-card client-account-appointment" aria-labelledby="client-account-appointment-title">
            <div className="client-account-card-title">
              <span><CalendarDays size={20} aria-hidden="true" /></span>
              <h2 id="client-account-appointment-title">{appointment ? "Próxima cita" : "Agenda tu cita"}</h2>
              {appointment && <span className="client-account-status" data-status={appointment.status}>{labels[appointment.status] ?? "Registrada"}</span>}
            </div>
            {appointment
              ? <UpcomingAppointment appointment={appointment} timezone={timezone} />
              : <div className="client-account-empty"><BookingLink /></div>}
          </section>

        <section className="client-account-card client-account-works" aria-labelledby="client-account-works-title">
          <div className="client-account-works-heading">
            <div><p>INSPIRACIÓN LEGEND</p><h2 id="client-account-works-title">Trabajos con firma propia</h2></div>
            <Link href="/mi-cuenta/galeria">Ver galería <ArrowRight size={15} aria-hidden="true" /></Link>
          </div>
          <WorkCarousel items={works} href="/mi-cuenta/galeria" />
        </section>

      </StaggerContainer>
    </main>
  );
}

function UpcomingAppointment({ appointment, timezone }: { appointment: Appointment; timezone: string }) {
  const date = new Date(appointment.starts_at);
  const time = new Intl.DateTimeFormat("es-BO", { hour: "2-digit", minute: "2-digit", hourCycle: "h23", timeZone: timezone }).format(date);
  const dayLabel = new Intl.DateTimeFormat("es-BO", { day: "numeric", month: "long", weekday: "long", timeZone: timezone }).format(date);
  const dateTileDay = new Intl.DateTimeFormat("es-BO", { day: "2-digit", timeZone: timezone }).format(date);
  const dateTileMonth = new Intl.DateTimeFormat("es-BO", { month: "short", timeZone: timezone }).format(date).replace(".", "");
  const relation = appointment.barber_profiles as { display_name?: string } | { display_name?: string }[] | null;
  const barber = (Array.isArray(relation) ? relation[0] : relation)?.display_name ?? appointment.barber_name_snapshot;
  const canCancel = ["requested", "confirmed", "pending_client_confirmation"].includes(appointment.status);

  return <>
    <div className="client-account-appointment-info">
      <div className="client-account-date" aria-hidden="true"><strong>{dateTileDay}</strong><span>{dateTileMonth}</span></div>
      <div>
        <h3>{appointment.service_name_snapshot}</h3>
        <time dateTime={appointment.starts_at}><Clock3 size={15} aria-hidden="true" /> {dayLabel} · {time}</time>
        <p><UserRound size={15} aria-hidden="true" /> {barber ?? "Barbero por asignar"}</p>
      </div>
    </div>
    <div className="client-account-appointment-footer">
      <strong>Bs {appointment.price_snapshot}</strong>
      {appointment.status === "pending_payment" && <PendingPaymentAppointmentDialog
        id={appointment.id}
        startsAt={appointment.starts_at}
        serviceName={appointment.service_name_snapshot}
        barberName={barber ?? "Barbero por asignar"}
        price={appointment.price_snapshot}
        timezone={timezone}
      />}
    </div>
    {canCancel && (
      <div className="client-account-appointment-actions">
        {appointment.status === "pending_client_confirmation" && <ConfirmReassignmentButton id={appointment.id} />}
        {canCancel && <CancelAppointmentButton id={appointment.id} />}
      </div>
    )}
  </>;
}

function BookingLink({ label = "Reservar cita" }: { label?: string }) {
  return <Link className="client-account-booking-link" href="/mi-cuenta/reservar"><CalendarCheck size={17} aria-hidden="true" /><span>{label}</span><ArrowRight size={16} aria-hidden="true" /></Link>;
}
