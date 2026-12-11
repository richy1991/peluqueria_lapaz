import "@/modules/panel/dashboard-base.css";
import "@/modules/panel/overlays.css";
import "@/modules/cashier/theme.css";
import "@/modules/cashier/cashier.css";
import "@/modules/cashier/cashier-workflow.css";
import { CashierReceiptPreviewProvider } from "@/modules/cashier/cashier-receipt-preview";
import { LegalConsentGate } from "@/components/legal-consent-gate";

export default function CashierLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <LegalConsentGate><div data-ui-surface="cashier"><CashierReceiptPreviewProvider>{children}</CashierReceiptPreviewProvider></div></LegalConsentGate>;
}
