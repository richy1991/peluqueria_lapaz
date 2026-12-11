"use client";

import { FormEvent, ReactNode, useCallback, useEffect, useId, useMemo, useRef, useState } from "react";
import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, ArrowRight, Calculator, Check, ChevronDown, CirclePlus, Gift, Grid2X2, History, List, LockKeyhole, PackageCheck, PackageOpen, Printer, ReceiptText, RotateCcw, Scissors, Search, ShoppingBag, Trash2, UserRound, WalletCards, X } from "lucide-react";
import { Brand } from "@/components/brand";
import { CashierWorkflowCancelButton, CashierWorkflowWindow } from "./cashier-workflow-window";
import { clearFormErrors, dispatchDashboardError, reportFormError } from "@/lib/form-feedback";
import { businessDateKey } from "@/lib/business-time";
import { publicMediaUrl } from "@/lib/public-media";
import { createClient } from "@/lib/supabase/client";
import { CashierDesktopNavigation, type CashierNavigationSection } from "./cashier-navigation";
import { CashierProductSaleForm, PaymentSplits, useCashierPromotionQuote } from "./cashier-product-sale-form";
import { isPaymentSplitValid, type PaymentLine } from "./cashier-payment-utils";
import { CashierClientProfileCard } from "./cashier-client-profile";
import { CashierHeader } from "./cashier-header";
import { CashierReceiptPreviewButton, useCashierPrintPreview } from "./cashier-receipt-preview";
import { CashierTransactionNotice, type CashierTransactionNoticeData } from "./cashier-transaction-notice";
import { animateCashierCartFlight } from "./cashier-cart-motion";

type Row = Record<string, unknown> & { id: string };
type RewardQuote = { reward_id: string; barber_id: string; barber_name: string; balance: number; reward_name: string; points_cost: number; eligible_base: number; discount_amount: number; service_line_key: string; service_name: string };
type RedemptionQuote = { code: string; clientId: string; fingerprint: string; valid: boolean; discount: number; message?: string };
type Capabilities = { isAdmin: boolean; isSuperadmin: boolean; isCashier: boolean; barber: { id: string; display_name: string } | null };
type CashierSection = Exclude<CashierNavigationSection, "reservas">;
type CashierRouteSection = CashierNavigationSection | "cobrar-servicio";
type CashierBenefitMode = "none" | "manual" | "points" | "promotion" | "code" | "frequent";
type Props = { userName: string; userEmail: string; capabilities: Capabilities; shift: Row | null; services: Row[]; barbers: Row[]; products: Row[]; clients: Row[]; appointments: Row[]; appointment?: Row | null; visitHistory: Row[]; sales: Row[]; earnings: Row[]; servicesToday: Record<string, number>; expenses: Row[]; payouts: Row[]; productReservations: Row[]; movements: Row[]; workDate: string; businessTimezone: string; section: CashierRouteSection };

function cashierErrorMessage(reason: unknown, fallback: string) {
  const error = reason && typeof reason === "object" ? reason as { message?: unknown; code?: unknown } : null;
  const rawMessage = reason instanceof Error ? reason.message : typeof reason === "string" ? reason : String(error?.message ?? "");
  const message = rawMessage.trim();
  const lower = `${String(error?.code ?? "")} ${message}`.toLocaleLowerCase("es");
  if (message === "CASHIER_RPC_TIMEOUT") {
    return "Caja tardó más de 45 segundos en confirmar el cobro. Revisa Historial antes de repetirlo; si no aparece, vuelve a intentarlo desde esta misma pantalla.";
  }
  if (/failed to fetch|networkerror|network request failed|load failed|offline|fetch failed/.test(lower)) {
    return "No se pudo conectar con el servidor de Caja. Comprueba la conexión y revisa Historial antes de repetir el cobro.";
  }
  if (/pgrst202|pgrst203|schema cache|could not find the function/.test(lower)) {
    return "El servidor de Caja no reconoce esta operación. El cobro no fue confirmado; solicita revisar la actualización del sistema.";
  }
  if (/42501|401|403|acceso de caja requerido|permission denied|not authorized/.test(lower)) {
    return "Tu usuario no tiene permiso para registrar cobros. Solicita que habiliten el acceso de Caja.";
  }
  if (/duplicate key|unique constraint|ya est.{0,12}procesado|already processed|checkout_key/.test(lower)) {
    return "Este cobro podría haberse registrado. Actualiza Historial para confirmarlo antes de volver a cobrar.";
  }
  return message || fallback;
}

export function CashierPanel(props: Props) {
  const { userEmail, capabilities, shift, services, barbers, products, clients, appointments, appointment, visitHistory, sales, earnings, servicesToday, payouts, productReservations, movements, workDate, businessTimezone, section } = props;
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [busyMessage, setBusyMessage] = useState("");
  const [requestSlow, setRequestSlow] = useState(false);
  const [error, setError] = useState("");
  const [transactionNotice, setTransactionNotice] = useState<CashierTransactionNoticeData | null>(null);
  const [customerMode, setCustomerMode] = useState<"new" | "existing">("new");
  const [clientId, setClientId] = useState(String(appointment?.client_id ?? ""));
  const [guestName, setGuestName] = useState("");
  const [guestPhone, setGuestPhone] = useState("");
  const [benefitMode, setBenefitMode] = useState<CashierBenefitMode>("none");
  const actionLock = useRef(false);
  const [checkoutRevision, setCheckoutRevision] = useState(0);
  const [completedAppointmentId, setCompletedAppointmentId] = useState("");
  const activeAppointment = appointment && appointment.id !== completedAppointmentId ? appointment : null;

  function clearCompletedCheckout(appointmentId = "") {
    setCustomerMode("new");
    setClientId("");
    setGuestName("");
    setGuestPhone("");
    setBenefitMode("none");
    if (appointmentId) setCompletedAppointmentId(appointmentId);
    setCheckoutRevision(revision => revision + 1);
  }

  function changeCustomerMode(next: "new" | "existing") {
    if (customerMode === next) return;
    setCustomerMode(next);
    setClientId("");
    setGuestName("");
    setGuestPhone("");
    setBenefitMode("none");
  }

  useEffect(() => {
    const supabase = createClient();
    const channel = supabase.channel("cashier-payment-queue")
      .on("postgres_changes", { event: "*", schema: "public", table: "appointments" }, () => router.refresh())
      .on("postgres_changes", { event: "*", schema: "public", table: "appointment_checkout_details" }, () => router.refresh())
      .on("postgres_changes", { event: "*", schema: "public", table: "product_reservations" }, () => router.refresh())
      .subscribe();
    return () => { void supabase.removeChannel(channel); };
  }, [router]);

  async function call(name: string, args: Record<string, unknown>, form?: HTMLFormElement, preferredField?: string, timeoutMs = 0) {
    if (actionLock.current) {
      const message = "Hay una operación de Caja en curso. Espera su respuesta antes de iniciar otra.";
      setError(message);
      dispatchDashboardError(message);
      return null;
    }
    if (form) clearFormErrors(form);
    actionLock.current = true;
    window.dispatchEvent(new Event("cashier:workflow-start"));
    setBusy(true);
    setBusyMessage(name === "register_counter_service_sale_v7_mixed" ? "Enviando el cobro al servidor…" : name === "register_counter_product_sale_batch_mixed" ? "Registrando la venta de productos…" : "Guardando en Caja…");
    setRequestSlow(false);
    setError("");
    const checkoutTimeout = timeoutMs || (name === "register_counter_service_sale_v7_mixed" ? 45_000 : 0);
    const slowTimer = window.setTimeout(() => setRequestSlow(true), 8_000);
    let timeoutTimer: number | undefined;
    try {
      const request = createClient().rpc(name, args);
      const response = checkoutTimeout
        ? await Promise.race([
          request,
          new Promise<never>((_, reject) => {
            timeoutTimer = window.setTimeout(() => reject(new Error("CASHIER_RPC_TIMEOUT")), checkoutTimeout);
          }),
        ])
        : await request;
      const { data, error: rpcError } = response;
      if (rpcError) {
        const rawMessage = reportFormError(preferredField ? form : undefined, rpcError, preferredField);
        const message = cashierErrorMessage(rpcError, rawMessage);
        window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
        setError(message); dispatchDashboardError(message); return null;
      }
      if (data === false) throw new Error("El servidor rechazó la operación sin explicar el motivo.");
      if ((name.includes("register_counter_service_sale") || name.includes("register_counter_product_sale")) && data == null) throw new Error("El servidor no devolvió confirmación del cobro.");
      window.dispatchEvent(new Event("cashier:workflow-complete"));
      return data ?? true;
    } catch (reason) {
      const rawMessage = reportFormError(preferredField ? form : undefined, reason, preferredField);
      const message = cashierErrorMessage(reason, rawMessage || "No se recibió confirmación de Caja.");
      window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
      setError(message); dispatchDashboardError(message); return null;
    } finally {
      window.clearTimeout(slowTimer);
      if (timeoutTimer !== undefined) window.clearTimeout(timeoutTimer);
      actionLock.current = false;
      setBusy(false);
      setBusyMessage("");
      setRequestSlow(false);
    }
  }

  async function open(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    if (await call("open_cash_shift", { opening: Number(data.get("opening")), shift_notes: String(data.get("notes") ?? "") || null }, form, "opening")) {
      setTransactionNotice({ title: "Turno abierto", message: "Caja está lista para registrar ventas y movimientos." });
      router.refresh();
    }
  }

  async function sell(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    clearFormErrors(form);
    setError("");
    const saleKind = String(data.get("sale_kind") ?? "service");
    if (saleKind === "product") {
      const checkoutBlocker = String(data.get("checkout_blocker") ?? "").trim();
      if (checkoutBlocker) {
        setError(checkoutBlocker);
        dispatchDashboardError(checkoutBlocker);
        window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: checkoutBlocker }));
        return;
      }
      const productIds = data.getAll("product_id").map(String);
      const quantities = data.getAll("quantity").map(Number);
      const paymentMethods = data.getAll("payment_method").map(String);
      const paymentAmounts = data.getAll("payment_amount").map(Number);
      const response = await call("register_counter_product_sale_batch_mixed", {
        product_lines: productIds.map((product_id, index) => ({ product_id, quantity: quantities[index] })),
        target_client_id: String(data.get("client_id") ?? "") || null,
        guest_name: String(data.get("guest_name") ?? "").trim() || null,
        guest_phone: String(data.get("guest_phone") ?? "").trim() || null,
        recommended_by_barber_id: String(data.get("recommended_by") ?? "") || null,
        manual_discount: Number(data.get("discount") ?? 0),
        payment_splits: paymentMethods.map((method, index) => ({ method, amount: paymentAmounts[index] })),
        promotion_code: String(data.get("promotion_code") ?? "") || null,
      }, form);
      if (response) {
        if (typeof response !== "object" || Array.isArray(response) || !("sale_id" in response) || !("receipt_id" in response)) {
          const message = "Caja respondió sin los datos del comprobante. Revisa Historial antes de repetir la venta.";
          setError(message);
          dispatchDashboardError(message);
          window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
          return;
        }
        setTransactionNotice({
          title: "Cobro registrado",
          message: "La venta de productos quedó registrada.",
          receiptId: String(response.receipt_id),
          receiptNumber: String(response.receipt_number),
          code: Boolean(response.claim_code) ? String(response.claim_code) : undefined,
        });
        clearCompletedCheckout();
        router.refresh();
      }
      return;
    }
    const checkoutBlocker = String(data.get("checkout_blocker") ?? "").trim();
    const customerMode = String(data.get("customer_mode") ?? "");
    const guestName = String(data.get("guest_name") ?? "").trim();
    const referralCode = String(data.get("referral_code") ?? "").trim();
    const localBlocker = !data.get("appointment_id") && customerMode === "new" && guestName.length > 0 && guestName.length < 3
      ? "Escribe el nombre del cliente con al menos 3 caracteres."
      : !data.get("appointment_id") && customerMode === "new" && data.get("referred") === "on" && !referralCode
        ? "Selecciona al cliente que recomendó esta visita."
        : "";
    const submitBlocker = checkoutBlocker || localBlocker;
    if (submitBlocker) {
      setError(submitBlocker);
      dispatchDashboardError(submitBlocker);
      window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: submitBlocker }));
      return;
    }
    const searchInput = form.elements.namedItem("client_search") as HTMLInputElement | null;
    if (!data.get("appointment_id") && data.get("customer_mode") === "existing" && !data.get("client_id")) {
      const message = "Selecciona un cliente de los resultados de búsqueda antes de cobrar.";
      setError(message);
      dispatchDashboardError(message);
      searchInput?.focus();
      return;
    }
    let serviceLines: GroupedServiceLine[];
    try {
      serviceLines = JSON.parse(String(data.get("service_lines_payload") ?? "[]")) as GroupedServiceLine[];
    } catch {
      const message = "No se pudieron leer las atenciones. Revisa los servicios y vuelve a intentarlo.";
      setError(message);
      dispatchDashboardError(message);
      return;
    }
    const paymentMethods = data.getAll("payment_method").map(String);
    const paymentAmounts = data.getAll("payment_amount").map(Number);
    const response = await call("register_counter_service_sale_v7_mixed", {
      target_appointment_id: String(data.get("appointment_id") ?? "") || null,
      target_client_id: String(data.get("client_id") ?? "") || null,
      guest_name: String(data.get("guest_name") ?? "") || null,
      guest_phone: String(data.get("guest_phone") ?? "") || null,
      service_lines: serviceLines.map(line => ({
        line_id: line.key,
        service_id: line.serviceId,
        barber_id: line.barberId,
        attendee_label: line.attendeeLabel,
        unit_price: line.unitPrice,
        charges: line.charges.map(charge => ({ line_id: charge.key, description: charge.description, amount: charge.amount, unit_price: charge.unitPrice })),
        products: line.products.map(product => ({ line_id: product.key, product_id: product.productId, quantity: product.quantity, unit_price: product.unitPrice })),
      })),
      custom_charges: [],
      product_lines: [],
      recommended_by_barber_id: null,
      payment_method: paymentMethods[0] ?? "cash",
      payment_reference: null,
      payment_splits: paymentMethods.map((method, index) => ({ method, amount: paymentAmounts[index] })),
      provided_referral_code: String(data.get("referral_code") ?? "") || null,
      selected_reward_id: String(data.get("selected_reward_id") ?? "") || null,
      selected_reward_barber_id: String(data.get("selected_reward_barber_id") ?? "") || null,
      selected_reward_service_line_key: String(data.get("selected_reward_service_line_key") ?? "") || null,
      redemption_code: String(data.get("redemption_code") ?? "") || null,
      promotion_code: String(data.get("promotion_code") ?? "") || null,
      manual_discount: Number(data.get("manual_discount") ?? 0),
      checkout_idempotency_key: String(data.get("checkout_idempotency_key") ?? ""),
    }, form, undefined, 45_000);
    if (response) {
      if (typeof response !== "object" || Array.isArray(response) || !("sale_id" in response) || !("receipt_id" in response)) {
        const message = "Caja respondió sin los datos del comprobante. Revisa Historial antes de repetir el cobro.";
        setError(message);
        dispatchDashboardError(message);
        window.dispatchEvent(new CustomEvent("cashier:workflow-error", { detail: message }));
        return;
      }
      setTransactionNotice({
        title: "Cobro registrado",
        message: "El servicio quedó registrado y el comprobante está listo.",
        receiptId: String(response.receipt_id),
        receiptNumber: String(response.receipt_number),
        code: Boolean(response.claim_code) ? String(response.claim_code) : undefined,
      });
      clearCompletedCheckout(String(data.get("appointment_id") ?? ""));
    }
  }

  async function movement(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    if (await call("record_cash_movement", { movement_kind: String(data.get("kind")), movement_amount: Number(data.get("amount")), payment_method: String(data.get("method")), movement_reason: String(data.get("reason")) }, form, "amount")) {
      setTransactionNotice({ title: "Movimiento registrado", message: "El ingreso o egreso quedó guardado en el libro diario." });
      router.refresh();
    }
  }

  async function close(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    const response = await call("close_cash_shift", { counted: Number(data.get("counted")), shift_notes: String(data.get("notes") ?? "") || null }, form, "counted");
    if (response) {
      setTransactionNotice({ title: "Turno cerrado", message: "El arqueo quedó conciliado y guardado en Caja." });
      router.refresh();
    }
  }

  async function collectReservation(event: FormEvent<HTMLFormElement>, reservationId: string) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    const paymentMethods = data.getAll("payment_method").map(String);
    const paymentAmounts = data.getAll("payment_amount").map(Number);
    const response = await call("collect_product_reservation_mixed", {
      target_reservation_id: reservationId,
      recommended_by_barber_id: String(data.get("recommended_by") ?? "") || null,
      payment_splits: paymentMethods.map((method, index) => ({ method, amount: paymentAmounts[index] })),
      promotion_code: String(data.get("promotion_code") ?? "") || null,
    }, form);
    if (response) {
      const data = typeof response === "object" && response !== null ? response as Record<string, unknown> : {};
      setTransactionNotice({
        title: "Reserva cobrada",
        message: "El pago y la entrega quedaron registrados.",
        receiptId: data.receipt_id ? String(data.receipt_id) : undefined,
        receiptNumber: data.receipt_number ? String(data.receipt_number) : undefined,
      });
      router.refresh();
    }
  }

  async function reverseSale(event: FormEvent<HTMLFormElement>, id: string) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    const reason = String(data.get("reason") ?? "").trim();
    if (await call("reverse_counter_sale", { target_sale_id: id, reversal_reason: reason }, form, "reason")) {
      setTransactionNotice({ title: "Reversión registrada", message: "La venta se revirtió y el motivo quedó guardado en auditoría." });
      router.refresh();
    }
  }

  const pendingByBarber = new Map<string, number>();
  earnings.filter(item => item.status === "pending" && item.kind === "service_commission").forEach(item => pendingByBarber.set(String(item.barber_id), (pendingByBarber.get(String(item.barber_id)) ?? 0) + Number(item.amount)));
  const titles: Record<CashierSection, string> = { servicios: "Caja", productos: "Venta de productos", movimientos: "Libro diario", liquidaciones: "Liquidaciones diarias", historial: "Historial de ventas" };

  if (section === "cobrar-servicio") {
    const appointmentCheckout = activeAppointment?.appointment_checkout_details as Row | Row[] | null | undefined;
    const checkout = Array.isArray(appointmentCheckout) ? appointmentCheckout[0] ?? null : appointmentCheckout ?? null;
    return <div className="admin-shell dash-workspace cashier-shell cashier-service-sale-page-shell">
      <div className="cashier-workflow-service-sale cashier-service-sale-page">
        <div className="cashier-workflow-screen">
          <header className="cashier-workflow-header">
            <Link href="/caja" className="cashier-workflow-back"><ArrowLeft aria-hidden="true" /><span>Volver al panel</span></Link>
          </header>
          <main className="cashier-workflow-main">
            <div className="cashier-workflow-content">
              <div className="cashier-workflow-message-stack">
                {error && <p className="cashier-workflow-error" role="alert" aria-live="assertive" aria-atomic="true">{error}</p>}
                {busy && requestSlow && <p className="cashier-workflow-pending" role="status" aria-live="polite">{busyMessage} El servidor tarda más de lo normal; espera la confirmación y no pulses otra vez.</p>}
              </div>
              {!shift ? <OpenShift onSubmit={open} busy={busy} /> : <GroupedServiceSaleForm key={`${activeAppointment?.id ?? "walk-in"}:${checkoutRevision}`} appointment={activeAppointment ?? undefined} customerMode={customerMode} onCustomerModeChange={changeCustomerMode} clientId={clientId} onClientChange={setClientId} guestName={guestName} onGuestNameChange={setGuestName} benefitMode={benefitMode} onBenefitModeChange={setBenefitMode} checkout={checkout} clients={clients} visitHistory={visitHistory} services={services} barbers={barbers} products={products} busy={busy} onSubmit={sell} />}
              <CashierTransactionNotice notice={transactionNotice} onClose={() => setTransactionNotice(null)} />
            </div>
          </main>
        </div>
      </div>
    </div>;
  }

  if (section === "productos") {
    return <div className="admin-shell dash-workspace cashier-shell cashier-product-sale-page-shell">
      <section className="cashier-product-sale-secondary-page">
        <div className="cashier-workflow-screen">
          <header className="cashier-workflow-header">
            <Link href="/caja" className="cashier-workflow-back"><ArrowLeft aria-hidden="true" /><span>Volver al panel</span></Link>
          </header>
          <main className="cashier-workflow-main cashier-product-sale-main">
            <div className="cashier-product-sale-page-heading">
              <h1>Venta de productos</h1>
              {shift && <div className="cashier-client-modes cashier-client-modes-heading" role="group" aria-label="Tipo de cliente">
                <button type="button" aria-pressed={customerMode === "new"} className={customerMode === "new" ? "active" : ""} onClick={() => changeCustomerMode("new")}>Cliente nuevo</button>
                <button type="button" aria-pressed={customerMode === "existing"} className={customerMode === "existing" ? "active" : ""} onClick={() => changeCustomerMode("existing")}>Cliente registrado</button>
              </div>}
            </div>
            <div className="cashier-workflow-content cashier-product-sale-content">
              <div className="cashier-workflow-message-stack">
                {error && <p className="cashier-workflow-error" role="alert" aria-live="assertive" aria-atomic="true">{error}</p>}
                {busy && requestSlow && <p className="cashier-workflow-pending" role="status" aria-live="polite">{busyMessage} El servidor tarda más de lo normal; espera la confirmación y no pulses otra vez.</p>}
              </div>
              {!shift ? <OpenShift onSubmit={open} busy={busy} /> : <ProductDashboard key={checkoutRevision} products={products} barbers={barbers} clients={clients} visitHistory={visitHistory} customerMode={customerMode} clientId={clientId} onClientChange={setClientId} guestName={guestName} onGuestNameChange={setGuestName} guestPhone={guestPhone} onGuestPhoneChange={setGuestPhone} busy={busy} onSubmit={sell} />}
              <CashierTransactionNotice notice={transactionNotice} onClose={() => setTransactionNotice(null)} />
            </div>
          </main>
        </div>
      </section>
    </div>;
  }

  return <main className="admin-shell dash-workspace cashier-shell">
    <CashierHeader userName={props.userName} userEmail={userEmail} capabilities={capabilities} shiftOpen={Boolean(shift)} />
    <div className="admin-layout cashier-layout"><section className="cashier-content"><div className="cashier-toolbar"><CashierDesktopNavigation section={section} reservationCount={productReservations.length} /></div><div className="dash-page-heading"><div className="admin-title"><WalletCards /><div><p>TERMINAL POS</p><h1>{section === "reservas" ? "Reservas de productos" : titles[section]}</h1></div></div><span className={`dash-status-pill ${shift ? "online" : "offline"}`}><i />{shift ? "Turno abierto" : "Turno cerrado"}</span></div>
        {error && <p className="admin-error">{error}</p>}
        {!shift ? <OpenShift onSubmit={open} busy={busy} /> : <>
          {section === "servicios" && <ServiceDashboard appointments={appointments} products={products} sales={sales} />}
          {section === "reservas" && <ReservationDashboard reservations={productReservations} barbers={barbers} visitHistory={visitHistory} busy={busy} onCollect={collectReservation} timezone={businessTimezone} />}
          {section === "movimientos" && <DailyLedger movements={movements} shift={shift} operator={userEmail} busy={busy} onMovement={movement} onClose={close} workDate={workDate} timezone={businessTimezone} />}
          {section === "liquidaciones" && <Settlements barbers={barbers} payouts={payouts} pendingByBarber={pendingByBarber} servicesToday={servicesToday} workDate={workDate} />}
          {section === "historial" && <SalesHistory sales={sales} busy={busy} onReverse={reverseSale} timezone={businessTimezone} workDate={workDate} />}
        </>}
      </section>
    </div>
    <CashierTransactionNotice notice={transactionNotice} onClose={() => setTransactionNotice(null)} />
  </main>;
}

