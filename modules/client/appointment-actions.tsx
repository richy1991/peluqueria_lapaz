"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { createClient } from "@/lib/supabase/client";

export function CancelAppointmentButton({ id }: { id: string }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function cancel() {
    if (!window.confirm("¿Confirmas la cancelación de esta cita?")) return;
    setBusy(true); setError("");
    try {
      const { error: actionError } = await createClient().rpc("cancel_own_appointment", { target_appointment_id: id });
      if (actionError) { setError(actionError.message); return; }
      router.refresh();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "No se pudo cancelar la cita.");
    } finally {
      setBusy(false);
    }
  }
  return <div className="inline-action"><button disabled={busy} onClick={cancel}>{busy ? "Cancelando…" : "Cancelar cita"}</button>{error && <small>{error}</small>}</div>;
}

export function ConfirmReassignmentButton({ id }: { id: string }) {
  const router=useRouter(); const [busy,setBusy]=useState(false); const [error,setError]=useState("");
  async function confirm(){setBusy(true);setError("");try{const {error:e}=await createClient().rpc("confirm_reassigned_appointment",{target_appointment_id:id});if(e){setError(e.message);return;}router.refresh();}catch(reason){setError(reason instanceof Error?reason.message:"No se pudo confirmar el nuevo horario.");}finally{setBusy(false);}}
  return <div className="inline-action"><button disabled={busy} onClick={confirm}>{busy?"Confirmando…":"Confirmar nuevo horario"}</button>{error&&<small>{error}</small>}</div>;
}
