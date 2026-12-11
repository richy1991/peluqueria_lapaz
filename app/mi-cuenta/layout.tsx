import "@/modules/panel/dashboard-base.css";
import "@/modules/panel/overlays.css";
import "@/modules/panel/native-theme.css";
import "@/modules/client/styles/client.css";
import "@/modules/client/styles/client-section.css";
import "@/modules/client/styles/account-home.css";
import "@/modules/client/styles/historial/history.css";
import "@/modules/client/styles/perfil/profile.css";
import "@/modules/client/styles/puntos/client-points.css";
import "@/modules/client/styles/productos/client-products.css";
import "@/modules/client/styles/editar-perfil/edit-profile.css";
import "@/modules/notifications/notifications.css";
import "@/modules/booking/booking.css";
import "@/modules/booking/client-booking.css";
import { LegalConsentGate } from "@/components/legal-consent-gate";

export default function ClientPanelLayout({children}:Readonly<{children:React.ReactNode}>){return <div data-ui-surface="client"><LegalConsentGate>{children}</LegalConsentGate></div>;}
