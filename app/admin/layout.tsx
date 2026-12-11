import "@/modules/panel/dashboard-base.css";
import "@/modules/panel/overlays.css";
import "@/modules/administration/styles/theme.css";
import "@/modules/administration/styles/admin-workspace.css";
import "@/modules/administration/styles/admin-agenda.css";
import "@/modules/administration/styles/admin-clients.css";
import "@/modules/administration/styles/admin-hours.css";
import { LegalConsentGate } from "@/components/legal-consent-gate";

export default function AdminLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <LegalConsentGate><div data-ui-surface="admin">{children}</div></LegalConsentGate>;
}