function OpenShift({ onSubmit, busy }: { onSubmit: (event: FormEvent<HTMLFormElement>) => void; busy: boolean }) {
  return <section className="admin-panel cashier-welcome"><div className="cashier-orb"><LockKeyhole /></div><div className="cashier-welcome-copy"><p className="eyebrow">TERMINAL BLOQUEADA</p><h2>Abre un turno para comenzar.</h2><p>La apertura queda registrada en el libro diario. Los importes no se muestran en el dashboard operativo.</p></div><div className="cashier-welcome-action"><CashierWorkflowWindow title="Abrir turno" description="Registra el efectivo disponible al iniciar." triggerLabel="Abrir terminal" triggerIcon={<LockKeyhole />} cancelPlacement="form" size="compact"><form className="admin-form" onSubmit={onSubmit}><label>Monto inicial Bs<input name="opening" type="number" min="0" step="0.5" defaultValue="0" required /></label><label>Glosa de apertura<input name="notes" /></label><div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy}>Confirmar apertura</button></div></form></CashierWorkflowWindow></div></section>;
}

function ServiceDashboard({ appointments, products, sales }: { appointments: Row[]; products: Row[]; sales: Row[] }) {
  const stockUnits = products.reduce((total, product) => total + Number(product.stock ?? 0), 0);
  const featuredProduct = products.find(product => {
    const paths = Array.isArray(product.image_paths) ? product.image_paths : [];
    return paths.some(path => String(path ?? "").trim()) || Boolean(String(product.image_path ?? "").trim());
  });
  const featuredProductPaths = Array.isArray(featuredProduct?.image_paths) ? featuredProduct.image_paths.map(String) : [];
  const featuredProductImage = publicMediaUrl(featuredProductPaths.find(path => path.trim()) ?? String(featuredProduct?.image_path ?? ""));
  return <><div className="cashier-compact-status"><span><b>{appointments.length}</b> en cola</span><span><b>{sales.filter(sale => Boolean(sale.paid_at)).length}</b> procesadas</span></div>
    <section className="cashier-dashboard-tools" aria-label="Acciones de caja">
      <Link href="/caja/cobrar-servicio" className="cashier-tool-card cashier-tool-cobrar" aria-label="Cobrar servicio">
        <span className="cashier-tool-art cashier-tool-art-service" aria-hidden="true"><span className="cashier-tool-art-mark"><Scissors /></span></span><span className="cashier-tool-copy"><small>Atención directa</small><strong>Cobrar servicio</strong><span>Cliente y pago en una sola pantalla</span></span><span className="cashier-tool-action" aria-hidden="true"><ArrowRight /></span>
      </Link>
      <Link href="/caja/productos" className="cashier-tool-card cashier-tool-products" aria-label="Vender productos">
        <span className={`cashier-tool-art cashier-tool-art-product${featuredProductImage ? " has-photo" : ""}`} aria-hidden="true" style={featuredProductImage ? { backgroundImage: `url(${JSON.stringify(featuredProductImage)})` } : undefined}><span className="cashier-tool-art-mark"><ShoppingBag /></span></span><span className="cashier-tool-copy"><small>Punto de venta</small><strong>Vender productos</strong><span>{products.length} disponibles · {stockUnits} unidades</span></span><span className="cashier-tool-action" aria-hidden="true"><ArrowRight /></span>
      </Link>
    </section>
    <details className="admin-panel cashier-queue"><summary className="dash-list-head"><div><small>ACTUALIZACIÓN AUTOMÁTICA</small><h2>Cobros pendientes</h2></div><span className="cashier-queue-count">{appointments.length}</span><ReceiptText /></summary><p className="admin-help">Atenciones finalizadas que esperan revisión y pago.</p><div className="admin-list">{appointments.length ? appointments.map(appointment => <QueueItem key={appointment.id} appointment={appointment} products={products} />) : <p className="admin-help">No hay cobros pendientes. Puedes iniciar un cobro directo desde las tarjetas de arriba.</p>}</div></details></>;
}

