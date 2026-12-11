import "@/modules/panel/dashboard-base.css";
import "@/modules/panel/overlays.css";
import "@/modules/panel/native-theme.css";
import "@/modules/barber/styles/barber.css";
import "@/modules/notifications/notifications.css";
import { LegalConsentGate } from "@/components/legal-consent-gate";

export default function BarberLayout({children}:Readonly<{children:React.ReactNode}>){return <div data-ui-surface="barber"><LegalConsentGate>{children}</LegalConsentGate></div>;}
