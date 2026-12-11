"use client";

import { useEffect, useId, useRef, useState } from "react";
import { Check, CheckCheck, Trash2 } from "lucide-react";
import { createClient } from "@/lib/supabase/client";

type NotificationItem = { id: string; title: string; body: string; read_at: string | null; created_at: string };

export function ClientNotificationInbox({ userId, items: initialItems }: { userId: string; items: NotificationItem[] }) {
  const [items, setItems] = useState(initialItems);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [deleteConfirmation, setDeleteConfirmation] = useState<"all" | "selected" | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const confirmDialogRef = useRef<HTMLDialogElement>(null);
  const confirmTitleId = useId();
  const longPressTriggered = useRef(false);

  useEffect(() => {
    setItems(initialItems);
    const availableIds = new Set(initialItems.map(item => item.id));
    setSelectedIds(current => new Set(Array.from(current).filter(id => availableIds.has(id))));
  }, [initialItems]);
  useEffect(() => () => { if (timer.current) clearTimeout(timer.current); }, []);
  useEffect(() => {
    if (!message) return;
    const timeout = window.setTimeout(() => setMessage(""), 5_000);
    return () => window.clearTimeout(timeout);
  }, [message]);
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

  async function markRead(id: string) {
    const item = items.find(candidate => candidate.id === id);
    if (!item || item.read_at || busy) return;
    setBusy(true);
    const readAt = new Date().toISOString();
    try {
      const { error } = await createClient().from("notifications").update({ read_at: readAt }).eq("id", id).eq("user_id", userId);
      if (error) setMessage("No se pudo marcar el aviso como leído.");
      else {
        setItems(current => current.map(candidate => candidate.id === id ? { ...candidate, read_at: readAt } : candidate));
        setMessage("Aviso marcado como leído.");
      }
    } catch {
      setMessage("No se pudo marcar el aviso como leído.");
    } finally {
      setBusy(false);
    }
  }

  async function markAllRead() {
    if (busy || !items.some(item => !item.read_at)) return;
    setBusy(true);
    const readAt = new Date().toISOString();
    try {
      const { error } = await createClient().from("notifications").update({ read_at: readAt }).eq("user_id", userId).is("read_at", null);
      if (error) setMessage("No se pudieron marcar todos los avisos como leídos.");
      else {
        setItems(current => current.map(item => ({ ...item, read_at: item.read_at ?? readAt })));
        setMessage("Todos los avisos quedaron marcados como leídos.");
      }
    } catch {
      setMessage("No se pudieron marcar todos los avisos como leídos.");
    } finally {
      setBusy(false);
    }
  }

  async function deleteAll() {
    if (busy || !items.length) return;
    setBusy(true);
    try {
      const { error } = await createClient().from("notifications").delete().eq("user_id", userId);
      if (error) setMessage("No se pudieron eliminar los avisos.");
      else { setItems([]); setSelectedIds(new Set()); setMessage("Se eliminaron tus notificaciones."); }
    } catch {
      setMessage("No se pudieron eliminar los avisos.");
    } finally {
      setBusy(false);
    }
  }

  async function deleteSelected() {
    const ids = Array.from(selectedIds);
    if (busy || !ids.length) return;
    setBusy(true);
    try {
      const { error } = await createClient().from("notifications").delete().eq("user_id", userId).in("id", ids);
      if (error) setMessage("No se pudieron eliminar los avisos seleccionados.");
      else {
        setItems(current => current.filter(item => !selectedIds.has(item.id)));
        setSelectedIds(new Set());
        setMessage(`Se eliminaron ${ids.length} avisos.`);
      }
    } catch {
      setMessage("No se pudieron eliminar los avisos seleccionados.");
    } finally {
      setBusy(false);
    }
  }

  async function deleteOne(id: string) {
    if (busy) return;
    setBusy(true);
    try {
      const { error } = await createClient().from("notifications").delete().eq("id", id).eq("user_id", userId);
      if (error) setMessage("No se pudo eliminar el aviso.");
      else {
        setItems(current => current.filter(item => item.id !== id));
        setSelectedIds(current => { const next = new Set(current); next.delete(id); return next; });
        setMessage("Aviso eliminado.");
      }
    } catch {
      setMessage("No se pudo eliminar el aviso.");
    } finally {
      setBusy(false);
    }
  }

  const deleteConfirmationDialog = <dialog
    ref={confirmDialogRef}
    className="notification-delete-dialog"
    aria-labelledby={confirmTitleId}
    onCancel={event => { event.preventDefault(); setDeleteConfirmation(null); }}
    onClose={() => setDeleteConfirmation(null)}
    onClick={event => { if (event.target === event.currentTarget) setDeleteConfirmation(null); }}
  >
    <h2 id={confirmTitleId}>{deleteConfirmation === "all" ? "Eliminar todos los avisos" : "Eliminar avisos seleccionados"}</h2>
    <p>{deleteConfirmation === "all" ? "Se eliminarán todos los avisos de tu cuenta y no se podrán recuperar." : `Se eliminarán ${selectedIds.size} avisos y no se podrán recuperar.`}</p>
    <div><button type="button" className="notification-delete-cancel" onClick={() => setDeleteConfirmation(null)}>Volver</button><button type="button" className="notification-delete-confirm" disabled={busy} onClick={() => { const target = deleteConfirmation; setDeleteConfirmation(null); if (target === "all") void deleteAll(); else if (target === "selected") void deleteSelected(); }}>Eliminar</button></div>
  </dialog>;

  if (!items.length) return <div className="client-notification-inbox"><p className="portal-empty">{initialItems.length ? "No tienes avisos." : "No tienes avisos nuevos. Cuando haya novedades, aparecerán aquí."}</p>{message && <small role="status">{message}</small>}{deleteConfirmationDialog}</div>;

  return <div className="client-notification-inbox">
    <div className="client-notification-actions">
      <button type="button" onClick={() => setSelectedIds(selectedIds.size === items.length ? new Set() : new Set(items.map(item => item.id)))} disabled={busy}><Check /> {selectedIds.size === items.length ? "Quitar selección" : "Seleccionar todas"}</button>
      <button type="button" onClick={() => void markAllRead()} disabled={busy}><CheckCheck /> Marcar todas</button>
      <button type="button" onClick={() => setDeleteConfirmation("selected")} disabled={busy || !selectedIds.size}><Trash2 /> Eliminar seleccionadas{selectedIds.size ? ` (${selectedIds.size})` : ""}</button>
      <button type="button" onClick={() => setDeleteConfirmation("all")} disabled={busy || !items.length}><Trash2 /> Eliminar todas</button>
    </div>
    {items.map(item => <article key={item.id} className={`${!item.read_at ? "is-unread" : ""} ${selectedIds.has(item.id) ? "is-selected" : ""}`}>
      <button type="button" className="client-notification-content" aria-pressed={selectedIds.has(item.id)}
        onPointerDown={() => { longPressTriggered.current = false; timer.current = setTimeout(() => { longPressTriggered.current = true; toggleSelection(item.id); }, 500); }}
        onPointerUp={() => { if (timer.current) clearTimeout(timer.current); }}
        onPointerCancel={() => { if (timer.current) clearTimeout(timer.current); }}
        onPointerLeave={() => { if (timer.current) clearTimeout(timer.current); }}
        onContextMenu={event => { event.preventDefault(); toggleSelection(item.id); }}
        onClick={() => { if (longPressTriggered.current) { longPressTriggered.current = false; return; } if (selectedIds.size) toggleSelection(item.id); else void markRead(item.id); }}
        onKeyDown={event => { if (event.key === "Enter" && event.shiftKey) { event.preventDefault(); toggleSelection(item.id); } }}>
        <strong>{item.title}</strong><span>{item.body}</span><time dateTime={item.created_at}>{new Intl.DateTimeFormat("es-BO", { dateStyle: "medium", timeZone: "America/La_Paz" }).format(new Date(item.created_at))}</time>
      </button>
      {selectedIds.size > 0 ? <span className="client-notification-selected" aria-label={selectedIds.has(item.id) ? "Seleccionada" : "No seleccionada"}>{selectedIds.has(item.id) ? <Check /> : null}</span> : <div className="client-notification-item-actions">{!item.read_at && <button type="button" className="client-notification-read" disabled={busy} onClick={event => { event.stopPropagation(); void markRead(item.id); }}>Leído</button>}<button type="button" className="client-notification-delete" disabled={busy} aria-label="Eliminar aviso" onClick={event => { event.stopPropagation(); void deleteOne(item.id); }}><Trash2 /></button></div>}
    </article>)}
    {message && <small role="status">{message}</small>}
    {deleteConfirmationDialog}
  </div>;
}