function QueueItem({ appointment, products }: { appointment: Row; products: Row[] }) {
  const checkout = appointment.appointment_checkout_details as Row | Row[] | null;
  const details = Array.isArray(checkout) ? checkout[0] : checkout;
  const client = appointment.profiles as { full_name?: string } | null;
  const barber = appointment.barber_profiles as { display_name?: string } | null;
  const product = products.find(item => String(item.id) === String(details?.suggested_product_id));
  const recommendation = product ? `Producto recomendado: ${String(product.name)} × ${Number(details?.product_quantity ?? 1)}` : null;
  const chargeAmount = Number(details?.extra_charge_amount ?? 0);
  const extraCharge = chargeAmount > 0 ? `Cargo extra: ${String(details?.extra_charge_description ?? "")} - Bs ${chargeAmount.toFixed(2)}` : null;
  return <article><div><strong>{client?.full_name ?? "Cliente"} · {String(appointment.service_name_snapshot)}</strong><span>{barber?.display_name ?? "Peluquero"}{recommendation ? ` · ${recommendation}` : ""}{details?.notes ? ` · ${String(details.notes)}` : ""}</span>{extraCharge && <small>{extraCharge}</small>}</div><Link className="cashier-queue-charge" href={`/caja/cobrar-servicio/${appointment.id}`}><ReceiptText /> Revisar y cobrar</Link></article>;
}

function ClientFields({ clients, mode, onClientChange, onSelectedClientChange, guestName, onGuestNameChange, includeReferral = true }: { clients: Row[]; mode: "new" | "existing"; onClientChange: (id: string) => void; onSelectedClientChange?: (client: Row | null) => void; guestName: string; onGuestNameChange: (name: string) => void; includeReferral?: boolean }) {
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<Row | null>(null);
  const [results, setResults] = useState<Row[]>([]);
  const [searching, setSearching] = useState(false);
  const [referred, setReferred] = useState(false);
  const [referralQuery, setReferralQuery] = useState("");
  const [selectedReferrer, setSelectedReferrer] = useState<Row | null>(null);
  const [referralResults, setReferralResults] = useState<Row[]>([]);
  const [searchingReferrer, setSearchingReferrer] = useState(false);

  useEffect(() => {
    if (mode !== "existing" || query.trim().length < 2 || selected) {
      return;
    }
    const search = query.trim().replace(/[%,_().]/g, " ").replace(/\s+/g, " ").trim();
    const normalized = search.toLocaleLowerCase("es");
    const localMatches = clients.filter(client => [client.full_name, client.email, client.phone, client.referral_code].some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalized))).slice(0, 8);
    let active = true;
    const timer = window.setTimeout(async () => {
      const pattern = `%${search}%`;
      try {
        const { data, error } = await createClient().from("profiles").select("id,full_name,email,phone,referral_code").eq("status", "active")
          .or(`full_name.ilike.${pattern},phone.ilike.${pattern},referral_code.ilike.${pattern}`).order("full_name").limit(8);
        if (active) setResults(error ? localMatches : (data as Row[] | null) ?? localMatches);
      } catch {
        if (active) setResults(localMatches);
      } finally {
        if (active) setSearching(false);
      }
    }, 120);
    return () => { active = false; window.clearTimeout(timer); };
  }, [clients, mode, query, selected]);

  useEffect(() => {
    if (mode !== "new" || !referred || referralQuery.trim().length < 2 || selectedReferrer) return;
    const search = referralQuery.trim().replace(/[%,_().]/g, " ").replace(/\s+/g, " ").trim();
    const normalized = search.toLocaleLowerCase("es");
    const localMatches = clients.filter(client => String(client.referral_code ?? "").trim().length > 0 && [client.full_name, client.phone, client.referral_code]
      .some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalized))).slice(0, 8);
    let active = true;
    const timer = window.setTimeout(async () => {
      const pattern = `%${search}%`;
      try {
        const { data, error } = await createClient().from("profiles").select("id,full_name,email,phone,referral_code").eq("status", "active")
          .not("referral_code", "is", null)
          .or(`full_name.ilike.${pattern},phone.ilike.${pattern},referral_code.ilike.${pattern}`).order("full_name").limit(8);
        if (active) setReferralResults(error ? localMatches : ((data as Row[] | null) ?? []).filter(client => String(client.referral_code ?? "").trim().length > 0));
      } catch {
        if (active) setReferralResults(localMatches);
      } finally {
        if (active) setSearchingReferrer(false);
      }
    }, 120);
    return () => { active = false; window.clearTimeout(timer); };
  }, [clients, mode, referred, referralQuery, selectedReferrer]);

  return <fieldset className="wide cashier-client-fields">
    <legend><span className="cashier-section-step">1</span> Datos del cliente</legend>
    <input type="hidden" name="customer_mode" value={mode} />
    <input type="hidden" name="client_id" value={selected?.id ?? ""} />
    {mode === "new" ? <div className="cashier-client-grid">
      <label><span className="sr-only">Nombre completo</span><input name="guest_name" autoComplete="name" minLength={3} required value={guestName} onChange={event => onGuestNameChange(event.target.value)} placeholder="Nombre y apellidos" /></label>
      <label><span className="sr-only">Teléfono opcional</span><input name="guest_phone" inputMode="tel" autoComplete="tel" placeholder="Teléfono · Ej. 70123456" /></label>
      <p className="wide cashier-client-help">El comprobante incluye un QR para vincular la compra y acumular puntos.</p>
    </div> : <div className="cashier-client-search">
      {selected ? <div className="cashier-client-selected"><strong>Cliente seleccionado</strong><button type="button" onClick={() => { setSelected(null); setQuery(""); onSelectedClientChange?.(null); onClientChange(""); }}>Cambiar</button></div> : <>
      <label><span className="sr-only">Buscar por nombre, teléfono o código</span>
          <input name="client_search" type="search" autoComplete="off" value={query} required={!selected} onChange={event => {
          const nextQuery = event.target.value;
          const normalized = nextQuery.trim().toLocaleLowerCase("es");
          event.currentTarget.setCustomValidity("");
          setQuery(nextQuery);
          setSelected(null);
            onSelectedClientChange?.(null);
          onClientChange("");
          setResults(normalized.length >= 2 ? clients.filter(client => [client.full_name, client.phone, client.referral_code].some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalized))).slice(0, 8) : []);
          setSearching(normalized.length >= 2);
        }} placeholder="Buscar por nombre, teléfono o código" aria-autocomplete="list" aria-controls="cashier-service-client-results" aria-busy={searching} />
      </label>
      {query.trim().length >= 2 && <div id="cashier-service-client-results" className="cashier-client-results" role="listbox" aria-label="Clientes encontrados" aria-live="polite" aria-busy={searching}>
        {results.map(client => <button type="button" role="option" aria-selected="false" key={client.id} onClick={event => { (event.currentTarget.form?.elements.namedItem("client_search") as HTMLInputElement | null)?.setCustomValidity(""); setSelected(client); onSelectedClientChange?.(client); onClientChange(client.id); setQuery(""); setResults([]); setSearching(false); }}><strong>{String(client.full_name ?? "Sin nombre")}</strong><small>{[client.phone, client.referral_code].filter(Boolean).map(String).join(" · ")}</small></button>)}
        {!searching && results.length === 0 && <p>No encontramos clientes con ese nombre, teléfono o código.</p>}
        {searching && <p>Buscando…</p>}
      </div>}
      </>}
    </div>}
    {mode === "new" && includeReferral && <label className="wide cashier-product-toggle cashier-referral-toggle"><input type="checkbox" name="referred" checked={referred} onChange={event => {
      const enabled = event.target.checked;
      setReferred(enabled);
      setReferralQuery("");
      setSelectedReferrer(null);
      setReferralResults([]);
      setSearchingReferrer(false);
    }} /> Viene recomendado por otro cliente</label>}
    {mode === "new" && includeReferral && referred && <div className="wide cashier-client-search cashier-referrer-search">
      <input type="hidden" name="referral_code" value={String(selectedReferrer?.referral_code ?? "").trim()} />
      {selectedReferrer ? <div className="cashier-client-selected"><span><strong>Cliente que recomend&#243;</strong><small>{String(selectedReferrer.full_name ?? "Cliente")} · {[selectedReferrer.phone, selectedReferrer.referral_code].filter(Boolean).map(String).join(" · ")}</small></span><button type="button" onClick={() => {
        setSelectedReferrer(null);
        setReferralQuery("");
        setReferralResults([]);
        setSearchingReferrer(false);
      }}>Cambiar</button></div> : <>
        <label htmlFor="cashier-referrer-search"><span className="sr-only">Buscar cliente que lo recomendó por nombre, teléfono o código</span>
          <input id="cashier-referrer-search" name="cashier-referrer-search" type="search" autoComplete="off" value={referralQuery} required aria-autocomplete="list" aria-controls="cashier-referrer-results" aria-busy={searchingReferrer} placeholder="Buscar por nombre, teléfono o código" onChange={event => {
            const nextQuery = event.target.value;
            const input = event.currentTarget;
            const normalized = nextQuery.trim().toLocaleLowerCase("es");
            input.setCustomValidity(normalized.length === 0 ? "" : normalized.length < 2 ? "Escribe al menos dos caracteres para buscar." : "Selecciona un cliente de los resultados.");
            setReferralQuery(nextQuery);
            setReferralResults(normalized.length >= 2 ? clients.filter(client => String(client.referral_code ?? "").trim().length > 0 && [client.full_name, client.phone, client.referral_code]
              .some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalized))).slice(0, 8) : []);
            setSearchingReferrer(normalized.length >= 2);
          }} />
        </label>
        {referralQuery.trim().length >= 2 && <div id="cashier-referrer-results" className="cashier-client-results" role="listbox" aria-label="Clientes que pueden recomendar" aria-live="polite" aria-busy={searchingReferrer}>
          {referralResults.map(client => <button type="button" role="option" aria-selected="false" key={client.id} onClick={event => {
            (event.currentTarget.form?.elements.namedItem("cashier-referrer-search") as HTMLInputElement | null)?.setCustomValidity("");
            setSelectedReferrer(client);
            setReferralQuery("");
            setReferralResults([]);
            setSearchingReferrer(false);
          }}><strong>{String(client.full_name ?? "Sin nombre")}</strong><small>{[client.phone, client.referral_code].filter(Boolean).map(String).join(" · ")}</small></button>)}
          {searchingReferrer && <p role="status">Buscando clientes...</p>}
          {!searchingReferrer && referralResults.length === 0 && <p>No encontramos clientes con nombre, tel&#233;fono o c&#243;digo coincidente.</p>}
        </div>}
      </>}
    </div>}
  </fieldset>;
}
function PaymentFields({ total, allowPromotion = false, compactAdd = false, children }: { total: number; allowPromotion?: boolean; compactAdd?: boolean; children: (valid: boolean) => ReactNode }) {
  const [payments, setPayments] = useState<PaymentLine[]>([{ id: "payment-1", method: "cash", amount: "" }]);
  const [promotion, setPromotion] = useState(false);
  const [promotionCode, setPromotionCode] = useState("");
  const promotionQuote = useCashierPromotionQuote(promotion ? promotionCode : "", total);
  const payableTotal = promotion ? promotionQuote.total : total;
  const paymentValid = isPaymentSplitValid(payableTotal, payments) && (!promotion || (!promotionQuote.loading && promotionQuote.valid));
  return <>{allowPromotion && <button type="button" className={`cashier-option-toggle ${promotion ? "active" : ""}`} aria-pressed={promotion} onClick={() => { setPromotion(value => !value); setPromotionCode(""); }}><Gift />{promotion ? "Quitar promoción" : "Aplicar promoción"}</button>}{promotion && <label className="wide">Código de promoción<input name="promotion_code" value={promotionCode} onChange={event => setPromotionCode(event.target.value)} autoCapitalize="characters" required />{promotionQuote.loading ? <small role="status">Validando código…</small> : promotionCode.trim() && !promotionQuote.valid ? <small role="alert">{promotionQuote.message ?? "Código no válido o agotado."}</small> : promotionQuote.valid ? <small className="cashier-promotion-valid">Descuento aplicado: Bs {promotionQuote.discount.toFixed(2)}</small> : null}</label>}{!promotion && <input type="hidden" name="promotion_code" value="" />}<PaymentSplits total={payableTotal} payments={payments} setPayments={setPayments} inlineAdd={compactAdd} />{promotion && promotionQuote.valid && <p className="cashier-promotion-valid wide">Total con promoción: Bs {payableTotal.toFixed(2)}</p>}{children(paymentValid)}</>;
}

type CashierChoice = { value: string; label: string; caption?: string; imageUrl?: string; disabled?: boolean };
type CatalogPresentation = "list" | "services" | "barbers";

