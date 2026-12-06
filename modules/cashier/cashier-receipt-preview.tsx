"use client";

import { createContext, type ReactNode, useCallback, useContext, useEffect, useId, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Printer, ReceiptText, X } from "lucide-react";
import QRCode from "react-qr-code";
import { Brand } from "@/components/brand";
import { createClient } from "@/lib/supabase/client";

type ReceiptReference = { id: string; number: string };
type ReceiptRow = Record<string, unknown>;
type ReceiptDocumentData = { receipt: ReceiptRow; business: ReceiptRow | null };
export type CashierPrintDocument = { title: string; content: ReactNode; kind: "ledger" | "custom" };
type ReceiptPreviewContextValue = {
  openReceipt: (receipt: ReceiptReference, trigger: HTMLButtonElement | null) => void;
  openDocument: (document: CashierPrintDocument, trigger: HTMLButtonElement | null) => void;
};

const ReceiptPreviewContext = createContext<ReceiptPreviewContextValue | null>(null);

export function CashierReceiptPreviewProvider({ children }: { children: ReactNode }) {
  const [receipt, setReceipt] = useState<ReceiptReference | null>(null);
  const [customDocument, setCustomDocument] = useState<CashierPrintDocument | null>(null);
  const [theme, setTheme] = useState<"light" | "dark">("light");
  const [portalReady, setPortalReady] = useState(false);
  const [open, setOpen] = useState(false);
  const [loadedReceiptId, setLoadedReceiptId] = useState("");
  const [failedReceiptId, setFailedReceiptId] = useState("");
  const [receiptDocument, setReceiptDocument] = useState<ReceiptDocumentData | null>(null);
  const [printError, setPrintError] = useState("");
  const dialogRef = useRef<HTMLDialogElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const receiptCache = useRef(new Map<string, ReceiptDocumentData>());
  const returnFocusRef = useRef<HTMLButtonElement | null>(null);
  const wasOpen = useRef(false);
  const titleId = `cashier-receipt-preview-${useId().replace(/:/g, "")}`;

  const openReceipt = useCallback((nextReceipt: ReceiptReference, trigger: HTMLButtonElement | null) => {
    const panelTheme = document.querySelector<HTMLElement>('.panel-theme[data-ui-surface="cashier"]')?.dataset.panelTheme;
    setTheme(panelTheme === "dark" ? "dark" : "light");
    setCustomDocument(null);
    setReceipt(nextReceipt);
    setPrintError("");
    setFailedReceiptId("");
    returnFocusRef.current = trigger;
    setPortalReady(true);
    setOpen(true);
  }, []);

  const openDocument = useCallback((nextDocument: CashierPrintDocument, trigger: HTMLButtonElement | null) => {
    const panelTheme = document.querySelector<HTMLElement>('.panel-theme[data-ui-surface="cashier"]')?.dataset.panelTheme;
    setTheme(panelTheme === "dark" ? "dark" : "light");
    setReceipt(null);
    setCustomDocument(nextDocument);
    setPrintError("");
    setFailedReceiptId("");
    returnFocusRef.current = trigger;
    setPortalReady(true);
    setOpen(true);
  }, []);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open) {
      if (!dialog.open) dialog.showModal();
      closeRef.current?.focus();
      wasOpen.current = true;
      return () => { if (dialog.open) dialog.close(); };
    }
    if (wasOpen.current) {
      wasOpen.current = false;
      returnFocusRef.current?.focus();
    }
  }, [open, portalReady]);

  useEffect(() => {
    if (!open || !receipt || customDocument) return;
    const cached = receiptCache.current.get(receipt.id);
    if (cached) {
      setReceiptDocument(cached);
      setLoadedReceiptId(receipt.id);
      return;
    }
    let active = true;
    setReceiptDocument(null);
    setLoadedReceiptId("");
    setFailedReceiptId("");
    void (async () => {
      try {
        const supabase = createClient();
        const [receiptResult, businessResult] = await Promise.all([
          supabase.from("receipts").select("id,number,verification_code,issued_at,sales(id,guest_name,guest_phone,claim_code,list_total,discount_total,paid_total,profiles!sales_client_id_fkey(full_name,email),sale_items(id,item_type,name_snapshot,attendee_label,quantity,unit_price_snapshot,discount_amount,barber_name_snapshot,barber_profiles!sale_items_barber_id_fkey(display_name)),payments(method,amount,reference))").eq("id", receipt.id).single(),
          supabase.from("business_settings").select("business_name,address,phone,timezone").eq("id", true).maybeSingle(),
        ]);
        if (receiptResult.error || !receiptResult.data) throw receiptResult.error ?? new Error("No se encontró el comprobante.");
        const data = { receipt: receiptResult.data as unknown as ReceiptRow, business: businessResult.data as ReceiptRow | null };
        receiptCache.current.set(receipt.id, data);
        if (active) {
          setReceiptDocument(data);
          setLoadedReceiptId(receipt.id);
          setFailedReceiptId("");
        }
      } catch {
        if (active) {
          setFailedReceiptId(receipt.id);
          setLoadedReceiptId("");
        }
      }
    })();
    return () => { active = false; };
  }, [open, receipt, customDocument]);

  async function printDocument() {
    try {
      const receiptReady = Boolean(receipt && receiptDocument && loadedReceiptId === receipt.id);
      if (!customDocument && !receiptReady) {
        setPrintError("El comprobante todavía no está listo para imprimir.");
        return;
      }
      if (!dialogRef.current?.querySelector(".cashier-print-document")) {
        setPrintError("El documento todavía no está listo para imprimir.");
        return;
      }
      setPrintError("");
      await document.fonts.ready;
      await new Promise<void>(resolve => requestAnimationFrame(() => requestAnimationFrame(() => resolve())));
      window.print();
    } catch {
      setPrintError("No se pudo abrir la impresión. Cierra la vista y vuelve a intentarlo.");
    }
  }

  const contextValue = useMemo(() => ({ openReceipt, openDocument }), [openDocument, openReceipt]);
  return <ReceiptPreviewContext.Provider value={contextValue}>
    {children}
    {portalReady && createPortal(
      <div className="cashier-receipt-preview-layer" data-ui-surface="cashier" data-panel-theme={theme}>
        <dialog
          ref={dialogRef}
          className="cashier-receipt-preview-dialog"
          aria-modal="true"
          aria-labelledby={titleId}
          onCancel={event => { event.preventDefault(); setOpen(false); }}
          onClick={event => { if (event.target === event.currentTarget) setOpen(false); }}
        >
          {(receipt || customDocument) && <section className="cashier-receipt-preview-window">
            <header className="cashier-receipt-preview-heading">
              <div><h2 id={titleId}>{customDocument ? customDocument.title : <>Vista previa del comprobante <span>#{receipt?.number}</span></>}</h2><p>Revisa el documento antes de imprimirlo.</p></div>
              <button ref={closeRef} type="button" className="cashier-receipt-preview-close" aria-label="Cerrar vista previa" onClick={() => setOpen(false)}><X aria-hidden="true" /></button>
            </header>
            <div className={`cashier-receipt-preview-frame${customDocument ? ` is-${customDocument.kind}` : " is-receipt"}`}>
              {customDocument ? customDocument.content : receipt && <>
                {loadedReceiptId !== receipt.id && failedReceiptId !== receipt.id && <p className="cashier-receipt-preview-status" role="status">Cargando comprobante…</p>}
                {failedReceiptId === receipt.id && <p className="cashier-receipt-preview-error" role="alert">No se pudo cargar el comprobante. Cierra la vista e inténtalo otra vez.</p>}
                {loadedReceiptId === receipt.id && receiptDocument && <CashierReceiptDocument {...receiptDocument} />}
              </>}
            </div>
            <footer className="cashier-receipt-preview-actions">
              {printError && <p role="alert">{printError}</p>}
              <button type="button" className="cancel" onClick={() => setOpen(false)}>Cancelar</button>
              <button type="button" className="print" disabled={!customDocument && (!receipt || loadedReceiptId !== receipt.id)} onClick={printDocument}><Printer aria-hidden="true" /> Imprimir</button>
            </footer>
          </section>}
        </dialog>
      </div>,
      document.body,
    )}
  </ReceiptPreviewContext.Provider>;
}

