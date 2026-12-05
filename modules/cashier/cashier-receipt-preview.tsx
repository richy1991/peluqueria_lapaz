"use client";

import { createContext, type ReactNode, useCallback, useContext, useEffect, useId, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Printer, ReceiptText, X } from "lucide-react";

type ReceiptReference = { id: string; number: string };
type ReceiptPreviewContextValue = {
  openReceipt: (receipt: ReceiptReference, trigger: HTMLButtonElement | null) => void;
};

const ReceiptPreviewContext = createContext<ReceiptPreviewContextValue | null>(null);

export function CashierReceiptPreviewProvider({ children }: { children: ReactNode }) {
  const [receipt, setReceipt] = useState<ReceiptReference | null>(null);
  const [theme, setTheme] = useState<"light" | "dark">("light");
  const [portalReady, setPortalReady] = useState(false);
  const [open, setOpen] = useState(false);
  const [loadedReceiptId, setLoadedReceiptId] = useState("");
  const [failedReceiptId, setFailedReceiptId] = useState("");
  const [printError, setPrintError] = useState("");
  const dialogRef = useRef<HTMLDialogElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const iframeRef = useRef<HTMLIFrameElement>(null);
  const returnFocusRef = useRef<HTMLButtonElement | null>(null);
  const wasOpen = useRef(false);
  const titleId = `cashier-receipt-preview-${useId().replace(/:/g, "")}`;

  const openReceipt = useCallback((nextReceipt: ReceiptReference, trigger: HTMLButtonElement | null) => {
    const panelTheme = document.querySelector<HTMLElement>('.panel-theme[data-ui-surface="cashier"]')?.dataset.panelTheme;
    setTheme(panelTheme === "dark" ? "dark" : "light");
    setReceipt(nextReceipt);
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

  function printReceipt() {
    try {
      const preview = iframeRef.current?.contentWindow;
      if (!preview) {
        setPrintError("El comprobante todavía no está listo para imprimir.");
        return;
      }
      setPrintError("");
      preview.focus();
      preview.print();
    } catch {
      setPrintError("No se pudo abrir la impresión. Cierra la vista y vuelve a intentarlo.");
    }
  }

  const contextValue = useMemo(() => ({ openReceipt }), [openReceipt]);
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
          {receipt && <section className="cashier-receipt-preview-window">
            <header className="cashier-receipt-preview-heading">
              <div><h2 id={titleId}>Vista previa del comprobante <span>#{receipt.number}</span></h2><p>Revisa el recibo antes de imprimirlo.</p></div>
              <button ref={closeRef} type="button" className="cashier-receipt-preview-close" aria-label="Cerrar vista previa" onClick={() => setOpen(false)}><X aria-hidden="true" /></button>
            </header>
            <div className="cashier-receipt-preview-frame">
              {loadedReceiptId !== receipt.id && failedReceiptId !== receipt.id && <p className="cashier-receipt-preview-status" role="status">Cargando comprobante…</p>}
              {failedReceiptId === receipt.id && <p className="cashier-receipt-preview-error" role="alert">No se pudo cargar el comprobante. Cierra la vista e inténtalo otra vez.</p>}
              <iframe
                key={receipt.id}
                ref={iframeRef}
                title={`Vista previa del comprobante número ${receipt.number}`}
                src={`/comprobante/${encodeURIComponent(receipt.id)}?embed=1`}
                onLoad={() => { setLoadedReceiptId(receipt.id); setFailedReceiptId(""); }}
                onError={() => setFailedReceiptId(receipt.id)}
              />
            </div>
            <footer className="cashier-receipt-preview-actions">
              {printError && <p role="alert">{printError}</p>}
              <button type="button" className="cancel" onClick={() => setOpen(false)}>Cancelar</button>
              <button type="button" className="print" disabled={loadedReceiptId !== receipt.id} onClick={printReceipt}><Printer aria-hidden="true" /> Imprimir</button>
            </footer>
          </section>}
        </dialog>
      </div>,
      document.body,
    )}
  </ReceiptPreviewContext.Provider>;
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