function CashierCatalogPicker({ id, name, label, value, options, onChange, onPick, placeholder, className = "", hint, disabled = false, icon, presentation = "list", step, guided = false }: { id: string; name?: string; label: string; value: string; options: CashierChoice[]; onChange: (value: string) => void; onPick?: (option: CashierChoice, source: HTMLButtonElement) => void; placeholder: string; className?: string; hint?: string; disabled?: boolean; icon?: ReactNode; presentation?: CatalogPresentation; step?: string; guided?: boolean }) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const triggerRef = useRef<HTMLButtonElement>(null);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const searchRef = useRef<HTMLInputElement>(null);
  const wasOpen = useRef(false);
  const selected = options.find(option => option.value === value);
  const consoleArtwork = icon
    ? selected?.imageUrl ?? (presentation === "barbers" ? "/cashier/illustrations/barber.jpg" : "/cashier/illustrations/service-tools.jpg")
    : null;
  const normalizedQuery = query.trim().toLocaleLowerCase("es");
  const filteredOptions = presentation === "list" && normalizedQuery
    ? options.filter(option => `${option.label} ${option.caption ?? ""}`.toLocaleLowerCase("es").includes(normalizedQuery))
    : options;

  useEffect(() => {
    if (!open) {
      if (wasOpen.current) {
        wasOpen.current = false;
        triggerRef.current?.focus();
      }
      return;
    }
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    if (presentation === "services" || presentation === "barbers") dialog.querySelector<HTMLButtonElement>(".cashier-catalog-option:not(:disabled)")?.focus();
    else searchRef.current?.focus();
    wasOpen.current = true;
    return () => {
      if (dialog.open) dialog.close();
    };
  }, [open, presentation]);

  function choose(option: CashierChoice, source: HTMLButtonElement) {
    if (option.disabled) return;
    onPick?.(option, source);
    onChange(option.value);
    setQuery("");
    setOpen(false);
  }

  return <div className={`cashier-choice-field ${icon ? "cashier-console-choice" : ""} ${guided ? "cashier-guided-choice" : ""} ${className}`} data-complete={icon ? Boolean(value) : undefined} data-guided={icon ? guided : undefined}>
    {name && <input type="hidden" name={name} value={value} />}
    {icon ? <span className="cashier-console-step-label" aria-current={guided ? "step" : undefined}><span className="cashier-console-step-number">{step}</span><strong>{label}</strong><span className="cashier-console-step-status">{value ? <><Check aria-hidden="true" /> Listo</> : "Requerido"}</span></span> : <span>{label}</span>}
    <button id={id} ref={triggerRef} type="button" className={`cashier-catalog-trigger ${icon ? "cashier-console-trigger" : ""}`} aria-label={`${label}: ${selected?.label ?? placeholder}`} aria-haspopup="dialog" aria-expanded={open} aria-controls={`${id}-dialog`} aria-describedby={hint ? `${id}-hint` : undefined} disabled={disabled} onClick={() => { setQuery(""); setOpen(true); }}>
      {consoleArtwork && <span className="cashier-console-art" aria-hidden="true" style={{ backgroundImage: `linear-gradient(180deg, rgba(30, 23, 49, .04) 30%, rgba(30, 23, 49, .36) 100%), url(${JSON.stringify(consoleArtwork)})` }} />}
      {icon && <span className="cashier-console-icon">{icon}</span>}
      <span className="cashier-catalog-trigger-copy"><strong>{selected?.label ?? placeholder}</strong>{!icon && selected?.caption && <small>{selected.caption}</small>}</span><ChevronDown aria-hidden="true" />
    </button>
    {hint && <small id={`${id}-hint`} className="cashier-choice-guidance" role="status">{hint}</small>}
    {open && <dialog ref={dialogRef} id={`${id}-dialog`} className="cashier-catalog-dialog" data-presentation={presentation} aria-modal="true" aria-labelledby={`${id}-title`} onCancel={event => { event.preventDefault(); setOpen(false); }} onClick={event => { if (event.target === event.currentTarget) setOpen(false); }}>
      <div className={`cashier-catalog-dialog-layout${presentation === "services" ? " is-services" : ""}`}>
      {presentation === "services" && <button type="button" className="cashier-catalog-back is-outside" onClick={() => setOpen(false)}><ArrowLeft aria-hidden="true" /><span>Volver</span></button>}
      <div className="cashier-catalog-window">
        <header className="cashier-catalog-heading"><div><small>Catálogo de caja</small><h2 id={`${id}-title`}>Seleccionar {label.toLocaleLowerCase("es")}</h2></div>{presentation !== "services" && <button type="button" className={`cashier-catalog-back${presentation === "barbers" ? " is-cancel" : ""}`} onClick={() => setOpen(false)}>{presentation === "barbers" ? <X aria-hidden="true" /> : <ArrowLeft aria-hidden="true" />}<span>{presentation === "barbers" ? "Cancelar" : "Volver"}</span></button>}</header>
        {presentation === "list" && <label className="cashier-catalog-search"><Search aria-hidden="true" /><input ref={searchRef} type="search" value={query} onChange={event => setQuery(event.target.value)} autoComplete="off" placeholder={`Buscar ${label.toLocaleLowerCase("es")}...`} aria-label={`Buscar ${label.toLocaleLowerCase("es")}`} /></label>}
        <div className={`cashier-catalog-options is-${presentation}`} role="group" aria-label={`Opciones de ${label.toLocaleLowerCase("es")}`}>
          {filteredOptions.map(option => <button type="button" key={option.value} className={`cashier-catalog-option ${option.value === value ? "selected" : ""}`} aria-pressed={option.value === value} disabled={option.disabled} onClick={event => choose(option, event.currentTarget)}>
            {presentation !== "list" && <span className={`cashier-catalog-option-icon is-${presentation} ${option.imageUrl ? "has-photo" : ""}`} role={option.imageUrl ? "img" : undefined} aria-label={option.imageUrl ? `Foto de ${option.label}` : undefined} style={option.imageUrl ? { backgroundImage: `url(${JSON.stringify(option.imageUrl)})` } : undefined}>{!option.imageUrl && (presentation === "services" ? <Scissors aria-hidden="true" /> : <UserRound aria-hidden="true" />)}</span>}
            <span><strong>{option.label}</strong>{option.caption && <small>{option.caption}</small>}</span>{option.value === value && <Check aria-hidden="true" />}
          </button>)}
          {filteredOptions.length === 0 && <p className="cashier-catalog-empty">No encontramos opciones con ese texto.</p>}
        </div>
      </div>
      </div>
    </dialog>}
  </div>;
}

function CashierProductPicker({ id, products, quantities, disabled, onChoose }: { id: string; products: Row[]; quantities: Record<string, number>; disabled: boolean; onChoose: (productId: string, source: HTMLButtonElement, label: string, imageUrl?: string) => void }) {
  const uniqueId = `${id}-${useId().replace(/:/g, "")}`;
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const [view, setView] = useState<"grid" | "list">("grid");
  const triggerRef = useRef<HTMLButtonElement>(null);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const searchRef = useRef<HTMLInputElement>(null);
  const wasOpen = useRef(false);
  const availableProducts = products.filter(product => Number(product.stock ?? 0) > (quantities[String(product.id)] ?? 0));
  const normalizedQuery = query.trim().toLocaleLowerCase("es");
  const filteredProducts = normalizedQuery
    ? availableProducts.filter(product => [product.name, product.brand, product.presentation, product.category].some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalizedQuery)))
    : availableProducts;

  useEffect(() => {
    if (!open) {
      if (wasOpen.current) {
        wasOpen.current = false;
        triggerRef.current?.focus();
      }
      return;
    }
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    searchRef.current?.focus();
    wasOpen.current = true;
    return () => {
      if (dialog.open) dialog.close();
    };
  }, [open]);

  function choose(productId: string, source: HTMLButtonElement, label: string, imageUrl?: string) {
    onChoose(productId, source, label, imageUrl);
    setQuery("");
    setOpen(false);
  }

  return <>
    <button ref={triggerRef} id={uniqueId} type="button" className="cashier-product-picker-trigger" aria-haspopup="dialog" aria-expanded={open} aria-controls={`${uniqueId}-dialog`} disabled={disabled || availableProducts.length === 0} onClick={() => { setQuery(""); setOpen(true); }}>
      <PackageOpen aria-hidden="true" /><span>Añadir producto</span><ChevronDown aria-hidden="true" />
    </button>
    <dialog ref={dialogRef} id={`${uniqueId}-dialog`} className="cashier-product-picker-dialog" aria-labelledby={`${uniqueId}-title`} onCancel={event => { event.preventDefault(); setOpen(false); }} onClick={event => { if (event.target === event.currentTarget) setOpen(false); }}>
      <section className="cashier-product-picker-window">
        <header className="cashier-product-picker-heading"><div><small>Catálogo de productos</small><h2 id={`${uniqueId}-title`}>Agregar al cobro</h2></div><label className="cashier-product-picker-search"><Search aria-hidden="true" /><input ref={searchRef} type="search" value={query} onChange={event => setQuery(event.target.value)} autoComplete="off" placeholder="Buscar producto, marca o categoría" aria-label="Buscar producto" /></label><span>{filteredProducts.length} disponibles</span></header>
        <div className={`cashier-product-picker-results is-${view}`} role="group" aria-label="Productos disponibles">
          {filteredProducts.map(product => {
            const stock = Math.max(0, Number(product.stock ?? 0) - (quantities[String(product.id)] ?? 0));
            const meta = [product.brand, product.presentation].filter(Boolean).map(String).join(" · ");
            const imagePaths = Array.isArray(product.image_paths) ? product.image_paths.map(String) : [];
            const imageUrl = publicMediaUrl(imagePaths[0] ?? String(product.image_path ?? ""));
            return <button key={product.id} type="button" className="cashier-product-picker-option" aria-label={`Agregar ${String(product.name)} al cobro`} onClick={event => choose(String(product.id), event.currentTarget, String(product.name), imageUrl || undefined)}>
              <span className={`cashier-product-picker-photo ${imageUrl ? "has-photo" : ""}`} role={imageUrl ? "img" : "presentation"} aria-label={imageUrl ? `Foto de ${String(product.name)}` : undefined} style={imageUrl ? { backgroundImage: `url(${JSON.stringify(imageUrl)})` } : undefined}>{!imageUrl && <PackageOpen aria-hidden="true" />}</span>
              <span className="cashier-product-picker-copy"><strong>{String(product.name)}</strong><small>{meta || String(product.category ?? "Producto")}</small></span>
              <span className="cashier-product-picker-price"><strong>Bs {Number(product.price).toFixed(2)}</strong><small>{stock} disponibles</small></span>
            </button>;
          })}
          {filteredProducts.length === 0 && <p className="cashier-product-picker-empty">No hay productos disponibles con esa búsqueda.</p>}
        </div>
        <footer className="cashier-product-picker-actions" aria-label="Acciones del catálogo">
          <button type="button" aria-pressed={view === "grid"} className={view === "grid" ? "active" : ""} onClick={() => setView("grid")}><Grid2X2 aria-hidden="true" /><span>Cuadrícula</span></button>
          <button type="button" aria-pressed={view === "list"} className={view === "list" ? "active" : ""} onClick={() => setView("list")}><List aria-hidden="true" /><span>Lista</span></button>
          <button type="button" className="cancel" onClick={() => setOpen(false)}><X aria-hidden="true" /><span>Cancelar</span></button>
        </footer>
      </section>
    </dialog>
  </>;
}

function CashierUnexpectedCharge({ disabled, hasCharge, lineTitle, onAdd }: { disabled: boolean; hasCharge: boolean; lineTitle: string; onAdd: (description: string, amount: string) => void }) {
  const titleId = `cashier-charge-title-${useId().replace(/:/g, "")}`;
  const [open, setOpen] = useState(false);
  const [description, setDescription] = useState("");
  const [amount, setAmount] = useState("");
  const triggerRef = useRef<HTMLButtonElement>(null);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const descriptionRef = useRef<HTMLInputElement>(null);
  const wasOpen = useRef(false);
  const parsedAmount = Number(amount);
  const valid = description.trim().length >= 3 && Number.isFinite(parsedAmount) && parsedAmount > 0;

  useEffect(() => {
    if (!open) {
      if (wasOpen.current) {
        wasOpen.current = false;
        triggerRef.current?.focus();
      }
      return;
    }
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    descriptionRef.current?.focus();
    wasOpen.current = true;
    return () => {
      if (dialog.open) dialog.close();
    };
  }, [open]);

  function cancel() {
    setDescription("");
    setAmount("");
    setOpen(false);
  }

  function add() {
    if (!valid) return;
    onAdd(description.trim(), amount);
    cancel();
  }

  return <>
    <button ref={triggerRef} type="button" className="cashier-inline-action" aria-label={hasCharge ? "Cargo extra agregado" : "Agregar cargo extra al servicio"} disabled={disabled || hasCharge} onClick={() => setOpen(true)}>
      {hasCharge ? <Check aria-hidden="true" /> : <CirclePlus aria-hidden="true" />}{hasCharge ? "Cargo agregado" : "Cargo extra"}
    </button>
    <dialog ref={dialogRef} className="cashier-charge-dialog" aria-modal="true" aria-labelledby={titleId} onCancel={event => { event.preventDefault(); cancel(); }}>
      <section className="cashier-charge-window">
        <header><small>{lineTitle}</small><h2 id={titleId}>Agregar cargo imprevisto</h2><p>Ingresa el detalle y el monto. Se añadirá solo a este servicio.</p></header>
        <label>Detalle<input ref={descriptionRef} value={description} onChange={event => setDescription(event.target.value)} minLength={3} maxLength={160} required placeholder="Ej. Diseño o tratamiento adicional" /></label>
        <label>Monto en Bs<input type="number" min="0.01" step="0.01" value={amount} onChange={event => setAmount(event.target.value)} required /></label>
        <footer><button type="button" className="cancel" onClick={cancel}>Cancelar</button><button type="button" className="confirm" disabled={!valid} onClick={add}>Agregar cargo</button></footer>
      </section>
    </dialog>
  </>;
}

function ChoiceButtons({ name, label, value, options, onChange, onPick, className = "", popup = false, id, hint, placeholder, presentation = "list", icon, step, disabled = false, guided = false }: { name: string; label: string; value: string; options: CashierChoice[]; onChange: (value: string) => void; onPick?: (option: CashierChoice, source: HTMLButtonElement) => void; className?: string; popup?: boolean; id?: string; hint?: string; placeholder?: string; presentation?: CatalogPresentation; icon?: ReactNode; step?: string; disabled?: boolean; guided?: boolean }) {
  if (popup) return <CashierCatalogPicker id={id ?? name} name={name} label={label} value={value} options={options} onChange={onChange} onPick={onPick} placeholder={placeholder ?? `Seleccionar ${label.toLocaleLowerCase("es")}`} className={className} hint={hint} presentation={presentation} icon={icon} step={step} guided={guided} disabled={disabled} />;
  return <div className={`cashier-choice-field ${className}`}>
    <span>{label}</span><input type="hidden" name={name} value={value} />
    <div className="cashier-choice-buttons" role="group" aria-label={label}>{options.map(option => <button type="button" key={option.value} aria-pressed={value === option.value} className={value === option.value ? "active" : ""} onClick={() => onChange(option.value)}><strong>{option.label}</strong>{option.caption && <small>{option.caption}</small>}</button>)}</div>
  </div>;
}

type ServiceLine = { key: string; serviceId: string; barberId: string; attendeeLabel: string };
type GroupedCharge = { key: string; description: string; amount: string; unitPrice: number };
type GroupedProduct = { key: string; productId: string; quantity: number; unitPrice: number };
type GroupedServiceLine = { key: string; serviceId: string; barberId: string; attendeeLabel: string; charges: GroupedCharge[]; products: GroupedProduct[]; unitPrice: number };

function createEmptyServiceLine(): GroupedServiceLine {
  return { key: `service-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`, serviceId: "", barberId: "", attendeeLabel: "Titular", charges: [], products: [], unitPrice: 0 };
}

function serviceTitle(index: number, total: number) {
  if (total === 1) return "Servicio";
  const ordinals = ["Primer servicio", "Segundo servicio", "Tercer servicio", "Cuarto servicio", "Quinto servicio"];
  return ordinals[index] ?? `Servicio ${index + 1}`;
}

