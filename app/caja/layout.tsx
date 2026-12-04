import "@/modules/panel/dashboard-base.css";
import "@/modules/panel/overlays.css";
import "@/modules/cashier/theme.css";
import "@/modules/cashier/cashier.css";
import "@/modules/cashier/cashier-workflow.css";

export default function CashierLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <div data-ui-surface="cashier">{children}</div>;
}
