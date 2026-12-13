"use client";

import { FormEvent, useEffect, useId, useRef, useState } from "react";
import { Check, CreditCard, LoaderCircle, PackageCheck, Play, Plus, UserX, X } from "lucide-react";
import { useRouter } from "next/navigation";
import { DashboardModal } from "@/components/dashboard-modal";
import { dispatchDashboardError, dispatchDashboardSuccess, reportFormError } from "@/lib/form-feedback";
import { createClient } from "@/lib/supabase/client";

type Option = { id: string; name: string; price?: number; stock?: number };

function ProductRecommendationPicker({ products }: { products: Option[] }) {
  const [open, setOpen] = useState(false);
  const [productId, setProductId] = useState("");
  const [quantity, setQuantity] = useState(1);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const selectedProduct = products.find(product => product.id === productId);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    if (!open && dialog.open) dialog.close();
  }, [open]);

  function selectProduct(product: Option) {
    setProductId(product.id);
    setQuantity(current => Math.min(Math.max(current, 1), Math.min(Math.max(product.stock ?? 1, 1), 20)));
  }

  return <div className="barber-product-recommendation">
    <input type="hidden" name="product_id" value={productId} />
    <input type="hidden" name="quantity" value={quantity} />
    <div className="barber-product-recommendation-summary">
      <span><PackageCheck aria-hidden="true" /><span><small>Producto recomendado</small><strong>{selectedProduct ? `${selectedProduct.name} · ${quantity} ud.` : "Sin producto recomendado"}</strong></span></span>
      <button type="button" className="barber-recommend-product-button" disabled={!products.length} onClick={() => setOpen(true)}>
        <Plus aria-hidden="true" /> {selectedProduct ? "Cambiar" : "Recomendar producto"}
      </button>
    </div>
    <dialog
      ref={dialogRef}
      className="barber-product-picker-dialog"
      aria-labelledby={titleId}
      onCancel={event => { event.preventDefault(); setOpen(false); }}
      onClose={() => setOpen(false)}
      onClick={event => { if (event.target === event.currentTarget) setOpen(false); }}
    >
      <header><div><small>PARA LA CAJA</small><h3 id={titleId}>Recomendar producto</h3></div><button type="button" aria-label="Cerrar" onClick={() => setOpen(false)}><X /></button></header>
      <p>Caja verá esta recomendación junto con el servicio.</p>
      <div className="barber-product-picker-list" role="listbox" aria-label="Productos disponibles">
        {products.map(product => <button
          type="button"
          role="option"
          aria-selected={product.id === productId}
          className={product.id === productId ? "is-selected" : ""}
          key={product.id}
          onClick={() => selectProduct(product)}
        >
          <span><strong>{product.name}</strong><small>Bs {Number(product.price ?? 0).toFixed(2)} · {product.stock ?? 0} disponibles</small></span>
          {product.id === productId && <Check aria-hidden="true" />}
        </button>)}
      </div>
      {selectedProduct && <div className="barber-product-picker-quantity"><strong>Cantidad</strong><div>
        <button type="button" aria-label="Disminuir cantidad" disabled={quantity <= 1} onClick={() => setQuantity(value => Math.max(value - 1, 1))}>−</button>
        <span>{quantity}</span>
        <button type="button" aria-label="Aumentar cantidad" disabled={quantity >= Math.min(selectedProduct.stock ?? 1, 20)} onClick={() => setQuantity(value => Math.min(value + 1, selectedProduct.stock ?? 1, 20))}>+</button>
      </div></div>}
      <footer>
        <button type="button" className="barber-picker-clear" onClick={() => { setProductId(""); setQuantity(1); setOpen(false); }}>Sin producto</button>
        <button type="button" className="barber-picker-confirm" disabled={!selectedProduct} onClick={() => setOpen(false)}>Confirmar recomendación</button>
      </footer>
    </dialog>
  </div>;
}