function useCashierRedemptionQuote(code: string, clientId: string, serviceLines: ServiceLine[]) {
  const [quote, setQuote] = useState<RedemptionQuote | null>(null);
  const [loading, setLoading] = useState(false);
  const normalizedCode = code.trim().toLocaleUpperCase("es");
  const fingerprint = JSON.stringify(serviceLines.map(line => ({ service_id: line.serviceId, barber_id: line.barberId })));
  useEffect(() => {
    if (!normalizedCode || !clientId || serviceLines.some(line => !line.serviceId || !line.barberId)) return;
    let active = true;
    const timer = window.setTimeout(async () => {
      setLoading(true);
      try {
        const { data, error } = await createClient().rpc("cashier_quote_redemption", {
          target_client_id: clientId,
          target_code: normalizedCode,
          service_lines: serviceLines.map(line => ({ service_id: line.serviceId, barber_id: line.barberId })),
        });
        if (!active) return;
        const result = data as { valid?: boolean; discount?: number; message?: string } | null;
        setQuote({ code: normalizedCode, clientId, fingerprint, valid: !error && Boolean(result?.valid), discount: Number(result?.discount ?? 0), message: error?.message ?? result?.message });
      } catch {
        if (active) setQuote({ code: normalizedCode, clientId, fingerprint, valid: false, discount: 0, message: "No se pudo validar el código." });
      } finally {
        if (active) setLoading(false);
      }
    }, 220);
    return () => { active = false; window.clearTimeout(timer); };
  }, [clientId, fingerprint, normalizedCode, serviceLines]);
  const current = quote?.code === normalizedCode && quote.clientId === clientId && quote.fingerprint === fingerprint ? quote : null;
  return { loading: Boolean(normalizedCode) && (loading || !current), valid: Boolean(current?.valid), discount: current?.discount ?? 0, message: current?.message };
}

