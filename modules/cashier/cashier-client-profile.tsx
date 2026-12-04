"use client";

import { useEffect, useState } from "react";
import type { ReactNode } from "react";
import { createClient } from "@/lib/supabase/client";

export type CashierClientProfile = Record<string, unknown> & { id: string };
export type CashierVisit = Record<string, unknown> & { id: string };

export function CashierClientProfileCard({ client, visitHistory, compact = false, showPoints = true, actions, onPointsBalance }: { client: CashierClientProfile | null; visitHistory: CashierVisit[]; compact?: boolean; showPoints?: boolean; actions?: ReactNode; onPointsBalance?: (clientId: string, points: number) => void }) {
  const clientId = client?.id ?? "";
  const [snapshotState, setSnapshotState] = useState<{ clientId: string; snapshot: { points_balance: number } | null }>(() => ({ clientId, snapshot: null }));
  const snapshot = snapshotState.clientId === clientId ? snapshotState.snapshot : null;
  const loading = Boolean(clientId) && snapshotState.clientId !== clientId;
  const recentVisits = visitHistory.filter(item => String(item.client_id ?? "") === clientId && ["completed", "pending_payment"].includes(String(item.status)))
    .sort((a, b) => new Date(String(b.starts_at)).getTime() - new Date(String(a.starts_at)).getTime()).slice(0, 3);

  useEffect(() => {
    if (!clientId) return;
    let active = true;
    const load = async () => {
      try {
        const { data } = await createClient().rpc("cashier_client_loyalty_snapshot", { target_client_id: clientId });
        if (active) {
          const points = Number((data as { points_balance?: number } | null)?.points_balance ?? 0);
          setSnapshotState({ clientId, snapshot: { points_balance: points } });
          onPointsBalance?.(clientId, points);
        }
      } catch {
        if (active) {
          setSnapshotState({ clientId, snapshot: { points_balance: 0 } });
          onPointsBalance?.(clientId, 0);
        }
      }
    };
    void load();
    return () => { active = false; };
  }, [clientId, onPointsBalance]);

  if (!client) return null;
  return <section className="cashier-client-profile" aria-label={`Perfil de ${String(client.full_name ?? "cliente")}`}>
    <div className={`cashier-client-profile-head${compact ? " is-compact" : ""}`}><span className="cashier-client-avatar">{String(client.full_name ?? "C").trim().slice(0, 1).toLocaleUpperCase("es")}</span><span><small>{compact ? "Cliente" : "PERFIL DEL CLIENTE"}</small><strong>{String(client.full_name ?? client.email ?? "Cliente")}</strong><span>{String(client.phone ?? client.email ?? "Sin contacto")}</span></span>{actions}{showPoints && <span className="cashier-client-points"><small>PUNTOS</small><strong aria-live="polite">{loading ? "…" : Number(snapshot?.points_balance ?? 0)}</strong></span>}</div>
    {!compact && <div className="cashier-client-profile-meta"><span><small>CÓDIGO</small><strong>{String(client.referral_code ?? "Aún sin código")}</strong></span><span><small>VISITAS RECIENTES</small><strong>{recentVisits.length || "Sin visitas recientes"}</strong></span></div>}
    {!compact && recentVisits.length > 0 && <ol>{recentVisits.map(item => <li key={item.id}><time>{new Intl.DateTimeFormat("es-BO", { dateStyle: "medium" }).format(new Date(String(item.starts_at)))}</time><span>{String(item.service_name_snapshot ?? "Servicio")}<small>{String(item.barber_name_snapshot ?? "Peluquero")}</small></span></li>)}</ol>}
  </section>;
}