export function AppointmentStatusActions({ id, status, defaultServiceId, services, products }: {
  id: string;
  status: string;
  defaultServiceId: string;
  services: Option[];
  products: Option[];
}) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [extraChargeEnabled, setExtraChargeEnabled] = useState(false);
  const [visibleStatus, setVisibleStatus] = useState(status);

  async function update(nextStatus: string) {
    setBusy(true); setError("");
    try {
      const { error: actionError } = await createClient().rpc("update_assigned_appointment", { target_appointment_id: id, next_status: nextStatus, note: null });
      if (actionError) throw new Error(actionError.message);
      setVisibleStatus(nextStatus);
      dispatchDashboardSuccess(nextStatus === "in_progress" ? "Atención iniciada." : "Estado actualizado.");
      router.refresh();
    } catch (reason) {
      const message = reason instanceof Error ? reason.message : "No se pudo actualizar la atención.";
      setError(message); dispatchDashboardError(message);
    } finally {
      setBusy(false);
    }
  }

  async function sendToCashier(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    setBusy(true); setError("");
    try {
      const chargeEnabled = data.get("extra_charge_enabled") === "on";
      const { error: actionError } = await createClient().rpc("send_appointment_to_cashier_v2", {
        target_appointment_id: id,
        actual_service: String(data.get("actual_service") ?? "") || null,
        suggested_product: String(data.get("product_id") ?? "") || null,
        suggested_quantity: Number(data.get("quantity") ?? 1),
        checkout_note: String(data.get("notes") ?? "") || null,
        charge_amount: chargeEnabled ? Number(data.get("charge_amount")) : null,
        charge_description: chargeEnabled ? String(data.get("charge_description") ?? "").trim() : null,
      });
      if (actionError) {
        const message = reportFormError(form, actionError);
        setError(message); dispatchDashboardError(message); return;
      }
      setVisibleStatus("pending_payment");
      dispatchDashboardSuccess("Atención enviada a la cola de cobro.");
      router.refresh();
    } catch (reason) {
      const message = reportFormError(form, reason);
      setError(message); dispatchDashboardError(message);
    } finally {
      setBusy(false);
    }
  }

  if (visibleStatus === "pending_payment") return <span className="dash-status-pill online"><i /> En caja</span>;
  return <div className="status-actions">
    {visibleStatus === "confirmed" && <button type="button" disabled={busy} aria-busy={busy} onClick={() => update("in_progress")}>{busy ? <LoaderCircle className="dashboard-action-spinner" /> : <Play />} {busy ? "Iniciando…" : "Iniciar"}</button>}
    {visibleStatus === "in_progress" && <DashboardModal title="Terminar servicio" description="Revisa la atención y envíala a caja para cobrar." triggerLabel="Terminar servicio" triggerIcon={<CreditCard />} size="large">
      <form className="admin-form" onSubmit={sendToCashier}>
        <label>Servicio realizado<select name="actual_service" defaultValue={defaultServiceId} required>{services.map(service => <option key={service.id} value={service.id}>{service.name} · Bs {service.price}</option>)}</select></label>
        <label className="wide appointment-extra-charge-toggle"><input type="checkbox" name="extra_charge_enabled" checked={extraChargeEnabled} onChange={event => setExtraChargeEnabled(event.target.checked)} /><span><strong>Cargo extra</strong><small>Caja lo dividirá: 50% peluquero y 50% barbería.</small></span></label>
        {extraChargeEnabled && <>
          <label>Monto del cargo (Bs)<input type="number" name="charge_amount" min="0.01" max="10000" step="0.01" placeholder="0.00" required /></label>
          <label>Detalle del cargo<input type="text" name="charge_description" minLength={3} maxLength={160} placeholder="Trabajo adicional realizado" required /></label>
        </>}
        <div className="wide"><ProductRecommendationPicker products={products} /></div>
        <label className="wide">Nota para caja<textarea name="notes" rows={3} placeholder="Detalle del cambio, aplicación o producto adicional" /></label>
        <button type="submit" className="button button-dark wide" disabled={busy} aria-busy={busy}>{busy ? <LoaderCircle className="dashboard-action-spinner" /> : <CreditCard />} {busy ? "Enviando a caja…" : "Confirmar y enviar a cobro"}</button>
      </form>
    </DashboardModal>}
    {visibleStatus === "in_progress" && <DashboardModal title="Marcar inasistencia" description="Confirma que el cliente no llegó a su cita." triggerLabel="No asistió" triggerIcon={<UserX />} variant="secondary">
      <div className="appointment-no-show-confirmation"><p>Esta acción se guardará en el historial del cliente.</p><button type="button" className="button button-dark" disabled={busy} aria-busy={busy} onClick={() => void update("no_show")}>{busy && <LoaderCircle className="dashboard-action-spinner" />} {busy ? "Guardando…" : "Confirmar inasistencia"}</button></div>
    </DashboardModal>}
    {error && <small>{error}</small>}
  </div>;
}