function GroupedServiceSaleForm({ appointment, customerMode, onCustomerModeChange, clientId, onClientChange, guestName, onGuestNameChange, benefitMode, onBenefitModeChange, checkout, clients, visitHistory, services, barbers, products, busy, onSubmit }: { appointment?: Row; customerMode: "new" | "existing"; onCustomerModeChange: (mode: "new" | "existing") => void; clientId: string; onClientChange: (id: string) => void; guestName: string; onGuestNameChange: (name: string) => void; benefitMode: CashierBenefitMode; onBenefitModeChange: (mode: CashierBenefitMode) => void; checkout?: Row | null; clients: Row[]; visitHistory: Row[]; services: Row[]; barbers: Row[]; products: Row[]; busy: boolean; onSubmit: (event: FormEvent<HTMLFormElement>) => void }) {
  const [serviceLines, setServiceLines] = useState<GroupedServiceLine[]>(() => {
    const extraChargeAmount = Number(checkout?.extra_charge_amount ?? 0);
    const extraChargeDescription = String(checkout?.extra_charge_description ?? "");
    const primary: GroupedServiceLine = {
      key: "primary",
      serviceId: String(checkout?.actual_service_id ?? appointment?.service_id ?? ""),
      barberId: String(appointment?.barber_id ?? ""),
      attendeeLabel: "Titular",
      charges: extraChargeAmount > 0 && extraChargeDescription.trim().length >= 3 ? [{
        key: "barber-extra-charge",
        description: extraChargeDescription,
        amount: String(extraChargeAmount),
        unitPrice: extraChargeAmount,
      }] : [],
      products: checkout?.suggested_product_id ? [{ key: "suggested-product", productId: String(checkout.suggested_product_id), quantity: Number(checkout.product_quantity ?? 1), unitPrice: 0 }] : [],
      unitPrice: 0,
    };
    return checkout?.extra_service_id ? [primary, { key: "checkout-extra", serviceId: String(checkout.extra_service_id), barberId: primary.barberId, attendeeLabel: "Titular", charges: [], products: [], unitPrice: 0 }] : [primary];
  });
  const [activeServiceKey, setActiveServiceKey] = useState("primary");
  const [benefitOpen, setBenefitOpen] = useState(false);
  const [clientPointsState, setClientPointsState] = useState<{ clientId: string; points: number } | null>(null);
  const [manualPrices, setManualPrices] = useState<Record<string, string>>({});
  const [rewardQuotes, setRewardQuotes] = useState<RewardQuote[]>([]);
  const [quotedFingerprint, setQuotedFingerprint] = useState("");
  const [selectedReward, setSelectedReward] = useState("");
  const [promotionCode, setPromotionCode] = useState("");
  const [redemptionCode, setRedemptionCode] = useState("");
  const [checkoutKey] = useState(() => typeof crypto !== "undefined" && "randomUUID" in crypto ? crypto.randomUUID() : `checkout-${Date.now()}-${Math.random()}`);
  const quoteLinesPayload = JSON.stringify(serviceLines.map(line => ({ key: line.key, service_id: line.serviceId, barber_id: line.barberId, attendee_label: line.attendeeLabel })));
  const quoteFingerprint = `${clientId}:${quoteLinesPayload}`;
  useEffect(() => {
    const quoteLines = JSON.parse(quoteLinesPayload) as Array<{ key: string; service_id: string; barber_id: string }>;
    if (!clientId || quoteLines.some(line => !line.service_id || !line.barber_id)) return;
    let active = true;
    const timer = window.setTimeout(async () => {
      const supabase = createClient();
      const results = await Promise.all(quoteLines.map(async line => {
        const { data } = await supabase.rpc("cashier_quote_loyalty", { target_client_id: clientId, service_lines: [{ service_id: line.service_id, barber_id: line.barber_id }] });
        const serviceName = String(services.find(service => service.id === line.service_id)?.name ?? "Servicio");
        return ((data as RewardQuote[] | null) ?? []).map(quote => ({ ...quote, service_line_key: line.key, service_name: serviceName }));
      }));
      if (!active) return;
      const quotes = results.flat().filter(item => [50, 100].includes(item.points_cost) && item.balance > 50 && item.balance >= item.points_cost);
      const getRewardKey = (item: RewardQuote) => `${item.reward_id}:${item.barber_id}:${item.service_line_key ?? ""}`;
      setRewardQuotes(quotes);
      setQuotedFingerprint(quoteFingerprint);
      setSelectedReward(current => quotes.some(item => getRewardKey(item) === current) ? current : (quotes[0] ? getRewardKey(quotes[0]) : ""));
    }, 250);
    return () => { active = false; window.clearTimeout(timer); };
  }, [clientId, quoteFingerprint, quoteLinesPayload, services]);

  const serviceOptions = services.map(service => ({ value: service.id, label: String(service.name), caption: `Bs ${Number(service.price).toFixed(2)}` }));
  const barberOptions = barbers.map(barber => ({ value: barber.id, label: String(barber.display_name), caption: `${Number(barber.commission_percent ?? 0)}% comisión`, imageUrl: publicMediaUrl(String(barber.photo_path ?? "")) ?? "/cashier/illustrations/barber.jpg" }));
  const rewardKey = (item: RewardQuote) => `${item.reward_id}:${item.barber_id}:${item.service_line_key ?? ""}`;
  const pointsRewards = clientId && quotedFingerprint === quoteFingerprint ? rewardQuotes : [];
  const chosenQuote = pointsRewards.find(item => rewardKey(item) === selectedReward);
  const quoteLines = useMemo(() => (JSON.parse(quoteLinesPayload) as Array<{ key: string; service_id: string; barber_id: string; attendee_label: string }>).map(line => ({ key: line.key, serviceId: line.service_id, barberId: line.barber_id, attendeeLabel: line.attendee_label })), [quoteLinesPayload]);
  const redemptionQuote = useCashierRedemptionQuote(benefitMode === "code" ? redemptionCode : "", clientId, quoteLines);
  const chargeableLines = serviceLines.flatMap((line, serviceIndex) => {
    const service = services.find(item => item.id === line.serviceId);
    const entries: Array<{ key: string; lineKey: string; label: string; detail: string; base: number; quantity: number }> = [];
    if (service) entries.push({ key: `service:${line.key}`, lineKey: line.key, label: String(service.name), detail: `Servicio ${serviceIndex + 1} · ${String(barbers.find(item => item.id === line.barberId)?.display_name ?? "Peluquero")}`, base: Number(service.price), quantity: 1 });
    line.charges.forEach(charge => {
      const amount = Number(charge.amount);
      if (charge.description.trim().length < 3 || !Number.isFinite(amount) || amount <= 0) return;
      entries.push({ key: `charge:${charge.key}`, lineKey: line.key, label: charge.description, detail: `Atención ${serviceIndex + 1} · adicional`, base: amount, quantity: 1 });
    });
    line.products.forEach(item => {
      const product = products.find(row => row.id === item.productId);
      if (product) entries.push({ key: `product:${item.key}`, lineKey: line.key, label: String(product.name), detail: `Atención ${serviceIndex + 1} · ${item.quantity} ${item.quantity === 1 ? "unidad" : "unidades"}`, base: Number(product.price), quantity: item.quantity });
    });
    return entries;
  });
  const checkoutSubtotal = chargeableLines.reduce((total, item) => total + item.base * item.quantity, 0);
  const productUnits = serviceLines.reduce((total, line) => total + line.products.reduce((subtotal, item) => subtotal + item.quantity, 0), 0);
  const productQuantities = serviceLines.reduce<Record<string, number>>((totals, line) => {
    line.products.forEach(item => { totals[item.productId] = (totals[item.productId] ?? 0) + item.quantity; });
    return totals;
  }, {});
  const pendingExtraLine = serviceLines.slice(1).find(line => !line.serviceId || !line.barberId) ?? null;
  const activeLine = pendingExtraLine ?? serviceLines.find(line => line.key === activeServiceKey) ?? serviceLines[0] ?? null;
  const activeLineIndex = activeLine ? serviceLines.findIndex(line => line.key === activeLine.key) : 0;
  const guidedLine = serviceLines.find(line => !line.serviceId || !line.barberId) ?? null;
  const guidedField = guidedLine ? (!guidedLine.serviceId ? "service" : "barber") : null;
  const manuallyAdjustedTotal = chargeableLines.reduce((total, item) => {
    const requested = manualPrices[item.key] === undefined ? item.base : Number(manualPrices[item.key]);
    return total + Math.max(0, Math.min(item.base, Number.isFinite(requested) ? requested : item.base)) * item.quantity;
  }, 0);
  const manualLineDiscount = Math.max(0, checkoutSubtotal - manuallyAdjustedTotal);
  const now = new Date();
  const monthlyVisits = visitHistory.filter(item => {
    const date = new Date(String(item.starts_at));
    return String(item.client_id ?? "") === clientId && date.getFullYear() === now.getFullYear() && date.getMonth() === now.getMonth();
  });
  const promotionQuote = useCashierPromotionQuote(benefitMode === "promotion" ? promotionCode : "", checkoutSubtotal);
  const frequentDiscount = benefitMode === "frequent" && monthlyVisits.length > 0 ? Math.min(5, checkoutSubtotal) : 0;
  const estimatedTotal = benefitMode === "manual" ? manuallyAdjustedTotal : benefitMode === "promotion" ? promotionQuote.total : Math.max(0, checkoutSubtotal - frequentDiscount - (benefitMode === "points" ? Number(chosenQuote?.discount_amount ?? 0) : 0) - (benefitMode === "code" ? redemptionQuote.discount : 0));
  const appointmentProfile = appointment && clientId ? (clients.find(client => client.id === clientId) ?? { id: clientId, ...(appointment.profiles as Record<string, unknown> | null) }) as Row : null;
  const checkoutClient = appointmentProfile ?? (clientId ? clients.find(client => client.id === clientId) ?? null : null);
  const checkoutClientName = String(checkoutClient?.full_name ?? checkoutClient?.email ?? (guestName.trim() || "Cliente nuevo"));
  const checkoutClientContact = String(checkoutClient?.phone ?? checkoutClient?.email ?? (guestName.trim() ? "Cliente sin cuenta registrada" : "Completa sus datos en el panel de ingreso"));
  const clientPointsText = !clientId ? "Sin cuenta" : clientPointsState?.clientId === clientId ? `${clientPointsState.points} puntos` : "Consultando…";
  const reportClientPoints = useCallback((profileId: string, points: number) => setClientPointsState(current => current?.clientId === profileId && current.points === points ? current : { clientId: profileId, points }), []);
  const payloadLines = serviceLines.map(line => {
    const servicePrice = Number(services.find(item => item.id === line.serviceId)?.price ?? 0);
    const safePrice = (key: string, base: number) => {
      if (benefitMode !== "manual") return base;
      const requested = manualPrices[key] === undefined ? base : Number(manualPrices[key]);
      return Math.max(0, Math.min(base, Number.isFinite(requested) ? requested : base));
    };
    return {
      ...line,
      unitPrice: safePrice(`service:${line.key}`, servicePrice),
      charges: line.charges.map(charge => ({ ...charge, unitPrice: safePrice(`charge:${charge.key}`, Number(charge.amount) || 0) })),
      products: line.products.map(item => ({ ...item, unitPrice: safePrice(`product:${item.key}`, Number(products.find(product => product.id === item.productId)?.price ?? 0)) })),
    };
  });
  const checkoutBlockers: string[] = [];
  if (!appointment && customerMode === "existing" && !clientId) checkoutBlockers.push("Busca y selecciona un cliente antes de cobrar.");
  if (!appointment && customerMode === "new" && guestName.trim().length < 3) checkoutBlockers.push("Escribe el nombre del cliente con al menos 3 caracteres.");
  if (serviceLines.length === 0) checkoutBlockers.push("Agrega al menos un servicio.");
  if (chargeableLines.length === 0) checkoutBlockers.push("Selecciona un servicio para iniciar el cobro.");
  if (productUnits > 100) checkoutBlockers.push("El cobro admite hasta 100 unidades de producto.");
  serviceLines.forEach((line, index) => {
    const lineName = serviceTitle(index, serviceLines.length);
    if (!line.serviceId) checkoutBlockers.push(`Selecciona un servicio en ${lineName.toLocaleLowerCase("es")}.`);
    else if (!line.barberId) checkoutBlockers.push(`Selecciona el peluquero de ${lineName.toLocaleLowerCase("es")}.`);
    if (line.charges.length > 10) checkoutBlockers.push(`Quita cargos de ${lineName.toLocaleLowerCase("es")}; el máximo es 10.`);
    if (line.charges.some(charge => charge.description.trim().length < 3 || charge.description.trim().length > 160)) checkoutBlockers.push(`Completa el detalle del cargo de ${lineName.toLocaleLowerCase("es")} (3 a 160 caracteres).`);
    if (line.charges.some(charge => !Number.isFinite(Number(charge.amount)) || Number(charge.amount) <= 0 || Number(charge.amount) > 10_000)) checkoutBlockers.push(`Revisa el monto del cargo de ${lineName.toLocaleLowerCase("es")}; debe ser mayor a Bs 0 y no superar Bs 10.000.`);
    if (line.products.some(item => !item.productId || item.quantity < 1 || item.quantity > Number(products.find(product => product.id === item.productId)?.stock ?? 0))) checkoutBlockers.push(`Revisa los productos de ${lineName.toLocaleLowerCase("es")}; puede faltar stock.`);
  });
  if (!Number.isFinite(estimatedTotal) || estimatedTotal < 0) checkoutBlockers.push("El total no es válido. Revisa los precios y descuentos.");
  if (benefitMode === "promotion" && promotionQuote.loading) checkoutBlockers.push("Espera a que se valide el código de promoción.");
  else if (benefitMode === "promotion" && !promotionQuote.valid) checkoutBlockers.push(promotionQuote.message ?? "El código de promoción no es válido. Corrígelo o quítalo para continuar.");
  if (benefitMode === "code" && redemptionQuote.loading) checkoutBlockers.push("Espera a que se valide el código de canje.");
  else if (benefitMode === "code" && !redemptionQuote.valid) checkoutBlockers.push(redemptionQuote.message ?? "El código de canje no es válido. Corrígelo o quítalo para continuar.");
  if (benefitMode === "points" && !chosenQuote) checkoutBlockers.push("Selecciona una recompensa disponible antes de cobrar.");
  if (benefitMode === "manual" && chargeableLines.some(item => manualPrices[item.key] !== undefined && manualPrices[item.key].trim() === "")) checkoutBlockers.push("Completa todos los precios del ajuste manual.");
  const discountLabel = benefitMode === "manual" ? "Ajuste manual" : benefitMode === "frequent" ? "Cliente frecuente" : benefitMode === "points" ? `Canje · ${chosenQuote?.points_cost ?? "—"} puntos` : benefitMode === "promotion" ? "Promoción" : benefitMode === "code" ? "Canje" : "";
  const discountAmount = benefitMode === "manual" ? manualLineDiscount : benefitMode === "frequent" ? frequentDiscount : benefitMode === "points" ? Number(chosenQuote?.discount_amount ?? 0) : benefitMode === "promotion" ? promotionQuote.discount : benefitMode === "code" ? redemptionQuote.discount : 0;
  const selectBenefit = (mode: typeof benefitMode) => { onBenefitModeChange(mode); setPromotionCode(""); setRedemptionCode(""); };
  const hasFiftyPointReward = pointsRewards.some(reward => reward.points_cost === 50);
  const benefitTrigger = <div className="cashier-client-benefit-actions">
    {benefitOpen && <span className="cashier-client-points-reveal" role="status" aria-live="polite">{clientPointsText}</span>}
    <button type="button" className={`cashier-benefit-icon-trigger${benefitOpen ? " is-open" : ""}${hasFiftyPointReward ? " is-points-ready" : ""}`} aria-label={hasFiftyPointReward ? "Hay un descuento disponible con 50 puntos. Abrir beneficios" : "Ver puntos y beneficios del cliente"} aria-expanded={benefitOpen} aria-controls="cashier-service-benefits" onClick={() => setBenefitOpen(open => !open)}><Gift aria-hidden="true" /></button>
  </div>;
  const guideFocus = (id: string) => {
    window.requestAnimationFrame(() => {
      const target = document.getElementById(id);
      if (!(target instanceof HTMLElement)) return;
      target.focus({ preventScroll: true });
    });
  };
  const removeServiceLine = (lineKey: string) => {
    const nextLines = serviceLines.filter(line => line.key !== lineKey);
    if (nextLines.length === serviceLines.length) return;
    if (nextLines.length === 0) {
      const emptyLine = createEmptyServiceLine();
      setServiceLines([emptyLine]);
      setActiveServiceKey(emptyLine.key);
      return;
    }
    setServiceLines(nextLines);
    if (activeServiceKey === lineKey || !nextLines.some(line => line.key === activeServiceKey)) setActiveServiceKey(nextLines[0].key);
  };
  const cancelPendingService = () => {
    if (!pendingExtraLine) return;
    const previousLine = [...serviceLines].reverse().find(line => line.key !== pendingExtraLine.key);
    removeServiceLine(pendingExtraLine.key);
    setActiveServiceKey(previousLine?.key ?? serviceLines[0]?.key ?? "primary");
  };
  const addServiceLine = () => {
    if (serviceLines.length >= 12 || serviceLines.some(line => !line.serviceId || !line.barberId)) return;
    const line = createEmptyServiceLine();
    setServiceLines(current => [...current, line]);
    setActiveServiceKey(line.key);
    guideFocus(`cashier-service-${line.key}`);
  };
  const addUnexpectedCharge = (lineKey: string, description: string, amount: string) => {
    setServiceLines(lines => lines.map(line => line.key === lineKey && line.charges.length === 0
      ? { ...line, charges: [{ key: `charge-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`, description, amount, unitPrice: Number(amount) }] }
      : line));
  };
  const addProductToService = (lineKey: string, productId: string) => {
    const product = products.find(item => item.id === productId);
    if (!product || productUnits >= 100 || (productQuantities[productId] ?? 0) >= Number(product.stock ?? 0)) return null;
    const existingItem = serviceLines.find(line => line.key === lineKey)?.products.find(item => item.productId === productId);
    const itemKey = existingItem?.key ?? `product-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    setServiceLines(lines => lines.map(line => {
      if (line.key !== lineKey) return line;
      const existing = line.products.find(item => item.productId === productId);
      if (existing) return { ...line, products: line.products.map(item => item.productId === productId ? { ...item, quantity: item.quantity + 1 } : item) };
      return { ...line, products: [...line.products, { key: itemKey, productId, quantity: 1, unitPrice: Number(product.price) }] };
    }));
    return itemKey;
  };
  const removeCartItem = (key: string) => {
    const separator = key.indexOf(":");
    const kind = key.slice(0, separator);
    const itemKey = key.slice(separator + 1);
    if (kind === "service") {
      removeServiceLine(itemKey);
      return;
    }
    setServiceLines(lines => lines.map(line => kind === "charge"
      ? { ...line, charges: line.charges.filter(charge => charge.key !== itemKey) }
      : kind === "product" ? { ...line, products: line.products.filter(product => product.key !== itemKey) } : line));
  };

  return <form className="admin-form cashier-service-checkout" noValidate onSubmit={onSubmit}>
    <input type="hidden" name="sale_kind" value="service" />
    <input type="hidden" name="appointment_id" value={appointment?.id ?? ""} />
    <input type="hidden" name="checkout_idempotency_key" value={checkoutKey} />
    <input type="hidden" name="service_lines_payload" value={JSON.stringify(payloadLines)} />
    <input type="hidden" name="selected_reward_id" value={benefitMode === "points" ? chosenQuote?.reward_id ?? "" : ""} />
    <input type="hidden" name="selected_reward_barber_id" value={benefitMode === "points" ? chosenQuote?.barber_id ?? "" : ""} />
    <input type="hidden" name="selected_reward_service_line_key" value={benefitMode === "points" ? chosenQuote?.service_line_key ?? "" : ""} />
    <input type="hidden" name="redemption_code" value={benefitMode === "code" ? redemptionCode : ""} />
    <input type="hidden" name="promotion_code" value={benefitMode === "promotion" ? promotionCode : ""} />
    <input type="hidden" name="manual_discount" value={benefitMode === "frequent" ? frequentDiscount : 0} />
    <div className={appointment ? "cashier-service-details" : "cashier-service-details has-client-fields"}>
      <div className={appointment ? "cashier-workflow-heading" : "cashier-workflow-heading has-client-modes"}>
        <p>Transacción de caja</p>
        <h1 id="cashier-workflow-title">Cobrar servicio</h1>
        {!appointment && <div className="cashier-client-modes cashier-client-modes-heading" role="group" aria-label="Tipo de cliente">
          <button type="button" aria-pressed={customerMode === "new"} className={customerMode === "new" ? "active" : ""} onClick={() => onCustomerModeChange("new")}>Cliente nuevo</button>
          <button type="button" aria-pressed={customerMode === "existing"} className={customerMode === "existing" ? "active" : ""} onClick={() => onCustomerModeChange("existing")}>Cliente registrado</button>
        </div>}
      </div>
      {!appointment && <ClientFields key={customerMode} clients={clients} mode={customerMode} onClientChange={onClientChange} guestName={guestName} onGuestNameChange={onGuestNameChange} />}
      <fieldset className="wide cashier-line-group cashier-attention-group"><legend><span className="cashier-section-step">2</span> Servicio a cobrar <span className="cashier-service-count">{serviceLines.length} {serviceLines.length === 1 ? "servicio" : "servicios"} en cobro</span></legend>
        <div className="cashier-attention-list">{activeLine && (() => {
          const line = activeLine;
          const service = services.find(item => item.id === line.serviceId);
          const serviceGuidance = guidedLine?.key === line.key && guidedField === "service";
          const barberGuidance = guidedLine?.key === line.key && guidedField === "barber";
          return <article className={`cashier-attention-card${serviceLines.length === 1 ? " is-single" : ""}`} key={line.key}>
            {serviceLines.length > 1 && <header className="cashier-attention-heading"><strong>{serviceTitle(activeLineIndex, serviceLines.length)}</strong>{service && <span className="cashier-attention-price">Bs {Number(service.price).toFixed(2)}</span>}</header>}
            <div className="cashier-attention-fields">
              <ChoiceButtons id={`cashier-service-${line.key}`} name="line_service_id" label="Servicio" placeholder="Elegir…" step="01" guided={serviceGuidance} presentation="services" icon={<Scissors aria-hidden="true" />} value={line.serviceId} onPick={(option, source) => animateCashierCartFlight(source, { itemKey: `service:${line.key}`, label: option.label })} onChange={value => { setServiceLines(lines => lines.map(item => item.key === line.key ? { ...item, serviceId: value, barberId: "" } : item)); guideFocus(`cashier-barber-${line.key}`); }} options={serviceOptions} className="cashier-service-choice" popup />
              <ChoiceButtons id={`cashier-barber-${line.key}`} name="line_barber_id" label="Peluquero" placeholder="Elegir…" step="02" guided={barberGuidance} presentation="barbers" icon={<UserRound aria-hidden="true" />} value={line.barberId} disabled={!line.serviceId} options={barberOptions} onChange={value => setServiceLines(lines => lines.map(item => item.key === line.key ? { ...item, barberId: value } : item))} className="cashier-barber-choice" popup />
            </div>
            {line.charges[0] && <p className="cashier-attention-charge-summary"><Check aria-hidden="true" /> Cargo agregado: {line.charges[0].description} · Bs {Number(line.charges[0].amount).toFixed(2)}</p>}
          </article>;
        })()}</div>
        {pendingExtraLine ? <div className="cashier-service-line-actions is-canceling"><button type="button" className="cashier-cancel-service" aria-label={`Cancelar ${serviceTitle(serviceLines.findIndex(line => line.key === pendingExtraLine.key), serviceLines.length).toLocaleLowerCase("es")}`} onClick={cancelPendingService}><X aria-hidden="true" /> Cancelar</button></div> : activeLine?.serviceId && activeLine.barberId && <div className="cashier-service-line-actions">
          <button type="button" className="cashier-add-line" aria-label="Agregar otro servicio al cobro" disabled={serviceLines.length >= 12} onClick={addServiceLine}><CirclePlus aria-hidden="true" /> Otro servicio</button>
          <CashierUnexpectedCharge disabled={false} hasCharge={activeLine.charges.length > 0} lineTitle={serviceTitle(activeLineIndex, serviceLines.length)} onAdd={(description, amount) => addUnexpectedCharge(activeLine.key, description, amount)} />
          <CashierProductPicker id={`cashier-product-${activeLine.key}`} products={products} quantities={productQuantities} disabled={productUnits >= 100} onChoose={(productId, source, label, imageUrl) => {
            const itemKey = addProductToService(activeLine.key, productId);
            if (itemKey) animateCashierCartFlight(source, { itemKey: `product:${itemKey}`, label, imageUrl });
          }} />
        </div>}
      </fieldset>
    </div>
    <aside className="cashier-service-payment">
      <header className="cashier-checkout-summary-heading"><h2 id="cashier-checkout-cart-title">Detalle del cobro</h2><span>{chargeableLines.length} {chargeableLines.length === 1 ? "artículo" : "artículos"}</span></header>
      {checkoutClient ? <div className="cashier-checkout-client-profile"><CashierClientProfileCard client={checkoutClient} visitHistory={visitHistory} compact showPoints={false} actions={benefitTrigger} onPointsBalance={reportClientPoints} /></div> : <section className="cashier-checkout-client" aria-label="Cliente del cobro">
        <span className="cashier-checkout-client-avatar" aria-hidden="true">{checkoutClientName.trim().slice(0, 1).toLocaleUpperCase("es")}</span>
        <span className="cashier-checkout-client-copy"><strong>{checkoutClientName}</strong><span>{checkoutClientContact}</span></span>
      </section>}
      <section className="cashier-checkout-cart" aria-labelledby="cashier-checkout-cart-title">
        {chargeableLines.length ? <div className="cashier-checkout-cart-list">{chargeableLines.map(item => {
          const requested = manualPrices[item.key] === undefined ? item.base : Number(manualPrices[item.key]);
          const unitPrice = benefitMode === "manual" ? Math.max(0, Math.min(item.base, Number.isFinite(requested) ? requested : item.base)) : item.base;
          const removeLabel = item.key.startsWith("service:") ? `Quitar ${item.label} y sus adicionales del cobro` : `Quitar ${item.label} del cobro`;
          return <article className={`cashier-checkout-cart-line ${activeServiceKey === item.lineKey ? "is-active" : ""}`} data-cart-item-key={item.key} key={item.key}><button type="button" className="cashier-checkout-cart-edit" aria-label={`Editar ${item.label} en la consola de servicio`} aria-current={activeServiceKey === item.lineKey ? "true" : undefined} onClick={() => setActiveServiceKey(item.lineKey)}><strong>{item.label}</strong><small>{item.detail}</small></button><b>Bs {(unitPrice * item.quantity).toFixed(2)}</b><button type="button" className="cashier-checkout-cart-remove" aria-label={removeLabel} onClick={() => removeCartItem(item.key)}><Trash2 aria-hidden="true" /></button></article>;
        })}</div> : <p className="cashier-checkout-cart-empty"><ShoppingBag aria-hidden="true" />Agrega artículos desde la consola.</p>}
      </section>
      <div className="cashier-total-preview">{discountAmount > 0 && <span>{discountLabel}<b>− Bs {discountAmount.toFixed(2)}</b></span>}<strong>Total a cobrar <b>Bs {estimatedTotal.toFixed(2)}</b></strong></div>
      {benefitOpen && <section id="cashier-service-benefits" className="cashier-benefit-panel" aria-label="Beneficios y descuentos">
          <div className="cashier-benefit-modes" role="group" aria-label="Tipo de descuento">
            <button type="button" aria-pressed={benefitMode === "manual"} className={benefitMode === "manual" ? "active" : ""} onClick={() => selectBenefit("manual")}>Manual</button>
            {pointsRewards.length > 0 && <button type="button" aria-pressed={benefitMode === "points"} className={`cashier-points-option ${benefitMode === "points" ? "active" : ""}`} onClick={() => { selectBenefit("points"); setSelectedReward(rewardKey(pointsRewards[0])); }}><Gift /> Puntos</button>}
            <button type="button" aria-pressed={benefitMode === "promotion"} className={benefitMode === "promotion" ? "active" : ""} onClick={() => selectBenefit("promotion")}>Promoción</button>
            <button type="button" aria-pressed={benefitMode === "code"} className={benefitMode === "code" ? "active" : ""} onClick={() => selectBenefit("code")}>Canje</button>
            {clientId && monthlyVisits.length > 0 && <button type="button" aria-pressed={benefitMode === "frequent"} className={benefitMode === "frequent" ? "active" : ""} onClick={() => selectBenefit("frequent")}>Frecuente</button>}
          </div>
          {benefitMode === "manual" && <div className="cashier-manual-price-list">{chargeableLines.map(item => <label key={item.key}><span><strong>{item.label}</strong><small>{item.detail} · {item.quantity > 1 ? `${item.quantity} × ` : ""}Bs {item.base.toFixed(2)}</small></span><span className="cashier-manual-price"><small>Bs</small><input aria-label={`Nuevo precio para ${item.label}`} type="number" min="0" max={item.base} step="0.01" required value={manualPrices[item.key] ?? item.base.toFixed(2)} onChange={event => setManualPrices(current => ({ ...current, [item.key]: event.target.value }))} /></span></label>)}<p>Descuento manual <strong>− Bs {manualLineDiscount.toFixed(2)}</strong></p></div>}
          {benefitMode === "points" && <div className="cashier-reward-options">{pointsRewards.map(reward => <label className={selectedReward === rewardKey(reward) ? "selected" : ""} key={rewardKey(reward)}><input type="radio" name="reward_choice" checked={selectedReward === rewardKey(reward)} onChange={() => setSelectedReward(rewardKey(reward))} /><span><strong>{reward.points_cost === 50 ? "50% de un servicio" : "100% de un servicio"}</strong><small>{reward.service_name} · {reward.barber_name} · quedan {reward.balance - reward.points_cost} puntos</small></span><b>− Bs {Number(reward.discount_amount).toFixed(2)}</b></label>)}</div>}
          {benefitMode === "promotion" && <label className="cashier-benefit-code">Código de promoción<input name="promotion_code_input" value={promotionCode} onChange={event => setPromotionCode(event.target.value)} autoCapitalize="characters" required />{promotionQuote.loading ? <small role="status">Validando código…</small> : promotionCode.trim() && !promotionQuote.valid ? <small role="alert">{promotionQuote.message ?? "Código no válido o agotado."}</small> : promotionQuote.valid ? <small className="cashier-promotion-valid">Descuento: Bs {promotionQuote.discount.toFixed(2)}</small> : null}</label>}
          {benefitMode === "code" && <label className="cashier-benefit-code">Código de canje<input name="redemption_code_input" value={redemptionCode} onChange={event => setRedemptionCode(event.target.value)} autoCapitalize="characters" required />{redemptionQuote.loading ? <small role="status">Validando canje…</small> : redemptionCode.trim() && !redemptionQuote.valid ? <small role="alert">{redemptionQuote.message ?? "Canje no válido, vencido o sin servicios elegibles."}</small> : redemptionQuote.valid ? <small className="cashier-promotion-valid">Descuento: Bs {redemptionQuote.discount.toFixed(2)}</small> : null}</label>}
          {benefitMode === "frequent" && <p className="cashier-benefit-note">Descuento de cliente frecuente: Bs {frequentDiscount.toFixed(2)}</p>}
        </section>}
      <PaymentFields total={estimatedTotal} compactAdd>{paymentValid => {
        const submitBlocker = checkoutBlockers[0] ?? (!paymentValid ? `El pago distribuido debe sumar Bs ${estimatedTotal.toFixed(2)}. Ajusta los montos de efectivo y QR.` : "");
        return <>
          <input type="hidden" name="checkout_blocker" value={submitBlocker} />
          <button type="submit" className="button button-dark wide" disabled={busy}><ReceiptText aria-hidden="true" /> {busy ? "Registrando cobro…" : "Confirmar pago"}</button>
        </>;
      }}</PaymentFields>
    </aside>
  </form>;
}

function ProductDashboard({ products, barbers, clients, visitHistory, customerMode, clientId, onClientChange, guestName, onGuestNameChange, guestPhone, onGuestPhoneChange, busy, onSubmit }: {
  products: Row[];
  barbers: Row[];
  clients: Row[];
  visitHistory: Row[];
  customerMode: "new" | "existing";
  clientId: string;
  onClientChange: (id: string) => void;
  guestName: string;
  onGuestNameChange: (name: string) => void;
  guestPhone: string;
  onGuestPhoneChange: (phone: string) => void;
  busy: boolean;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
}) {
  return products.length
    ? <div className="cashier-product-workspace"><CashierProductSaleForm key={customerMode} products={products} barbers={barbers} clients={clients} visitHistory={visitHistory} customerMode={customerMode} clientId={clientId} onClientChange={onClientChange} guestName={guestName} onGuestNameChange={onGuestNameChange} guestPhone={guestPhone} onGuestPhoneChange={onGuestPhoneChange} busy={busy} onSubmit={onSubmit} /></div>
    : <section className="admin-panel cashier-inline-empty"><PackageOpen /><strong>No hay productos disponibles para vender</strong><span>Revisa el inventario con Administración y vuelve a Caja cuando haya existencias.</span></section>;
}
function ReservationDashboard({ reservations, barbers, visitHistory, busy, onCollect, timezone }: { reservations: Row[]; barbers: Row[]; visitHistory: Row[]; busy: boolean; onCollect: (event: FormEvent<HTMLFormElement>, reservationId: string) => void; timezone: string }) {
  const expiredCount = reservations.filter(reservation => Boolean(reservation.is_expired)).length;
  const reservedValue = reservations.filter(reservation => !reservation.is_expired).reduce((sum, reservation) => sum + Number(reservation.price_snapshot) * Number(reservation.quantity), 0);
  return <section className="admin-panel cashier-reservations"><div className="dash-list-head"><div><small>RETIRO EN EL LOCAL</small><h2>Productos apartados</h2></div><PackageCheck /></div><p className="admin-help">Confirma la identidad del cliente antes de cobrar. Al finalizar, el apartado sale de esta lista, se descuenta el stock y se crea un comprobante a su nombre.</p><div className="cashier-reservation-overview"><article><span>Apartados</span><strong>{reservations.length}</strong></article><article><span>Por cobrar</span><strong>Bs {reservedValue.toFixed(2)}</strong></article><article><span>Vencidos</span><strong>{expiredCount}</strong></article></div><div className="cashier-reservation-list">{reservations.length ? reservations.map(reservation => {
    const client = reservation.profiles as { full_name?: string; email?: string; phone?: string } | null;
    const product = reservation.products as { name?: string; brand?: string; presentation?: string; stock?: number } | null;
    const expiresAt = new Date(String(reservation.expires_at));
    const expired = Boolean(reservation.is_expired);
    const total = Number(reservation.price_snapshot) * Number(reservation.quantity);
    const clientName = String(client?.full_name ?? client?.email ?? "Cliente");
    const productName = String(product?.name ?? "Producto");
    const profile = client ? { id: String(reservation.client_id), ...client } as Row : null;
    return <article className={expired ? "expired" : ""} key={reservation.id}><div className="cashier-reservation-main"><span className="cashier-reservation-icon"><PackageOpen /></span><div><small>{expired ? "APARTADO VENCIDO" : "LISTO PARA RETIRO"}</small><h3>{productName}</h3><p>{[product?.brand, product?.presentation].filter(Boolean).join(" · ") || "Sin presentación registrada"}</p></div></div><dl><div><dt>Cliente</dt><dd>{clientName}</dd></div><div><dt>Contacto</dt><dd>{String(client?.phone ?? client?.email ?? "Sin contacto")}</dd></div><div><dt>Cantidad</dt><dd>{String(reservation.quantity)} unidad(es)</dd></div><div><dt>Total reservado</dt><dd>Bs {total.toFixed(2)}</dd></div><div><dt>Vencimiento</dt><dd>{new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeStyle: "short", timeZone: timezone }).format(expiresAt)}</dd></div><div><dt>Stock físico</dt><dd>{String(product?.stock ?? 0)}</dd></div></dl>{expired ? <p className="cashier-reservation-expired">Este apartado venció; el cliente debe realizar uno nuevo.</p> : <CashierWorkflowWindow title={`Cobrar ${productName}`} description={`Comprobante para ${clientName}. El precio reservado es Bs ${total.toFixed(2)}.`} triggerLabel="Cobrar y entregar" triggerIcon={<ReceiptText />} cancelPlacement="form" size="large"><ReservationCollectForm reservationId={reservation.id} total={total} clientName={clientName} productName={productName} quantity={Number(reservation.quantity)} client={profile} visitHistory={visitHistory} barbers={barbers} busy={busy} onCollect={onCollect} /></CashierWorkflowWindow>}</article>;
  }) : <div className="cashier-empty-state"><PackageCheck/><strong>No hay productos apartados pendientes</strong><span>Los pedidos para retiro aparecerán aquí.</span></div>}</div></section>;
}

function ReservationCollectForm({ reservationId, total, clientName, productName, quantity, client, visitHistory, barbers, busy, onCollect }: { reservationId: string; total: number; clientName: string; productName: string; quantity: number; client: Row | null; visitHistory: Row[]; barbers: Row[]; busy: boolean; onCollect: (event: FormEvent<HTMLFormElement>, reservationId: string) => void }) {
  const [recommendedBy, setRecommendedBy] = useState("");
  const barberChoices = [{ value: "", label: "Sin peluquero asociado" }, ...barbers.map(barber => ({ value: barber.id, label: String(barber.display_name) }))];
  return <form className="admin-form cashier-reservation-checkout" onSubmit={event => onCollect(event, reservationId)}><div className="wide cashier-reservation-summary"><strong>{clientName}</strong><span>{productName} · {quantity} unidad(es) · Bs {total.toFixed(2)}</span></div>{client && <div className="wide"><CashierClientProfileCard client={client} visitHistory={visitHistory} /></div>}<ChoiceButtons name="recommended_by" label="Vendido o recomendado por" value={recommendedBy} onChange={setRecommendedBy} options={barberChoices} /><PaymentFields total={total} allowPromotion>{paymentValid => <div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy || !paymentValid}><ReceiptText /> Confirmar pago, entrega y comprobante</button></div>}</PaymentFields></form>;
}

function DailyLedger({ movements, shift, operator, busy, onMovement, onClose, workDate, timezone }: { movements: Row[]; shift: Row; operator: string; busy: boolean; onMovement: (event: FormEvent<HTMLFormElement>) => void; onClose: (event: FormEvent<HTMLFormElement>) => void; workDate: string; timezone: string }) {
  const { openDocument } = useCashierPrintPreview();
  const printButtonRef = useRef<HTMLButtonElement>(null);
  const opening = Number(shift.opening_amount ?? 0);
  const income = movements.reduce((sum, item) => sum + Math.max(Number(item.amount ?? 0), 0), 0);
  const expenses = movements.reduce((sum, item) => sum + Math.abs(Math.min(Number(item.amount ?? 0), 0)), 0);
  const cash = opening + movements.filter(item => item.payment_method === "cash").reduce((sum, item) => sum + Number(item.amount ?? 0), 0);
  const qr = movements.filter(item => item.payment_method === "qr").reduce((sum, item) => sum + Number(item.amount ?? 0), 0);
  const registered = opening + income - expenses;
  const openedAt = new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeStyle: "short", timeZone: timezone }).format(new Date(String(shift.opened_at)));
  const reportDate = new Intl.DateTimeFormat("es-BO", { dateStyle: "long", timeZone: timezone }).format(new Date(`${workDate}T12:00:00Z`));
  const rows = movements.map(item => ({
    id: item.id,
    time: new Intl.DateTimeFormat("es-BO", { timeStyle: "short", timeZone: timezone }).format(new Date(String(item.created_at))),
    movement: movementLabel(String(item.kind)),
    detail: String(item.reason ?? "Sin glosa"),
    method: paymentLabel(String(item.payment_method)),
    amount: Number(item.amount ?? 0),
  }));
  const printDocument = <section className="cashier-ledger-print-report cashier-print-document" data-print-document="ledger" aria-label="Reporte para imprimir del libro diario">
    <header className="cashier-ledger-print-heading">
      <Brand linked={false} />
      <div><h1>Libro diario de caja</h1><time>{reportDate}</time></div>
    </header>
    <div className="cashier-ledger-print-meta">
      <div><span>Operador</span><strong>{operator}</strong></div>
      <div><span>Apertura</span><strong>{openedAt}</strong></div>
      <div><span>Monto inicial</span><strong>Bs {opening.toFixed(2)}</strong></div>
    </div>
    <section className="cashier-ledger-print-summary" aria-label="Totales del turno">
      <article><span>Ingresos</span><strong>Bs {income.toFixed(2)}</strong></article>
      <article><span>Egresos</span><strong>Bs {expenses.toFixed(2)}</strong></article>
      <article><span>Efectivo esperado</span><strong>Bs {cash.toFixed(2)}</strong></article>
      <article><span>Saldo QR</span><strong>Bs {qr.toFixed(2)}</strong></article>
      <article className="grand-total"><span>Total registrado</span><strong>Bs {registered.toFixed(2)}</strong></article>
    </section>
    <table className="cashier-ledger-print-table">
      <thead><tr><th>Hora</th><th>Movimiento</th><th>Detalle</th><th>Método</th><th>Importe</th></tr></thead>
      <tbody>
        {rows.length ? rows.map(row => <tr key={row.id}><td>{row.time}</td><td>{row.movement}</td><td>{row.detail}</td><td>{row.method}</td><td>Bs {row.amount.toFixed(2)}</td></tr>) : <tr><td colSpan={5}>Sin movimientos registrados en este turno.</td></tr>}
      </tbody>
    </table>
    <footer className="cashier-ledger-print-footer">
      <div className="cashier-ledger-print-signatures"><div><span /><small>Firma cajero/a</small></div><div><span /><small>Firma administrador/a</small></div></div>
      <div className="cashier-ledger-print-page"><span>Libro diario · {workDate}</span><span>LEGEND CLUB Barber-Shop · Caja</span></div>
    </footer>
  </section>;
  return <>
    <section className="admin-panel cashier-ledger no-print">
      <div className="dash-list-head">
        <div><small>TURNO · {workDate}</small><h2>Movimientos del turno</h2></div>
        <div className="dash-row-actions">
          <button ref={printButtonRef} type="button" onClick={() => openDocument({ title: "Vista previa del libro diario", content: printDocument, kind: "ledger" }, printButtonRef.current)}><Printer /> Vista previa e imprimir</button>
          <CashierWorkflowWindow title="Registrar movimiento" description="Todo movimiento requiere una glosa clara." triggerLabel="Nuevo movimiento" cancelPlacement="form" variant="secondary">
            <MovementForm busy={busy} onSubmit={onMovement} />
          </CashierWorkflowWindow>
        </div>
      </div>
      <div className="cashier-ledger-meta">
        <span>Operador: {operator}</span>
        <span>Apertura: {openedAt}</span>
        <span>Monto inicial: Bs {opening.toFixed(2)}</span>
      </div>
      <section className="cashier-ledger-summary" aria-label="Resumen del turno">
        <article><span>Ingresos</span><strong>Bs {income.toFixed(2)}</strong></article>
        <article><span>Egresos</span><strong>Bs {expenses.toFixed(2)}</strong></article>
        <article><span>Total efectivo</span><strong>Bs {cash.toFixed(2)}</strong></article>
        <article><span>Total QR</span><strong>Bs {qr.toFixed(2)}</strong></article>
        <article className="ledger-grand-total"><span>Total registrado</span><strong>Bs {registered.toFixed(2)}</strong></article>
      </section>
      <div className="cashier-ledger-table">
        <div className="ledger-row ledger-head"><span>Hora</span><span>Movimiento</span><span>Glosa</span><span>Método</span><span>Importe</span></div>
        {rows.length ? rows.map(row => <div className="ledger-row" key={row.id}><span>{row.time}</span><span>{row.movement}</span><span>{row.detail}</span><span>{row.method}</span><b>Bs {row.amount.toFixed(2)}</b></div>) : <p className="admin-help">Aún no existen movimientos en este turno.</p>}
      </div>
      <div className="cashier-close-action">
        <CashierWorkflowWindow title="Cerrar y conciliar caja" description="Realiza esta acción al finalizar el turno." triggerLabel="Cerrar turno" cancelPlacement="form" variant="ghost">
          <form className="admin-form" onSubmit={onClose}>
            <label className="wide">Efectivo contado Bs<input name="counted" type="number" min="0" step="0.5" required /></label>
            <label className="wide">Glosa de cierre<input name="notes" required /></label>
            <div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy}>Cerrar y conciliar</button></div>
          </form>
        </CashierWorkflowWindow>
      </div>
    </section>

  </>;
}
function MovementForm({ busy, onSubmit }: { busy: boolean; onSubmit: (event: FormEvent<HTMLFormElement>) => void }) {
  const [kind, setKind] = useState("income");
  const [method, setMethod] = useState("cash");
  return <form className="admin-form cashier-movement-form" onSubmit={onSubmit}>
    <ChoiceButtons name="kind" label="Tipo de movimiento" value={kind} onChange={setKind} options={[{ value: "income", label: "Ingreso" }, { value: "expense", label: "Egreso" }, { value: "adjustment", label: "Ajuste" }]} />
    <label>Monto Bs<input name="amount" type="number" min="0.5" step="0.5" required /></label>
    <ChoiceButtons name="method" label="Medio de pago" value={method} onChange={setMethod} options={[{ value: "cash", label: "Efectivo" }, { value: "qr", label: "QR" }]} />
    <label>Glosa<input name="reason" required placeholder="Concepto y responsable" /></label>
    <div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy}>Registrar en libro diario</button></div>
  </form>;
}
function movementLabel(kind: string) { return ({ sale: "Venta", income: "Ingreso", expense: "Egreso", refund: "Devolución", adjustment: "Ajuste" } as Record<string, string>)[kind] ?? kind; }
function paymentLabel(method: string) { return ({ cash: "Efectivo", qr: "QR" } as Record<string, string>)[method] ?? method; }

function Settlements({ barbers, payouts, pendingByBarber, servicesToday, workDate }: { barbers: Row[]; payouts: Row[]; pendingByBarber: Map<string, number>; servicesToday: Record<string, number>; workDate: string }) {
  const archivedPayouts = payouts.filter(payout => !barbers.some(barber => barber.id === payout.barber_id));
  const preparedTotal = payouts.filter(payout => payout.status === "approved").reduce((total, payout) => total + Number(payout.commission_amount ?? 0), 0);
  const pendingTotal = [...pendingByBarber.values()].reduce((total, amount) => total + amount, 0) + preparedTotal;
  const paidCount = payouts.filter(payout => payout.status === "paid").length;
  const recordCount = barbers.length + archivedPayouts.length;
  return <section className="admin-panel cashier-team-panel">
    <div className="dash-list-head"><div><small>CIERRE DEL EQUIPO · {workDate}</small><h2>Cierre por peluquero</h2></div><Calculator /></div>
    <p className="admin-help">Actividad de hoy y comisiones de servicios pendientes para liquidar.</p>
    <div className="cashier-settlement-overview"><article><span>Personas en el cierre</span><strong>{recordCount}</strong></article><article><span>Saldo pendiente</span><strong>Bs {pendingTotal.toFixed(2)}</strong></article><article><span>Pagadas hoy</span><strong>{paidCount}</strong></article></div>
    {recordCount ? <><div className="cashier-barber-grid">{barbers.map(barber => {
      const payout = payouts.find(item => item.barber_id === barber.id);
      const preparedCommission = payouts.filter(item => item.barber_id === barber.id && item.status === "approved").reduce((total, item) => total + Number(item.commission_amount ?? 0), 0);
      const commission = (pendingByBarber.get(barber.id) ?? 0) + preparedCommission;
      const name = String(barber.display_name ?? "Peluquero");
      const imageUrl = publicMediaUrl(String(barber.photo_path ?? ""));
      const specialties = Array.isArray(barber.specialties) ? barber.specialties.map(String).filter(Boolean).join(" · ") : "";
      const initials = name.trim().split(/\s+/).slice(0, 2).map(part => part[0]).join("").toLocaleUpperCase("es");
      return <Link key={barber.id} className="cashier-barber-card" href={`/caja/liquidaciones/${barber.id}`} aria-label={`Ver liquidación de ${name}`}>
        <span className="cashier-barber-portrait">{imageUrl ? <Image src={imageUrl} alt={`Foto de ${name}`} width={88} height={88} unoptimized /> : <b>{initials}</b>}</span>
        <span className="cashier-barber-identity"><strong>{name}</strong><small>{specialties || String(barber.bio ?? "Equipo Legend Club")}</small><i>Comisión por servicio · {Number(barber.commission_percent ?? 0)}%</i></span>
        <span className="cashier-barber-metrics"><span><small>Servicios hoy</small><b>{servicesToday[barber.id] ?? 0}</b></span><span><small>Por liquidar</small><b>Bs {commission.toFixed(2)}</b></span></span>
        {payout && <span className={`cashier-settlement-state ${String(payout.status)}`}>{payout.status === "paid" ? "Pagada hoy" : "Liquidación preparada"} · Bs {Number(payout.total_amount).toFixed(2)}</span>}
        <span className="cashier-barber-link">Ver liquidación <ArrowRight /></span>
      </Link>;
    })}</div>{archivedPayouts.length > 0 && <div className="cashier-archived-payouts">{archivedPayouts.map(payout => <article key={payout.id}><strong>{String((payout.barber_profiles as Row | null)?.display_name ?? payout.barber_name_snapshot ?? "Peluquero eliminado")}</strong><span>Registro histórico · Bs {Number(payout.total_amount).toFixed(2)}</span><small>{payout.status === "paid" ? "Pagada" : payout.status === "canceled" ? "Cancelada" : "Preparada"}</small></article>)}</div>}</> : <div className="cashier-empty-state"><Calculator/><strong>No hay liquidaciones para este cierre</strong><span>Los perfiles y saldos aparecerán cuando haya peluqueros activos o pagos registrados.</span></div>}
  </section>;
}

function SalesHistory({ sales, busy, onReverse, timezone, workDate }: { sales: Row[]; busy: boolean; onReverse: (event: FormEvent<HTMLFormElement>, id: string) => void; timezone: string; workDate: string }) {
  const [period, setPeriod] = useState<"today" | "week" | "month">("today");
  const today = workDate;
  const cutoff = new Date(`${today}T12:00:00Z`); cutoff.setUTCDate(cutoff.getUTCDate() - (period === "week" ? 6 : 29));
  const cutoffKey = cutoff.toISOString().slice(0, 10);
  const latestTodaySaleId = sales
    .filter(sale => sale.paid_at && businessDateKey(new Date(String(sale.paid_at)), timezone) === today)
    .sort((left, right) => {
      const paidAtDifference = Date.parse(String(right.paid_at)) - Date.parse(String(left.paid_at));
      if (paidAtDifference) return paidAtDifference;
      const createdAtDifference = Date.parse(String(right.created_at ?? right.paid_at)) - Date.parse(String(left.created_at ?? left.paid_at));
      return createdAtDifference || String(right.id).localeCompare(String(left.id));
    })[0]?.id;
  const visible = sales.filter(sale => {
    const key = businessDateKey(new Date(String(sale.paid_at)), timezone);
    return period === "today" ? key === today : key >= cutoffKey && key <= today;
  });
  return <section className="admin-panel cashier-history"><div className="dash-list-head cashier-history-head"><div><small>TRAZABILIDAD</small><h2>Ventas registradas</h2></div><div className="cashier-history-tools"><div className="cashier-history-filters" role="group" aria-label="Periodo del historial"><button type="button" className={period === "today" ? "active" : ""} onClick={() => setPeriod("today")}>Hoy</button><button type="button" className={period === "week" ? "active" : ""} onClick={() => setPeriod("week")}>7 días</button><button type="button" className={period === "month" ? "active" : ""} onClick={() => setPeriod("month")}>30 días</button></div><History /></div></div><div className="admin-list">{visible.length ? visible.map(sale => {
    const receipt = Array.isArray(sale.receipts) ? sale.receipts[0] : sale.receipts as { id?: string; number?: number } | null;
    const paymentRows = Array.isArray(sale.payments) ? sale.payments as Row[] : sale.payments ? [sale.payments as Row] : [];
    const paymentSummary = paymentRows.map(payment => `${paymentLabel(String(payment.method ?? ""))} Bs ${Number(payment.amount ?? 0).toFixed(2)}`).join(" + ");
    const refunded = sale.status === "refunded";
    const items = Array.isArray(sale.sale_items) ? sale.sale_items as Row[] : [];
    return <article key={sale.id}><div><strong>{String((sale.profiles as { full_name?: string } | null)?.full_name ?? sale.guest_name ?? "Consumidor final")}</strong><span>{new Intl.DateTimeFormat("es-BO", { dateStyle: "short", timeStyle: "short", timeZone: timezone }).format(new Date(String(sale.paid_at)))} · {paymentSummary} · Bs {Number(sale.paid_total).toFixed(2)} · descuento Bs {Number(sale.discount_total).toFixed(2)}</span><small>{items.map(item => `${String(item.name_snapshot)} × ${String(item.quantity)}${item.barber_name_snapshot ? ` · ${String(item.barber_name_snapshot)}` : ""}`).join(" · ") || "Sin detalle de artículos"}</small>{refunded && <small className="cashier-refunded-label">Venta revertida · {String(sale.reversal_reason ?? "Motivo registrado en auditoría")}</small>}</div><div className="dash-row-actions">{receipt?.id && <CashierReceiptPreviewButton receiptId={receipt.id} receiptNumber={receipt.number ?? ""} label={`Ver comprobante #${String(receipt.number)}`} />}{!refunded && sale.id === latestTodaySaleId && <CashierWorkflowWindow title="Revertir último cobro" description="Solo se puede revertir el cobro más reciente de hoy. La devolución quedará registrada en Caja, puntos, comisiones y auditoría." triggerLabel="Revertir" triggerIcon={<RotateCcw />} cancelPlacement="form" variant="ghost"><form className="admin-form" onSubmit={event => onReverse(event, sale.id)}><label className="wide">Justificación<textarea name="reason" minLength={5} maxLength={500} required placeholder="Explica por qué se devuelve o anula esta venta" /></label><div className="cashier-workflow-form-actions"><CashierWorkflowCancelButton disabled={busy} /><button type="submit" className="button button-dark" disabled={busy}>Confirmar reversión</button></div></form></CashierWorkflowWindow>}</div></article>;
  }) : <p className="admin-help">No hay ventas en el periodo seleccionado.</p>}</div></section>;
}
