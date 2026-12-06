"use client";

import { useEffect, useId, useRef } from "react";
import { Check } from "lucide-react";
import { CashierReceiptPreviewButton } from "./cashier-receipt-preview";

export type CashierTransactionNoticeData = {
  title: string;
  message: string;
  receiptId?: string;
  receiptNumber?: string;
  code?: string;
};

export function CashierTransactionNotice({ notice, onClose }: {
  notice: CashierTransactionNoticeData | null;
  onClose: () => void;
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const titleId = `cashier-transaction-notice-${useId().replace(/:/g, "")}`;

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || !notice) return;
    if (!dialog.open) dialog.showModal();
    closeRef.current?.focus();
    return () => { if (dialog.open) dialog.close(); };
  }, [notice]);

  if (!notice) return null;

  return <dialog
    ref={dialogRef}
    className="cashier-transaction-notice-dialog"
    aria-modal="true"
    aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); onClose(); }}
    onClick={event => { if (event.target === event.currentTarget) onClose(); }}
  >
    <section className="cashier-transaction-notice" role="status" aria-live="polite">
      <span className="cashier-transaction-notice-icon"><Check aria-hidden="true" /></span>
      <div className="cashier-transaction-notice-copy">
        <h2 id={titleId}>{notice.title}</h2>
        <p>{notice.message}</p>
        {notice.code && <small>Código: <strong>{notice.code}</strong></small>}
      </div>
      <footer className="cashier-transaction-notice-actions">
        {notice.receiptId && <CashierReceiptPreviewButton receiptId={notice.receiptId} receiptNumber={notice.receiptNumber ?? ""} primary />}
        <button ref={closeRef} type="button" onClick={onClose}>Listo</button>
      </footer>
    </section>
  </dialog>;
}
