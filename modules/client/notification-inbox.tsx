"use client";

import { useEffect, useId, useRef, useState } from "react";
import { Check, CheckCheck, LoaderCircle, Trash2 } from "lucide-react";
import { createClient } from "@/lib/supabase/client";

type NotificationItem = { id: string; title: string; body: string; read_at: string | null; created_at: string };

export function ClientNotificationInbox({ userId, items: initialItems }: { userId: string; items: NotificationItem[] }) {
  const [items, setItems] = useState(initialItems);
  const [busy, setBusy] = useState(false);
  const [busyAction, setBusyAction] = useState("");
  const [message, setMessage] = useState("");
  const [messageIsError, setMessageIsError] = useState(false);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [deleteConfirmation, setDeleteConfirmation] = useState<"all" | "selected" | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const confirmDialogRef = useRef<HTMLDialogElement>(null);
  const confirmTitleId = useId();
  const longPressTriggered = useRef(false);

  useEffect(() => {
    // Keep local actions in sync when the server refreshes the notification list.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setItems(initialItems);
    const availableIds = new Set(initialItems.map(item => item.id));
    setSelectedIds(current => new Set(Array.from(current).filter(id => availableIds.has(id))));
  }, [initialItems]);
  useEffect(() => () => { if (timer.current) clearTimeout(timer.current); }, []);
  useEffect(() => {
    if (!message) return;
    const timeout = window.setTimeout(() => setMessage(""), messageIsError ? 5_000 : 2_000);
    return () => window.clearTimeout(timeout);
  }, [message, messageIsError]);
  useEffect(() => {
    const dialog = confirmDialogRef.current;
    if (!dialog) return;
    if (deleteConfirmation && !dialog.open) dialog.showModal();
    if (!deleteConfirmation && dialog.open) dialog.close();
  }, [deleteConfirmation]);

  function toggleSelection(id: string) {
    setSelectedIds(current => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  function showMessage(nextMessage: string, isError = false) {
    setMessageIsError(isError);
    setMessage(nextMessage);
  }

  async function markRead(id: string) {
    const item = items.find(candidate => candidate.id === id);
    if (!item || item.read_at || busy) return;
    setBusy(true);
    setBusyAction(`read:${id}`);
    setMessage("");
    const readAt = new Date().toISOString();
    try {
      const { error } = await createClient().from("notifications").update({ read_at: readAt }).eq("id", id).eq("user_id", userId);
      if (error) showMessage("No se pudo marcar el aviso como leído.", true);
      else {
        setItems(current => current.map(candidate => candidate.id === id ? { ...candidate, read_at: readAt } : candidate));
        showMessage("Aviso marcado como leído.");
      }
    } catch {
      showMessage("No se pudo marcar el aviso como leído.", true);
    } finally {
      setBusy(false);
      setBusyAction("");
    }
  }

  async function markAllRead() {
    if (busy || !items.some(item => !item.read_at)) return;
    setBusy(true);
    setBusyAction("mark-all");
    setMessage("");
    const readAt = new Date().toISOString();
    try {
      const { error } = await createClient().from("notifications").update({ read_at: readAt }).eq("user_id", userId).is("read_at", null);
      if (error) showMessage("No se pudieron marcar todos los avisos como leídos.", true);
      else {
        setItems(current => current.map(item => ({ ...item, read_at: item.read_at ?? readAt })));
        showMessage("Todos los avisos quedaron marcados como leídos.");
      }
    } catch {
      showMessage("No se pudieron marcar todos los avisos como leídos.", true);
    } finally {
      setBusy(false);
      setBusyAction("");
    }
  }

  async function deleteAll() {
    if (busy || !items.length) return;
    setBusy(true);
    setBusyAction("delete-all");
    setMessage("");
    try {
      const { error } = await createClient().from("notifications").delete().eq("user_id", userId);
      if (error) showMessage("No se pudieron eliminar los avisos.", true);
      else { setItems([]); setSelectedIds(new Set()); setDeleteConfirmation(null); showMessage("Se eliminaron tus notificaciones."); }
    } catch {
      showMessage("No se pudieron eliminar los avisos.", true);
    } finally {
      setBusy(false);
      setBusyAction("");
    }
  }

  async function deleteSelected() {
    const ids = Array.from(selectedIds);
    if (busy || !ids.length) return;
    setBusy(true);
    setBusyAction("delete-selected");
    setMessage("");
    try {
      const { error } = await createClient().from("notifications").delete().eq("user_id", userId).in("id", ids);
      if (error) showMessage("No se pudieron eliminar los avisos seleccionados.", true);
      else {
        setItems(current => current.filter(item => !selectedIds.has(item.id)));
        setSelectedIds(new Set());
        setDeleteConfirmation(null);
        showMessage(`Se eliminaron ${ids.length} avisos.`);
      }
    } catch {
      showMessage("No se pudieron eliminar los avisos seleccionados.", true);
    } finally {
      setBusy(false);
      setBusyAction("");
    }
  }

  async function deleteOne(id: string) {
    if (busy) return;
    setBusy(true);
    setBusyAction(`delete:${id}`);
    setMessage("");
    try {
      const { error } = await createClient().from("notifications").delete().eq("id", id).eq("user_id", userId);
      if (error) showMessage("No se pudo eliminar el aviso.", true);
      else {
        setItems(current => current.filter(item => item.id !== id));
        setSelectedIds(current => { const next = new Set(current); next.delete(id); return next; });
        showMessage("Aviso eliminado.");
      }
    } catch {
      showMessage("No se pudo eliminar el aviso.", true);
    } finally {
      setBusy(false);
      setBusyAction("");
    }
  }

  const deleteConfirmationDialog = <dialog
    ref={confirmDialogRef}
    className="notification-delete-dialog"
    aria-labelledby={confirmTitleId}
    onCancel={event => { event.preventDefault(); if (!busy) setDeleteConfirmation(null); }}
    onClose={() => setDeleteConfirmation(null)}
    onClick={event => { if (event.target === event.currentTarget) setDeleteConfirmation(null); }}
  >
    <h2 id={confirmTitleId}>{deleteConfirmation === "all" ? "Eliminar todos los avisos" : "Eliminar avisos seleccionados"}</h2>
    <p>{deleteConfirmation === "all" ? "Se eliminarán todos los avisos de tu cuenta y no se podrán recuperar." : `Se eliminarán ${selectedIds.size} avisos y no se podrán recuperar.`}</p>
    <div><button type="button" className="notification-delete-cancel" disabled={busy} onClick={() => setDeleteConfirmation(null)}>Volver</button><button type="button" className="notification-delete-confirm" disabled={busy} aria-busy={busy} onClick={() => { if (deleteConfirmation === "all") void deleteAll(); else if (deleteConfirmation === "selected") void deleteSelected(); }}>{busy ? <><LoaderCircle className="dashboard-action-spinner" /> Eliminando…</> : "Eliminar"}</button></div>
  </dialog>;

  if (!items.length) return <div className="client-notification-inbox"><p className="portal-empty">{initialItems.length ? "No tienes avisos." : "No tienes avisos nuevos. Cuando haya novedades, aparecerán aquí."}</p>{message && <small role="status">{message}</small>}{deleteConfirmationDialog}</div>;

  return <div className="client-notification-inbox">
    <div className="client-notification-actions">
      <button type="button" onClick={() => setSelectedIds(selectedIds.size === items.length ? new Set() : new Set(items.map(item => item.id)))} disabled={busy}><Check /> {selectedIds.size === items.length ? "Quitar selección" : "Seleccionar todas"}</button>
      <button type="button" onClick={() => void markAllRead()} disabled={busy} aria-busy={busyAction === "mark-all"}>{busyAction === "mark-all" ? <LoaderCircle className="dashboard-action-spinner" /> : <CheckCheck />} {busyAction === "mark-all" ? "Marcando…" : "Marcar todas"}</button>
      <button type="button" onClick={() => setDeleteConfirmation("selected")} disabled={busy || !selectedIds.size}><Trash2 /> Eliminar seleccionadas{selectedIds.size ? ` (${selectedIds.size})` : ""}</button>
      <button type="button" onClick={() => setDeleteConfirmation("all")} disabled={busy || !items.length}><Trash2 /> Eliminar todas</button>
    </div>
    {items.map(item => <article key={item.id} className={`${!item.read_at ? "is-unread" : ""} ${selectedIds.has(item.id) ? "is-selected" : ""}`}>
      <button type="button" className="client-notification-content" aria-pressed={selectedIds.has(item.id)}
        onPointerDown={() => { longPressTriggered.current = false; timer.current = setTimeout(() => { longPressTriggered.current = true; toggleSelection(item.id); }, 500); }}
        aria-busy={busyAction === `read:${item.id}`}
        onPointerUp={() => { if (timer.current) clearTimeout(timer.current); }}
        onPointerCancel={() => { if (timer.current) clearTimeout(timer.current); }}
        onPointerLeave={() => { if (timer.current) clearTimeout(timer.current); }}
        onContextMenu={event => { event.preventDefault(); toggleSelection(item.id); }}
        onClick={() => { if (longPressTriggered.current) { longPressTriggered.current = false; return; } if (selectedIds.size) toggleSelection(item.id); else void markRead(item.id); }}
        onKeyDown={event => { if (event.key === "Enter" && event.shiftKey) { event.preventDefault(); toggleSelection(item.id); } }}>
        {busyAction === `read:${item.id}` && <LoaderCircle className="dashboard-action-spinner" aria-label="Marcando como leído" />}<strong>{item.title}</strong><span>{item.body}</span><time dateTime={item.created_at}>{new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeZone: "America/La_Paz" }).format(new Date(item.created_at))}</time>
      </button>
      {selectedIds.size > 0 ? <span className="client-notification-selected" aria-label={selectedIds.has(item.id) ? "Seleccionada" : "No seleccionada"}>{selectedIds.has(item.id) ? <Check /> : null}</span> : <div className="client-notification-item-actions">{!item.read_at && <button type="button" className="client-notification-read" disabled={busy} aria-busy={busyAction === `read:${item.id}`} onClick={event => { event.stopPropagation(); void markRead(item.id); }}>{busyAction === `read:${item.id}` ? <LoaderCircle className="dashboard-action-spinner" /> : "Leído"}</button>}<button type="button" className="client-notification-delete" disabled={busy} aria-busy={busyAction === `delete:${item.id}`} aria-label={busyAction === `delete:${item.id}` ? "Eliminando aviso" : "Eliminar aviso"} onClick={event => { event.stopPropagation(); void deleteOne(item.id); }}>{busyAction === `delete:${item.id}` ? <LoaderCircle className="dashboard-action-spinner" /> : <Trash2 />}</button></div>}
    </article>)}
    {message && <small role={messageIsError ? "alert" : "status"}>{message}</small>}
    {deleteConfirmationDialog}
  </div>;
}
