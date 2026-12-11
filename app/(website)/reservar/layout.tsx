import { LegalConsentGate } from "@/components/legal-consent-gate";

export default function BookingLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <LegalConsentGate>{children}</LegalConsentGate>;
}
