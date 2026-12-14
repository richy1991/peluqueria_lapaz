"use client";

import { useId, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { AlertTriangle, LoaderCircle } from "lucide-react";
import { dispatchDashboardError, dispatchDashboardSuccess } from "@/lib/form-feedback";
import { createClient } from "@/lib/supabase/client";

export function CancelAppointmentButton({ id }: { id: string }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [cancelled, setCancelled] = useState(false);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  async function cancel() {
    setBusy(true); setError("");
    try {
      const { error: actionError } = await createClient().rpc("cancel_own_appointment", { target_appointment_id: id });
      if (actionError) throw new Error(actionError.message);
      setCancelled(true);
      dialogRef.current?.close();
      dispatchDashboardSuccess("La cita fue cancelada.");
      router.refresh();
    } catch (reason) {
      const message = reason instanceof Error ? reason.message : "No se pudo cancelar la cita.";
      setCancelled(false);
      setError(message);
    } finally {
      setBusy(false);
    }
  }
  if (cancelled) return <div className="inline-action"><span role="status">Cita cancelada</span></div>;
  return <div className="inline-action">
    <button disabled={busy} aria-busy={busy} onClick={() => { setError(""); dialogRef.current?.showModal(); }}>{busy && <LoaderCircle className="dashboard-action-spinner" />} {busy ? "Cancelando…" : "Cancelar cita"}</button>
    <dialog
      ref={dialogRef}
      className="client-appointment-cancel-dialog"
      aria-labelledby={titleId}
      onClick={event => { if (event.target === event.currentTarget && !busy) event.currentTarget.close(); }}
      onCancel={event => { if (busy) event.preventDefault(); }}
    >
      <article>
        <span className="client-appointment-cancel-icon"><AlertTriangle size={19} aria-hidden="true" /></span>
        <h2 id={titleId}>Cancelar cita</h2>
        <p>¿Seguro que quieres cancelar esta cita? El horario quedará liberado.</p>
        {error && <p className="client-appointment-cancel-error" role="alert">{error}</p>}
        <footer>
          <button type="button" className="client-appointment-cancel-dismiss" disabled={busy} onClick={() => dialogRef.current?.close()}>Volver</button>
          <button type="button" className="client-appointment-cancel-confirm" disabled={busy} aria-busy={busy} onClick={cancel}>
            {busy && <LoaderCircle className="dashboard-action-spinner" aria-hidden="true" />}
            {busy ? "Cancelando…" : "Sí, cancelar"}
          </button>
        </footer>
      </article>
    </dialog>
  </div>;
}

export function ConfirmReassignmentButton({ id }: { id: string }) {
  const router=useRouter(); const [busy,setBusy]=useState(false); const [error,setError]=useState("");
  const [confirmed,setConfirmed]=useState(false);
  async function confirm(){setBusy(true);setError("");try{const {error:e}=await createClient().rpc("confirm_reassigned_appointment",{target_appointment_id:id});if(e)throw new Error(e.message);setConfirmed(true);dispatchDashboardSuccess("Confirmaste el nuevo horario.");router.refresh();}catch(reason){const message=reason instanceof Error?reason.message:"No se pudo confirmar el nuevo horario.";setError(message);dispatchDashboardError(message);}finally{setBusy(false);}}
  if(confirmed)return <div className="inline-action"><span role="status">Horario confirmado</span></div>;
  return <div className="inline-action"><button disabled={busy} aria-busy={busy} onClick={confirm}>{busy&&<LoaderCircle className="dashboard-action-spinner"/>} {busy?"Confirmando…":"Confirmar nuevo horario"}</button>{error&&<small>{error}</small>}</div>;
}
