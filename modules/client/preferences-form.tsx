"use client";

import { FormEvent, useEffect, useState } from "react";
import { LoaderCircle } from "lucide-react";
import { createClient } from "@/lib/supabase/client";

type Preferences = {
  appointment_notifications?: boolean;
  promotion_notifications?: boolean;
  chat_notifications?: boolean;
  system_notifications?: boolean;
  muted_all?: boolean;
};

// La política RLS exige que el user_id del upsert sea el de la sesión actual.
// react-doctor-disable-next-line react-doctor/supabase-client-owned-authz-field
export function PreferencesForm({ userId, current }: { userId: string; current: Preferences | null }) {
  const [message, setMessage] = useState("");
  const [messageIsError, setMessageIsError] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!message) return;
    const timer = window.setTimeout(() => setMessage(""), messageIsError ? 5_000 : 2_000);
    return () => window.clearTimeout(timer);
  }, [message, messageIsError]);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setMessage("");
    try {
      const { error } = await createClient().from("notification_preferences").upsert({
        user_id: userId,
        appointment_notifications: form.get("appointment") === "on",
        promotion_notifications: form.get("promotion") === "on",
        chat_notifications: form.get("chat") === "on",
        system_notifications: true,
        muted_all: form.get("muted") === "on",
        updated_at: new Date().toISOString(),
      });
      setMessageIsError(Boolean(error));
      setMessage(error?.message ?? "Preferencias guardadas.");
    } catch (reason) {
      setMessageIsError(true);
      setMessage(reason instanceof Error ? reason.message : "No se pudieron guardar las preferencias.");
    } finally {
      setBusy(false);
    }
  }

  return <form className="preferences-form" onSubmit={save}>
    <label><input name="appointment" type="checkbox" defaultChecked={current?.appointment_notifications ?? true} disabled={busy} /> Avisos de citas</label>
    <label><input name="promotion" type="checkbox" defaultChecked={current?.promotion_notifications ?? true} disabled={busy} /> Promociones y puntos</label>
    <label><input name="chat" type="checkbox" defaultChecked={current?.chat_notifications ?? true} disabled={busy} /> Mensajes internos</label>
    <label><input name="muted" type="checkbox" defaultChecked={current?.muted_all ?? false} disabled={busy} /> Silenciar avisos secundarios</label>
    <button type="submit" disabled={busy} aria-busy={busy}>{busy && <LoaderCircle className="dashboard-action-spinner" />} {busy ? "Guardando…" : "Guardar preferencias"}</button>
    {message && <small role={messageIsError ? "alert" : "status"}>{message}</small>}
  </form>;
}
