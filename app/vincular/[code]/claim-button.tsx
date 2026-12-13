"use client";

import { useEffect, useState } from "react";
import { LoaderCircle } from "lucide-react";
import { useRouter } from "next/navigation";
import { dispatchDashboardError, dispatchDashboardSuccess } from "@/lib/form-feedback";
import { createClient } from "@/lib/supabase/client";

export function ClaimButton({ code }: { code: string }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!error) return;
    const timer = window.setTimeout(() => setError(""), 5_000);
    return () => window.clearTimeout(timer);
  }, [error]);

  async function claim() {
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const { data, error: claimError } = await createClient().rpc("claim_guest_sale", { provided_code: code });
      if (claimError || !data) {
        const message = "Código inválido, utilizado o límite temporal alcanzado.";
        setError(message);
        dispatchDashboardError(message);
        return;
      }
      dispatchDashboardSuccess("Visita vinculada a tu cuenta.");
      router.replace("/mi-cuenta");
      router.refresh();
    } catch (reason) {
      const message = reason instanceof Error ? reason.message : "No se pudo vincular la compra.";
      setError(message);
      dispatchDashboardError(message);
    } finally {
      setBusy(false);
    }
  }

  return <>
    <button className="button button-dark" disabled={busy} aria-busy={busy} onClick={claim}>
      {busy && <LoaderCircle className="dashboard-action-spinner" />} {busy ? "Vinculando…" : "Vincular a mi cuenta"}
    </button>
    {error && <p className="portal-error" role="alert">{error}</p>}
  </>;
}
