import Image from "next/image";
import { BadgeCheck } from "lucide-react";
import { ClientProfileDetails, type ClientProfile } from "./client-profile-view";
import { ClientFloatingHeader } from "./client-floating-header";
import { ProfileCardMotion } from "./profile-card-motion";

export function ClientProfileScreen({ profile, accountEmail }: { profile: ClientProfile | null; accountEmail?: string }) {
  const name = profile?.full_name?.trim() || (profile?.email || accountEmail)?.split("@")[0] || "Cliente";
  const initials = name.split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();

  return <main className="portal-shell panel-client-shell client-account-home client-profile-home">
    <ClientFloatingHeader
      eyebrow="CUENTA PERSONAL"
      title="Mi perfil"
      description="Consulta los datos asociados a tu cuenta LEGEND CLUB."
      className="client-profile-page-hero"
    />

    <ProfileCardMotion className="client-account-width client-account-content client-profile-content">
      <section className="client-profile-identity" aria-label="Identidad de la cuenta">
        <div className="client-profile-avatar">
          {profile?.avatar_url
            ? <Image src={profile.avatar_url} alt={`Foto de ${name}`} width={96} height={96} unoptimized />
            : <span aria-hidden="true">{initials}</span>}
        </div>
        <span className="client-profile-role"><BadgeCheck size={14} aria-hidden="true" /> Cliente</span>
        <h2>{name}</h2>
      </section>
      <ClientProfileDetails profile={profile} accountEmail={accountEmail} />
    </ProfileCardMotion>
  </main>;
}