export function useCashierPrintPreview() {
  const context = useContext(ReceiptPreviewContext);
  if (!context) throw new Error("La vista previa debe estar dentro de CashierReceiptPreviewProvider.");
  return context;
}

function CashierReceiptDocument({ receipt, business }: ReceiptDocumentData) {
  const saleValue = receipt.sales as ReceiptRow | ReceiptRow[] | null;
  const sale = Array.isArray(saleValue) ? saleValue[0] ?? {} : saleValue ?? {};
  const client = sale.profiles as ReceiptRow | null;
  const items = (Array.isArray(sale.sale_items) ? sale.sale_items : []) as ReceiptRow[];
  const paymentsValue = sale.payments as ReceiptRow | ReceiptRow[] | null;
  const payments = Array.isArray(paymentsValue) ? paymentsValue : paymentsValue ? [paymentsValue] : [];
  const productOnly = items.length > 0 && items.every(item => item.item_type === "product");
  const productUnits = items.filter(item => item.item_type === "product").reduce((sum, item) => sum + Number(item.quantity ?? 0), 0);
  const timezone = String(business?.timezone ?? "America/La_Paz");
  const origin = process.env.NEXT_PUBLIC_SITE_URL ?? "https://peluqueria-lapaz.vercel.app";
  const claimCode = String(sale.claim_code ?? "");
  const verificationUrl = claimCode ? `${origin}/vincular/${claimCode}` : `${origin}/comprobante/${String(receipt.id)}`;
  const methodLabel: Record<string, string> = { cash: "Efectivo", qr: "QR", transfer: "Transferencia", card: "Tarjeta", other: "Otro" };
  return <article className="cashier-print-document cashier-receipt-document" data-print-document="receipt">
    <header className="cashier-receipt-document-brand"><Brand linked={false} /><small>Comprobante interno · N.º {String(receipt.number).padStart(6, "0")}</small></header>
    <div className="cashier-receipt-document-meta"><span>{new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeStyle: "short", timeZone: timezone }).format(new Date(String(receipt.issued_at)))}</span><span>{String(business?.address ?? "")}</span><span>{String(business?.phone ?? "")}</span></div>
    <section className="cashier-receipt-document-client"><small>CLIENTE</small><strong>{String(client?.full_name ?? client?.email ?? sale.guest_name ?? "Consumidor final")}</strong>{Boolean(sale.guest_phone) && <span>{String(sale.guest_phone)}</span>}</section>
    <div className="cashier-receipt-document-items">{items.map(item => {
      const quantity = Number(item.quantity ?? 0);
      const unitPrice = Number(item.unit_price_snapshot ?? 0);
      const discount = Number(item.discount_amount ?? 0);
      const barber = (item.barber_profiles as ReceiptRow | null)?.display_name ?? item.barber_name_snapshot;
      return <div key={String(item.id)}><span><strong>{String(item.name_snapshot ?? "Artículo")}</strong><small>{Boolean(item.attendee_label) && `${String(item.attendee_label)} · `}{quantity} × Bs {unitPrice.toFixed(2)}{barber ? ` · ${String(barber)}` : ""}{discount > 0 ? ` · desc. Bs ${discount.toFixed(2)}` : ""}</small></span><b>Bs {(quantity * unitPrice - discount).toFixed(2)}</b></div>;
    })}</div>
    <dl className="cashier-receipt-document-totals"><div><dt>Subtotal</dt><dd>Bs {Number(sale.list_total ?? 0).toFixed(2)}</dd></div><div><dt>Descuento</dt><dd>− Bs {Number(sale.discount_total ?? 0).toFixed(2)}</dd></div><div className="total"><dt>TOTAL PAGADO</dt><dd>Bs {Number(sale.paid_total ?? 0).toFixed(2)}</dd></div><div><dt>Pago</dt><dd>{payments.map(payment => `${methodLabel[String(payment.method)] ?? String(payment.method)} Bs ${Number(payment.amount ?? 0).toFixed(2)}`).join(" + ")}</dd></div></dl>
    {productUnits > 0 && <p className="cashier-receipt-document-note">Productos: {productUnits} · Puntos: {productUnits * 5}</p>}
    {claimCode && <p className="cashier-receipt-document-note">Código para vincular tus puntos: <strong>{claimCode}</strong></p>}
    <div className="cashier-receipt-document-verification">{!productOnly && <QRCode value={verificationUrl} size={74} />}<span><small>VERIFICACIÓN</small><strong>{String(receipt.verification_code)}</strong><small>Comprobante interno de LEGEND CLUB Barber-Shop.</small></span></div>
    <footer>Comprobante interno · No válido como crédito fiscal</footer>
  </article>;
}

export function CashierReceiptPreviewButton({ receiptId, receiptNumber, label, primary = false }: {
  receiptId: string;
  receiptNumber: string | number;
  label?: string;
  primary?: boolean;
}) {
  const context = useContext(ReceiptPreviewContext);
  const buttonRef = useRef<HTMLButtonElement>(null);
  if (!context) throw new Error("El visor de comprobantes debe estar dentro de CashierReceiptPreviewProvider.");
  const number = String(receiptNumber);
  return <button
    ref={buttonRef}
    type="button"
    className={`cashier-receipt-preview-trigger${primary ? " is-primary" : ""}`}
    aria-haspopup="dialog"
    onClick={() => context.openReceipt({ id: receiptId, number }, buttonRef.current)}
  ><ReceiptText aria-hidden="true" /><span>{label ?? `Ver comprobante #${number}`}</span></button>;
}
