"use client";

import { useId, useRef } from "react";
import { CalendarDays, Clock3, ReceiptText, UserRound, X } from "lucide-react";

export function PendingPaymentAppointmentDialog({
  id,
  startsAt,
  serviceName,
  barberName,
  price,
  timezone,
}: {
  id: string;
  startsAt: string;
  serviceName: string;
  barberName: string;
  price: number | string;
  timezone: string;
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const dialogId = useId();
  const titleId = useId();
  const date = new Date(startsAt);
  const dayLabel = new Intl.DateTimeFormat("es-BO", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: timezone,
  }).format(date);
  const timeLabel = new Intl.DateTimeFormat("es-BO", {
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
    timeZone: timezone,
  }).format(date);

  return <>
    <button
      className="client-account-detail-trigger"
      type="button"
      aria-haspopup="dialog"
      aria-controls={dialogId}
      onClick={() => dialogRef.current?.showModal()}
    >
      <ReceiptText size={16} aria-hidden="true" />
      Ver detalle
    </button>
    <dialog
      ref={dialogRef}
      id={dialogId}
      className="client-pending-payment-dialog"
      aria-labelledby={titleId}
      onClick={event => {
        if (event.target === event.currentTarget) event.currentTarget.close();
      }}
    >
      <article className="client-pending-payment-dialog-card">
        <header>
          <div>
            <p>DETALLE DE TU CITA</p>
            <h2 id={titleId}>Cita pendiente de pago</h2>
          </div>
          <button type="button" className="client-pending-payment-dialog-close" onClick={() => dialogRef.current?.close()} aria-label="Cerrar detalle">
            <X size={19} aria-hidden="true" />
          </button>
        </header>
        <span className="client-pending-payment-dialog-status">Pendiente de pago</span>
        <dl>
          <div>
            <dt>Servicio</dt>
            <dd>{serviceName}</dd>
          </div>
          <div>
            <dt><CalendarDays size={15} aria-hidden="true" /> Fecha</dt>
            <dd>{dayLabel}</dd>
          </div>
          <div>
            <dt><Clock3 size={15} aria-hidden="true" /> Hora</dt>
            <dd>{timeLabel}</dd>
          </div>
          <div>
            <dt><UserRound size={15} aria-hidden="true" /> Barbero</dt>
            <dd>{barberName}</dd>
          </div>
          <div>
            <dt>Folio</dt>
            <dd>{id.slice(0, 8).toUpperCase()}</dd>
          </div>
        </dl>
        <footer>
          <span>Total</span>
          <strong>Bs {Number(price).toFixed(2)}</strong>
        </footer>
      </article>
    </dialog>
  </>;
}
