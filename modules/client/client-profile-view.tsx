import Link from "next/link";
import { BadgeCheck, Bell, ChevronRight, CircleAlert, History, Mail, Phone, Settings2, UserRoundPen } from "lucide-react";
import { PanelMobileLogout, PanelThemeSelector } from "@/modules/panel/panel-experience";

export type ClientProfile = {
  full_name: string | null;
  email: string | null;
  phone: string | null;
  avatar_url: string | null;
  status: string | null;
  no_show_count: number | null;
  is_blacklisted: boolean;
  is_blocked: boolean;
};

const accountStatuses: Record<string, string> = {
  active: "Activa",
  inactive: "Inactiva",
  deactivated: "Desactivada",
  suspended: "Suspendida",
};

export function ClientProfileDetails({ profile, accountEmail }: { profile: ClientProfile | null; accountEmail?: string }) {
  const email = profile?.email || accountEmail;
  const status = profile?.status;

  return <div className="client-profile-sections">
    <section id="datos-personales" className="account-profile-card client-profile-account" aria-labelledby="account-profile-data" data-profile-card>
      <header className="account-profile-card-heading">
        <div className="account-profile-card-copy">
          <h2 id="account-profile-data">Tu cuenta</h2>
          <p>Datos de tu perfil</p>
        </div>
        <nav className="client-profile-actions" aria-label="Accesos de tu cuenta">
          <Link href="/mi-cuenta/editar-perfil" aria-label="Editar perfil" title="Editar perfil"><UserRoundPen size={19} aria-hidden="true" /></Link>
          <Link href="/mi-cuenta/notificaciones" aria-label="Notificaciones" title="Notificaciones"><Bell size={19} aria-hidden="true" /></Link>
          <Link href="/mi-cuenta/configuracion-avisos" aria-label="Configurar avisos" title="Configurar avisos"><Settings2 size={19} aria-hidden="true" /></Link>
        </nav>
      </header>
      <dl className="account-profile-details">
        <div>
          <dt><Mail size={16} aria-hidden="true" /> Correo</dt>
          <dd>{email || "Pendiente de registrar"}</dd>
        </div>
        <div>
          <dt><Phone size={16} aria-hidden="true" /> Teléfono</dt>
          <dd>{profile?.phone || "Pendiente de registrar"}</dd>
        </div>
        <div>
          <dt><BadgeCheck size={16} aria-hidden="true" /> Estado de la cuenta</dt>
          <dd><span className="account-profile-status" data-status={status ?? "pending"}>{status ? accountStatuses[status] ?? status : "Pendiente"}</span></dd>
        </div>
        <div>
          <dt><CircleAlert size={16} aria-hidden="true" /> Inasistencias</dt>
          <dd>{profile?.no_show_count ?? 0}</dd>
        </div>
      </dl>
      {profile?.is_blacklisted && <p className="account-profile-notice">La cuenta tiene una alerta por inasistencias.</p>}
      {profile?.is_blocked && <p className="account-profile-notice" data-danger="true">Las nuevas reservas están bloqueadas. Contacta al negocio.</p>}
    </section>

    <section className="account-profile-card account-profile-appearance" aria-labelledby="account-profile-appearance" data-profile-card>
      <header className="account-profile-preferences-heading">
        <span className="account-profile-heading-icon"><Bell size={20} aria-hidden="true" /></span>
        <div>
          <h2 id="account-profile-appearance">Preferencias y ayuda</h2>
          <p>Personaliza la apariencia y consulta tu cuenta.</p>
        </div>
      </header>
      <div className="account-profile-appearance-control">
        <strong>Apariencia</strong>
        <PanelThemeSelector compact />
      </div>
      <Link className="client-profile-utility-button" href="/mi-cuenta/historial">
        <History size={19} aria-hidden="true" /><span>Historial</span><ChevronRight size={18} aria-hidden="true" />
      </Link>
      <div className="account-profile-session"><PanelMobileLogout /></div>
    </section>
  </div>;
}
