"use client";

import { createContext, ReactNode, useCallback, useContext, useEffect, useRef, useState } from "react";
import { X } from "lucide-react";

const CashierWorkflowCancelContext = createContext<(() => void) | null>(null);

export function CashierWorkflowCancelButton({ disabled = false }: { disabled?: boolean }) {
  const cancel = useContext(CashierWorkflowCancelContext);
  if (!cancel) return null;
  return <button type="button" className="cashier-workflow-cancel" onClick={cancel} disabled={disabled}>
    <X aria-hidden="true" /><span>Cancelar</span>
  </button>;
}

type Props = {
  title: string;
  description: string;
  triggerLabel: string;
  triggerIcon?: ReactNode;
  triggerContent?: ReactNode;
  triggerClassName?: string;
  className?: string;
  cancelPlacement?: "header" | "form";
  variant?: "primary" | "secondary" | "ghost";
  size?: "default" | "large" | "compact" | "window";
  children: ReactNode;
};

export function CashierWorkflowWindow({ title, description, triggerLabel, triggerIcon, triggerContent, triggerClassName = "", className = "", cancelPlacement = "header", variant = "secondary", size = "default", children }: Props) {
  const [open, setOpen] = useState(false);
  const [workflowError, setWorkflowError] = useState("");
  const dialogRef = useRef<HTMLDialogElement>(null);
  const cancelWorkflow = useCallback(() => setOpen(false), []);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!open || !dialog) return;
    if (!dialog.open) dialog.showModal();
    dialog.querySelector<HTMLElement>(".cashier-workflow-dialog-title h1")?.focus();
    return () => {
      if (dialog.open) dialog.close();
    };
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const start = () => setWorkflowError("");
    const finish = () => setOpen(false);
    window.addEventListener("cashier:workflow-start", start);
    window.addEventListener("cashier:workflow-complete", finish);
    return () => {
      window.removeEventListener("cashier:workflow-start", start);
      window.removeEventListener("cashier:workflow-complete", finish);
    };
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const reportError = (event: Event) => setWorkflowError(String((event as CustomEvent<string>).detail ?? "No se pudo completar la operación."));
    window.addEventListener("cashier:workflow-error", reportError);
    return () => window.removeEventListener("cashier:workflow-error", reportError);
  }, [open]);

  return <>
    <button type="button" aria-label={triggerLabel} className={`cashier-workflow-launch ${variant} ${triggerClassName}`} onClick={() => { setWorkflowError(""); setOpen(true); }}>
      {triggerContent ?? <>{triggerIcon}<span>{triggerLabel}</span></>}
    </button>
    {open && <dialog ref={dialogRef} className={`cashier-workflow-dialog ${className}`} data-size={size} aria-labelledby="cashier-workflow-title" onCancel={event => { event.preventDefault(); cancelWorkflow(); }} onClick={event => { if (event.target === event.currentTarget) cancelWorkflow(); }}>
      <div className="cashier-workflow-screen">
        <header className={`cashier-workflow-header${cancelPlacement === "form" ? " has-footer-cancel" : ""}`}>
          <div className="cashier-workflow-dialog-title">
            <h1 id="cashier-workflow-title" tabIndex={-1}>{title}</h1>
            <p>{description}</p>
          </div>
          {cancelPlacement === "header" && <button type="button" className="cashier-workflow-cancel" onClick={cancelWorkflow}>
            <X aria-hidden="true" /><span>Cancelar</span>
          </button>}
        </header>
        <main className="cashier-workflow-main">
          {workflowError && <p className="cashier-workflow-error" role="alert">{workflowError}</p>}
          <CashierWorkflowCancelContext.Provider value={cancelWorkflow}>
            <div className="cashier-workflow-content">{children}</div>
          </CashierWorkflowCancelContext.Provider>
        </main>
      </div>
    </dialog>}
  </>;
}
