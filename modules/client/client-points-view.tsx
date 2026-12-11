"use client";

import { useRouter } from "next/navigation";
import { Gift, History, ReceiptText, RefreshCw, Star } from "lucide-react";
import { ClaimVisitForm } from "./loyalty-actions";
import { ReferralCode } from "./referral-code";

type Balance = {
  barber_id: string;
  balance: number;
  barber_profiles: unknown;
};

type Movement = {
  id: string;
  points: number;
  reason: string;
  created_at: string;
  barber_id_snapshot: string | null;
  barber_profiles: unknown;
};

function barberName(relation: unknown) {
  const barber = relation as { display_name?: string } | { display_name?: string }[] | null;
  return (Array.isArray(barber) ? barber[0] : barber)?.display_name;
}

export function ClientPointsView({ balances, movements, referralCode, timezone, balancesUnavailable, movementsUnavailable }: {
  balances: Balance[];
  movements: Movement[];
  referralCode?: string | null;
  timezone: string;
  balancesUnavailable: boolean;
  movementsUnavailable: boolean;
}) {
  const router = useRouter();
  const formatDate = new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeZone: timezone });
  return <>
    <div className="client-points-toolbar">
      <button type="button" onClick={() => router.refresh()} aria-label="Actualizar puntos"><RefreshCw size={19} aria-hidden="true" /></button>
    </div>
    <div className="client-points-layout">
    <section className="client-points-card client-points-balances" aria-labelledby="points-balances">
      <h2 id="points-balances"><Star size={20} aria-hidden="true" /> Puntos por peluquero</h2>
      {balancesUnavailable ? <p className="client-points-empty" role="alert">No pudimos cargar tus saldos.</p>
        : balances.length ? <ul className="client-points-balances-list">
          {balances.map((account) => (
            <li key={account.barber_id}>
              <h3>{barberName(account.barber_profiles) ?? "Peluquero"}</h3>
              <p><strong>{account.balance}</strong> disponibles</p>
            </li>
          ))}
        </ul>
        : <p className="client-points-empty">Aún no tienes puntos.</p>}
    </section>

    <div className="client-points-actions">
      <section className="client-points-card" aria-labelledby="points-referral">
        <h2 id="points-referral"><Gift size={20} aria-hidden="true" /> Recomendar</h2>
        {referralCode
          ? <><p>Comparte tu código para la primera visita de la persona que recomiendas.</p><ReferralCode code={referralCode} /></>
          : <p>Tu código de recomendación aún no está disponible.</p>}
      </section>
      <section className="client-points-card" aria-labelledby="points-claim">
        <h2 id="points-claim"><ReceiptText size={20} aria-hidden="true" /> Agregar una visita</h2>
        <ClaimVisitForm />
      </section>
    </div>

    <section className="client-points-card client-points-history" aria-labelledby="points-history">
      <h2 id="points-history"><History size={20} aria-hidden="true" /> Historial de puntos</h2>
      {movementsUnavailable ? <p className="client-points-empty" role="alert">No pudimos cargar tus movimientos.</p>
        : movements.length ? <ul className="client-points-movements">
          {movements.map((item) => (
            <li key={item.id}>
              <div>
                <strong>{item.reason}</strong>
                <span>{barberName(item.barber_profiles) ?? (item.barber_id_snapshot ? "Barbero eliminado" : "Barbero")} · <time dateTime={item.created_at}>{formatDate.format(new Date(item.created_at))}</time></span>
              </div>
              <b data-points={item.points > 0 ? "added" : item.points < 0 ? "removed" : "unchanged"}>{item.points > 0 ? "+" : ""}{item.points}</b>
            </li>
          ))}
        </ul>
        : <p className="client-points-empty">Aún no tienes movimientos.</p>}
    </section>
    </div>
  </>;
}
