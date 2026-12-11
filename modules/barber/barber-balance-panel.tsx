"use client";

import { useMemo, useState, type ReactNode } from "react";
import { Banknote, ChevronDown, History, Star } from "lucide-react";
import { DashboardModal } from "@/components/dashboard-modal";

type EarningItem = {
  id: string;
  kind: string;
  amount: number | string;
  status: string;
  created_at: string;
  sale_items: { name_snapshot?: string | null; quantity?: number | null } | Array<{ name_snapshot?: string | null; quantity?: number | null }> | null;
};

type PayoutItem = {
  id: string;
  period_start: string;
  period_end: string;
  commission_amount: number | string;
  incentive_amount: number | string;
  reimbursement_amount: number | string;
  deduction_amount: number | string;
  total_amount: number | string;
  status: string;
  paid_at: string | null;
};

type DiscountItem = {
  id: string;
  name_snapshot: string;
  eligible_base: number | string;
  discount_amount: number | string;
  barber_discount_share: number | string;
  business_discount_share: number | string;
  created_at: string;
};

const money = (value: number | string) => `Bs ${Number(value ?? 0).toFixed(2)}`;
const serviceKind = (kind: string) => kind === "product_incentive" ? "Comisión por venta" : "Comisión por servicio";
const statusLabel = (status: string) => ({ pending: "Pendiente", paid: "Liquidado", settled: "Liquidado", reversed: "Anulado" }[status] ?? status);
const payoutStatusLabel = (status: string) => ({ paid: "Pagada", prepared: "Preparada", pending: "Pendiente", cancelled: "Anulada" }[status] ?? status);

function saleItem(earning: EarningItem) {
  return Array.isArray(earning.sale_items) ? earning.sale_items[0] : earning.sale_items;
}

function formatDate(value: string, timezone: string, withTime = false) {
  return new Intl.DateTimeFormat("es-BO", {
    dateStyle: "medium",
    ...(withTime ? { timeStyle: "short" as const } : {}),
    timeZone: timezone,
  }).format(new Date(value));
}

function CommissionCard({ title, amount, icon }: { title: string; amount: number; icon: ReactNode }) {
  return <article className="barber-commission-card">
    <span className="barber-commission-icon" aria-hidden="true">{icon}</span>
    <div><small>{title}</small><strong>{money(amount)}</strong></div>
  </article>;
}

