"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { LoaderCircle } from "lucide-react";
import { createClient } from "@/lib/supabase/client";

const permissionChangeEvent = "legend:push-permission-change";
const subscribeToPushSupport = () => () => {};
const getPushSupport = () => typeof window !== "undefined" && "Notification" in window && "serviceWorker" in navigator && "PushManager" in window;
const subscribeToPushPermission = (notify: () => void) => {
  window.addEventListener("focus", notify);
  window.addEventListener(permissionChangeEvent, notify);
  document.addEventListener("visibilitychange", notify);
  return () => {
    window.removeEventListener("focus", notify);
    window.removeEventListener(permissionChangeEvent, notify);
    document.removeEventListener("visibilitychange", notify);
  };
};
const getPushPermission = (): NotificationPermission | "unsupported" =>
  typeof window !== "undefined" && "Notification" in window ? Notification.permission : "unsupported";

export function PushNotificationSetup({ userId }: { userId: string }) {
  const [message, setMessage] = useState("");
  const [messageIsError, setMessageIsError] = useState(false);
  const [busy, setBusy] = useState(false);
  const supported = useSyncExternalStore(subscribeToPushSupport, getPushSupport, () => false);
  const permission = useSyncExternalStore(subscribeToPushPermission, getPushPermission, () => "unsupported");
  const [subscribed, setSubscribed] = useState(false);

  useEffect(() => {
    if (!message) return;
    const timeout = window.setTimeout(() => setMessage(""), messageIsError ? 5_000 : 2_000);
    return () => window.clearTimeout(timeout);
  }, [message, messageIsError]);

  function showMessage(nextMessage: string, isError = false) {
    setMessageIsError(isError);
    setMessage(nextMessage);
  }

  useEffect(() => {
    if (!supported) return;
    let active = true;
    void navigator.serviceWorker.getRegistration()
      .then(registration => registration?.pushManager.getSubscription())
      .then(subscription => { if (active) setSubscribed(Boolean(subscription)); })
      .catch(() => { if (active) setSubscribed(false); });
    return () => { active = false; };
  }, [supported]);

  async function enable() {
    if (!("Notification" in window) || !("serviceWorker" in navigator) || !("PushManager" in window)) {
      showMessage("Este dispositivo no admite notificaciones push.", true);
      return;
    }
    setBusy(true);
    try {
      const permission = await Notification.requestPermission();
      window.dispatchEvent(new Event(permissionChangeEvent));
      if (permission !== "granted") {
        showMessage("No se concedió el permiso. Puedes habilitarlo desde los ajustes del navegador.", true);
        return;
      }
      const registration = await navigator.serviceWorker.ready;
      const vapidKey = process.env.NEXT_PUBLIC_VAPID_PUBLIC_KEY;
      if (!vapidKey) {
        showMessage("La aplicación aún no tiene configuradas las notificaciones push.", true);
        return;
      }
      const subscription = await registration.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: Uint8Array.from(atob(vapidKey.replace(/-/g, "+").replace(/_/g, "/")), character => character.charCodeAt(0)),
      });
      const { error } = await createClient().from("push_subscriptions").upsert({
        user_id: userId,
        endpoint: subscription.endpoint,
        subscription: subscription.toJSON(),
        user_agent: navigator.userAgent,
        updated_at: new Date().toISOString(),
      }, { onConflict: "user_id,endpoint" });
      if (error) {
        await subscription.unsubscribe();
        showMessage("No se pudo guardar este dispositivo.", true);
      } else {
        setSubscribed(true);
        showMessage("Notificaciones activadas en este navegador.");
      }
    } catch {
      showMessage("No se pudo activar las notificaciones. Revisa los permisos del navegador.", true);
    } finally {
      setBusy(false);
    }
  }

  async function disable() {
    setBusy(true);
    try {
      const registration = await navigator.serviceWorker.getRegistration();
      const subscription = await registration?.pushManager.getSubscription();
      if (subscription) {
        const { error } = await createClient().from("push_subscriptions").delete().eq("user_id", userId).eq("endpoint", subscription.endpoint);
        if (error) throw error;
        await subscription.unsubscribe();
      }
      setSubscribed(false);
      showMessage("Se detuvieron los avisos push en este navegador. Para revocar el permiso, hazlo desde los ajustes del navegador.");
    } catch {
      showMessage("No se pudo desactivar el envío en este navegador.", true);
    } finally {
      setBusy(false);
    }
  }

  return <div className="push-notification-setup">
    {!supported ? <p>Este navegador no admite notificaciones push.</p> : <>
      <label><input type="checkbox" checked={subscribed} disabled={busy} onChange={event => void (event.target.checked ? enable() : disable())} /> {busy && <LoaderCircle className="dashboard-action-spinner" aria-hidden="true" />} Avisos en este dispositivo</label>
      <small>{permission === "denied" ? "Permiso bloqueado. Cámbialo desde los ajustes del navegador." : subscribed ? "Este dispositivo recibirá avisos importantes." : "Actívalo para recibir avisos aunque no estés usando la página."}</small>
      {permission === "denied" && <button type="button" className="push-settings-hint" onClick={() => setMessage("Abre el candado o los permisos del sitio en tu navegador y permite las notificaciones.")}>Cómo habilitarlo</button>}
    </>}
    {message && <small role={messageIsError ? "alert" : "status"}>{message}</small>}
  </div>;
}
