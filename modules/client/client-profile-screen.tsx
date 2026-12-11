import { ClientProfileDetails, type ClientProfile } from "./client-profile-view";
import { ClientFloatingHeader } from "./client-floating-header";
import { ProfileCardMotion } from "./profile-card-motion";

export function ClientProfileScreen({ profile, accountEmail }: { profile: ClientProfile | null; accountEmail?: string }) {
  const name = profile?.full_name?.trim() || (profile?.email || accountEmail)?.split("@")[0] || "Cliente";

  return <main className="portal-shell panel-client-shell client-account-home client-profile-home">
    <ClientFloatingHeader eyebrow="CLIENTE" title={name} className="client-profile-page-hero" />

    <ProfileCardMotion className="client-account-width client-account-content client-profile-content">
      <ClientProfileDetails profile={profile} accountEmail={accountEmail} />
    </ProfileCardMotion>
  </main>;
}