export function BarberBalancePanel({ earnings, payouts, discounts, timezone }: {
  earnings: EarningItem[];
  payouts: PayoutItem[];
  discounts: DiscountItem[];
  timezone: string;
}) {
  const [expanded, setExpanded] = useState<"movements" | "discounts" | null>(null);
  const [showAll, setShowAll] = useState(false);
  const totals = useMemo(() => {
    const valid = earnings.filter(item => item.status !== "reversed");
    const todayKey = new Intl.DateTimeFormat("en-CA", { timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
    const today = valid.filter(item => new Intl.DateTimeFormat("en-CA", { timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(item.created_at)) === todayKey);
    return {
      service: valid.filter(item => item.kind === "service_commission").reduce((sum, item) => sum + Number(item.amount), 0),
      product: valid.filter(item => item.kind === "product_incentive").reduce((sum, item) => sum + Number(item.amount), 0),
      serviceCount: today.filter(item => item.kind === "service_commission").length,
      productUnits: today.filter(item => item.kind === "product_incentive").reduce((sum, item) => sum + Number(saleItem(item)?.quantity ?? 1), 0),
    };
  }, [earnings, timezone]);

  const recent = showAll ? earnings : earnings.slice(0, 5);

  function toggle(section: "movements" | "discounts") {
    setExpanded(current => current === section ? null : section);
  }

  return <div className="barber-balance-panel">
    <section className="barber-commission-totals" aria-label="Comisiones acumuladas">
      <CommissionCard title="Comisión por servicio" amount={totals.service} icon={<Banknote />} />
      <CommissionCard title="Comisión por venta" amount={totals.product} icon={<Star />} />
    </section>

    <section className="portal-card portal-wide barber-balance-section">
      <button type="button" className="barber-balance-disclosure" aria-expanded={expanded === "movements"} onClick={() => toggle("movements")}>
        <span className="barber-balance-disclosure-icon"><History /></span>
        <span><strong>Movimientos recientes</strong><small>{totals.serviceCount} servicios · {totals.productUnits} productos hoy</small></span>
        <ChevronDown className={expanded === "movements" ? "is-open" : ""} />
      </button>
      {expanded === "movements" && <div className="barber-balance-list">
        {recent.length ? recent.map(item => <article className="barber-balance-movement" key={item.id}>
          <div><strong>{saleItem(item)?.name_snapshot || serviceKind(item.kind)}</strong><small>{serviceKind(item.kind)} · {statusLabel(item.status)} · {formatDate(item.created_at, timezone, true)}</small></div>
          <b>{money(item.amount)}</b>
        </article>) : <p className="portal-empty">Aún no hay movimientos registrados.</p>}
        {earnings.length > 5 && <button type="button" className="barber-balance-more" onClick={() => setShowAll(value => !value)}>{showAll ? "Mostrar menos" : "Ver todos los movimientos"}</button>}
      </div>}
    </section>

    <section className="portal-card portal-wide barber-balance-section">
      <div className="barber-balance-section-heading">
        <span className="barber-balance-disclosure-icon"><History /></span>
        <span><strong>Liquidaciones</strong><small>Historial de pagos</small></span>
        <DashboardModal title="Liquidaciones" description="Detalle de pagos, comisiones, reembolsos y descuentos." triggerLabel="Ver tabla" triggerIcon={<History />} triggerClassName="barber-balance-modal-trigger" variant="secondary" size="large">
          {payouts.length ? <div className="barber-payout-table-wrap"><table className="barber-payout-table">
            <thead><tr><th>Periodo</th><th>Servicios</th><th>Ventas</th><th>Reembolsos</th><th>Descuentos</th><th>Total</th><th>Estado</th></tr></thead>
            <tbody>{payouts.map(item => <tr key={item.id}>
              <td><strong>{formatDate(item.period_start, timezone)} – {formatDate(item.period_end, timezone)}<small>{item.paid_at ? `Pagada ${formatDate(item.paid_at, timezone)}` : ""}</small></strong></td>
              <td>{money(item.commission_amount)}</td><td>{money(item.incentive_amount)}</td><td>{money(item.reimbursement_amount)}</td><td>{money(item.deduction_amount)}</td><td><strong>{money(item.total_amount)}</strong></td><td>{payoutStatusLabel(item.status)}</td>
            </tr>)}</tbody>
          </table></div> : <p className="portal-empty">Aún no hay liquidaciones registradas.</p>}
        </DashboardModal>
      </div>
    </section>

    <section className="portal-card portal-wide barber-balance-section">
      <button type="button" className="barber-balance-disclosure" aria-expanded={expanded === "discounts"} onClick={() => toggle("discounts")}>
        <span className="barber-balance-disclosure-icon"><Star /></span>
        <span><strong>Descuentos compartidos</strong><small>{discounts.length} este mes</small></span>
        <ChevronDown className={expanded === "discounts" ? "is-open" : ""} />
      </button>
      {expanded === "discounts" && <div className="barber-balance-list">
        {discounts.length ? discounts.map(item => <article className="barber-balance-movement" key={item.id}>
          <div><strong>{item.name_snapshot}</strong><small>Base {money(item.eligible_base)} · descuento {money(item.discount_amount)} · {formatDate(item.created_at, timezone)}</small><small>Tu parte {money(item.barber_discount_share)} · Local {money(item.business_discount_share)}</small></div>
        </article>) : <p className="portal-empty">Este mes aún no asumiste descuentos.</p>}
      </div>}
    </section>
  </div>;
}
