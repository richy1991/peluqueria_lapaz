"use client";

import { FormEvent, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, ArrowRight, Banknote, Calculator, CheckCircle2, ChevronDown, History, PackageOpen, Scissors } from "lucide-react";
import { CashierWorkflowCancelButton, CashierWorkflowWindow } from "./cashier-workflow-window";
import { clearFormErrors, dispatchDashboardError, reportFormError } from "@/lib/form-feedback";
import { createClient } from "@/lib/supabase/client";
import type { SettlementDetail, SettlementHistory, SettlementLine } from "./contracts";
import { PaymentSplits } from "./cashier-product-sale-form";
import { isPaymentSplitValid, type PaymentLine } from "./cashier-payment-utils";
import { CashierTransactionNotice, type CashierTransactionNoticeData } from "./cashier-transaction-notice";

type Props = { shiftOpen: boolean; detail: SettlementDetail; history: SettlementHistory[]; timezone: string };

const money = (value: number) => `Bs ${Number(value).toFixed(2)}`;
const date = (value: string | Date, timezone: string) => new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeZone: timezone }).format(new Date(value));
const monthName = (key: string) => new Intl.DateTimeFormat("es-BO", { month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(`${key}-01T12:00:00Z`));

export function CashierSettlementDetail({ shiftOpen, detail, history, timezone }: Props) {
  const router = useRouter();
  const [includeIncentives, setIncludeIncentives] = useState(false);
  const [serviceAmount, setServiceAmount] = useState(() => Number(detail.commission_total).toFixed(2));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [transactionNotice, setTransactionNotice] = useState<CashierTransactionNoticeData | null>(null);
  const [historyMonth, setHistoryMonth] = useState("all");
  const [payments, setPayments] = useState<PaymentLine[]>(() => [{ id: "settlement-payment-1", method: "cash", amount: Math.max(Number(detail.commission_total) || 0, 0).toFixed(2) }]);

  const serviceBalance = Math.max(Number(detail.commission_total) || 0, 0);
  const incentiveBalance = Math.max(Number(detail.incentive_total) || 0, 0);
  const serviceAmountValue = Number(serviceAmount);
  const validServiceAmount = Number.isFinite(serviceAmountValue) && serviceAmountValue >= 0 && serviceAmountValue <= serviceBalance;
  const payoutTotal = (validServiceAmount ? serviceAmountValue : 0) + (includeIncentives ? incentiveBalance : 0);
  const paymentValid = isPaymentSplitValid(payoutTotal, payments);
  const totalBalance = serviceBalance + incentiveBalance;
  const months = useMemo(() => [...new Set(history.map(item => item.period_start.slice(0, 7)))].sort((a, b) => b.localeCompare(a)), [history]);
  const visibleHistory = useMemo(() => historyMonth === "all" ? history : history.filter(item => item.period_start.startsWith(historyMonth)), [history, historyMonth]);

  function updateFirstPaymentAmount(total: number) {
    setPayments(current => {
      if (!current.length) return current;
      const rest = current.slice(1).reduce((sum, line) => sum + (Number(line.amount) || 0), 0);
      const firstAmount = Math.max(0, total - rest).toFixed(2);
      return current[0].amount === firstAmount ? current : [{ ...current[0], amount: firstAmount }, ...current.slice(1)];
    });
  }

  function changeServiceAmount(value: string) {
    setServiceAmount(value);
    const amount = Number(value);
    const validAmount = Number.isFinite(amount) && amount >= 0 && amount <= serviceBalance;
    updateFirstPaymentAmount((validAmount ? amount : 0) + (includeIncentives ? incentiveBalance : 0));
  }

  function changeIncludeIncentives(include: boolean) {
    setIncludeIncentives(include);
    updateFirstPaymentAmount((validServiceAmount ? serviceAmountValue : 0) + (include ? incentiveBalance : 0));
  }

  async function rpc(name: string, args: Record<string, unknown>, form?: HTMLFormElement) {
    if (form) clearFormErrors(form);
    window.dispatchEvent(new Event("cashier:workflow-start"));
    setBusy(true); setError("");
    try {
      const { data, error: rpcError } = await createClient().rpc(name, args);
      if (rpcError) {
        const message = reportFormError(form, rpcError);
        window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
        setError(message); dispatchDashboardError(message); return null;
      }
      window.dispatchEvent(new Event("cashier:workflow-complete"));
      return data ?? true;
    } catch (reason) {
      const message = reportFormError(form, reason);
      window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
      setError(message); dispatchDashboardError(message); return null;
    } finally {
      setBusy(false);
    }
  }

  async function pay(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!validServiceAmount || payoutTotal <= 0 || !shiftOpen) return;
    const form = event.currentTarget;
    const data = new FormData(form);
    const methods = data.getAll("payment_method").map(String);
    const amounts = data.getAll("payment_amount").map(Number);
    const result = await rpc("cashier_pay_barber_settlement_mixed", {
      target_barber: detail.barber.id,
      work_date: detail.work_date,
      service_amount: serviceAmountValue,
      include_accumulated_incentives: includeIncentives,
      payment_splits: methods.map((method, index) => ({ method, amount: amounts[index] })),
    }, form);
    if (result) {
      setTransactionNotice({ title: "Liquidación registrada", message: `Se registró el pago de ${money(payoutTotal)} y se actualizaron los saldos.` });
      router.refresh();
    }
  }

  return <div className="admin-shell dash-workspace cashier-shell cashier-settlement-secondary-shell">
    <section className="cashier-settlement-secondary-page">
      <div className="cashier-workflow-screen">
        <header className="cashier-workflow-header">
          <Link className="cashier-workflow-back" href="/caja/liquidaciones"><ArrowLeft aria-hidden="true" /><span>Volver a liquidaciones</span></Link>
        </header>
        <main className="cashier-workflow-main cashier-settlement-secondary-main">
          <div className="cashier-workflow-content cashier-settlement-secondary-content">
      <div className="dash-page-heading"><div className="admin-title"><Calculator /><div><p>LIQUIDACIÓN DE PELUQUERO · {detail.work_date}</p><h1>{detail.barber.name}</h1></div></div><span className={`dash-status-pill ${shiftOpen ? "online" : "offline"}`}><i />{shiftOpen ? "Turno abierto" : "Turno cerrado"}</span></div>
      {error && <p className="cashier-workflow-error" role="alert" aria-live="assertive">{error}</p>}

      <section className="settlement-metrics" aria-label="Saldos acumulados">
        <article><span>Servicios</span><strong>{money(serviceBalance)}</strong><small>Comisiones pendientes</small></article>
        <article><span>Incentivos</span><strong>{money(incentiveBalance)}</strong><small>Ventas acumuladas</small></article>
        <article className="net"><span>Total acumulado</span><strong>{money(totalBalance)}</strong><small>Saldo pendiente de pago</small></article>
      </section>

      <section className="settlement-accordions" aria-label="Detalle de saldos">
        <ConceptAccordion icon={<Scissors />} title="Servicios por liquidar" hint={`${detail.services.length} servicio(s) pendiente(s)`} total={serviceBalance} items={detail.services} empty="No hay comisiones de servicios pendientes." timezone={timezone} />
        <ConceptAccordion icon={<PackageOpen />} title="Incentivos por ventas" hint={`${detail.incentives.length} producto(s) acumulado(s)`} total={incentiveBalance} items={detail.incentives} empty="No hay incentivos de productos pendientes." timezone={timezone} />
      </section>

      <section className="settlement-actions" aria-label="Acciones de liquidación">
        <CashierWorkflowWindow title={`Pagar a ${detail.barber.name}`} description="Elige un anticipo o paga todo el saldo de servicios. Los incentivos se agregan completos si los marcas." triggerLabel="Pagar liquidación" triggerContent={<><div><Banknote /><span>PAGO DIRECTO</span><strong>Pagar liquidación</strong><small>Anticipo o saldo completo · incentivos opcionales</small></div><ArrowRight /></>} triggerClassName="settlement-action-card settlement-pay-card" className="settlement-payment-window" cancelPlacement="form" variant="secondary" size="default">
          <form className="admin-form settlement-pay-form" onSubmit={pay}>
            <div className="settlement-pay-balances"><div><span>Servicios disponibles</span><strong>{money(serviceBalance)}</strong></div><div><span>Incentivos disponibles</span><strong>{money(incentiveBalance)}</strong></div></div>
            <label className="settlement-service-amount">Monto a pagar por servicios
              <input name="service_amount" type="number" inputMode="decimal" min="0" max={serviceBalance.toFixed(2)} step="0.01" value={serviceAmount} onChange={event => changeServiceAmount(event.target.value)} aria-describedby="settlement-service-hint" />
              <small id="settlement-service-hint">Puedes pagar un anticipo o el total de {money(serviceBalance)}.</small>
            </label>
            {incentiveBalance > 0 && <label className="settlement-incentive-check"><input type="checkbox" checked={includeIncentives} onChange={event => changeIncludeIncentives(event.target.checked)} /><span><strong>Incluir todos los incentivos</strong><small>Opcional · normalmente se liquidan al cierre del mes</small></span><b>+ {money(incentiveBalance)}</b></label>}
            <div className="settlement-net-preview"><span>Servicios {money(validServiceAmount ? serviceAmountValue : 0)}</span>{includeIncentives && <span>Incentivos +{money(incentiveBalance)}</span>}<strong>Total a pagar {money(payoutTotal)}</strong></div>
            {!shiftOpen && <p className="settlement-warning">Abre un turno de caja para registrar el pago.</p>}
            <PaymentSplits total={payoutTotal} payments={payments} setPayments={setPayments} inlineAdd />
            <div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy || !shiftOpen || !validServiceAmount || payoutTotal <= 0 || !paymentValid}><CheckCircle2 />{busy ? "Registrando pago…" : `Confirmar pago · ${money(payoutTotal)}`}</button></div>
          </form>
        </CashierWorkflowWindow>

        <CashierWorkflowWindow title={`Historial de ${detail.barber.name}`} description="Consulta las liquidaciones registradas y filtra por mes." triggerLabel="Ver historial de pagos" triggerContent={<><div><History /><span>TRAZABILIDAD</span><strong>Historial de pagos</strong><small>{history.length} liquidación(es) registrada(s) · filtros por mes</small></div><ArrowRight /></>} triggerClassName="settlement-action-card settlement-history-card" variant="secondary" size="large">
          <div className="settlement-history-modal">
            <div className="settlement-history-filters" role="group" aria-label="Filtrar liquidaciones por mes">
              <button type="button" className={historyMonth === "all" ? "active" : ""} aria-pressed={historyMonth === "all"} onClick={() => setHistoryMonth("all")}>Todos</button>
              {months.map(month => <button type="button" key={month} className={historyMonth === month ? "active" : ""} aria-pressed={historyMonth === month} onClick={() => setHistoryMonth(month)}>{monthName(month)}</button>)}
            </div>
            <div className="settlement-history-table-wrap"><table className="settlement-history-table">
              <thead><tr><th>Fecha</th><th>Servicios</th><th>Incentivos</th><th>Total pagado</th><th>Estado</th></tr></thead>
              <tbody>{visibleHistory.map(item => <tr key={item.id}>
                <td>{date(`${item.period_start}T12:00:00`, timezone)}</td><td>{money(item.commission_amount)}</td><td>{money(item.incentive_amount)}</td><td><strong>{money(item.total_amount)}</strong></td><td><span className={`settlement-history-status ${item.status}`}>{item.status === "paid" ? "Pagada" : item.status === "approved" ? "Pendiente" : item.status === "canceled" ? "Anulada" : item.status}</span></td>
              </tr>)}{visibleHistory.length === 0 && <tr><td colSpan={5} className="settlement-history-empty">No hay liquidaciones para este periodo.</td></tr>}</tbody>
            </table></div>
            <p className="settlement-history-count">{visibleHistory.length} liquidación(es)</p>
          </div>
        </CashierWorkflowWindow>
      </section>
          </div>
        </main>
      </div>
    </section>
    <CashierTransactionNotice notice={transactionNotice} onClose={() => setTransactionNotice(null)} />
  </div>;
}

function ConceptAccordion({ icon, title, hint, total, items, empty, timezone }: { icon: React.ReactNode; title: string; hint: string; total: number; items: SettlementLine[]; empty: string; timezone: string }) {
  return <details className="settlement-accordion">
    <summary>
      <span className="settlement-accordion-icon">{icon}</span>
      <span className="settlement-accordion-copy"><small>{hint}</small><strong>{title}</strong></span>
      <b className="settlement-accordion-total">{money(total)}</b>
      <ChevronDown className="settlement-accordion-chevron" aria-hidden="true" />
    </summary>
    <div className="settlement-concept-list">
      {items.length ? items.map(item => <article key={item.id}><div><strong>{item.name}</strong><span>Base {money(item.base_amount)} · {Number(item.rate_percent).toFixed(2)}% · {date(item.created_at, timezone)}</span></div><b>{money(item.amount)}</b></article>) : <p className="settlement-accordion-empty">{empty}</p>}
    </div>
  </details>;
}
