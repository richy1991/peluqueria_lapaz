"use client";

import { useEffect, useRef } from "react";
import { useRouter } from "next/navigation";
import { createClient } from "@/lib/supabase/client";

type AccountRole = "client" | "barber";
type AccountNotification = {
  id: string;
  title?: string | null;
  body?: string | null;
  type?: string | null;
  created_at?: string | null;
};
type NotificationPreferences = {
  appointment_notifications: boolean;
  promotion_notifications: boolean;
  chat_notifications: boolean;
  system_notifications: boolean;
  muted_all: boolean;
};

const tables = [
  "appointments",
  "barber_earnings",
  "barber_profiles",
  "business_hours",
  "business_settings",
  "customer_barber_loyalty_accounts",
  "discount_applications",
  "gallery_posts",
  "loyalty_transactions",
  "notifications",
  "notification_preferences",
  "payouts",
  "profiles",
  "product_reservations",
  "products",
  "sales",
  "services",
] as const;

const defaultPreferences: NotificationPreferences = {
  appointment_notifications: true,
  promotion_notifications: true,
  chat_notifications: true,
  system_notifications: true,
  muted_all: false,
};

function categoryEnabled(type: string | null | undefined, preferences: NotificationPreferences) {
  if (preferences.muted_all) return false;
  if (!type?.trim()) return preferences.system_notifications;
  if (type.startsWith("appointment")) return preferences.appointment_notifications;
  if (["promotion", "points", "reward"].includes(type)) return preferences.promotion_notifications;
  if (["chat", "message"].includes(type)) return preferences.chat_notifications;
  return preferences.system_notifications;
}

function stateKey(userId: string) {
  return `legend-account-notices:${userId}`;
}

export function AccountRealtimeSync({ userId, role }: { userId: string; role: AccountRole }) {
  const router = useRouter();
  const routerRef = useRef(router);
  routerRef.current = router;

  useEffect(() => {
    if (!userId) return;
    const supabase = createClient();
    const inboxPath = role === "barber" ? "/barbero/notificaciones" : "/mi-cuenta/notificaciones";
    const storageKey = stateKey(userId);
    const listenerStartedAt = new Date().toISOString();
    const saved = (() => {
      try {
        return JSON.parse(localStorage.getItem(storageKey) ?? "{}") as { seen?: string[]; watermark?: string; baseline?: boolean };
      } catch {
        return {};
      }
    })();
    const seenIds = new Set(saved.seen ?? []);
    const pendingNotifications: AccountNotification[] = [];
    let baselineLoaded = saved.baseline === true;
    let notificationWatermark = saved.watermark ?? "";
    let preferences = defaultPreferences;
    let stopped = false;
    let channel: ReturnType<typeof supabase.channel> | null = null;
    let retryTimer: number | undefined;
    let refreshTimer: number | undefined;
    let retryDelay = 1_000;
    let reconciling = false;
    let preferencesLoaded = false;
    let audioContext: AudioContext | null = null;

    function persistState() {
      try {
        localStorage.setItem(storageKey, JSON.stringify({
          seen: Array.from(seenIds).slice(-300),
          watermark: notificationWatermark,
          baseline: baselineLoaded,
        }));
      } catch {
        // Storage may be unavailable in private browsing; Realtime still refreshes the UI.
      }
    }

    function queueRefresh() {
      if (refreshTimer) window.clearTimeout(refreshTimer);
      refreshTimer = window.setTimeout(() => routerRef.current.refresh(), 180);
    }

    function playTone() {
      if (!audioContext || audioContext.state !== "running") return;
      const now = audioContext.currentTime;
      const oscillator = audioContext.createOscillator();
      const gain = audioContext.createGain();
      oscillator.type = "sine";
      oscillator.frequency.setValueAtTime(740, now);
      oscillator.frequency.exponentialRampToValueAtTime(980, now + 0.12);
      gain.gain.setValueAtTime(0.0001, now);
      gain.gain.exponentialRampToValueAtTime(0.045, now + 0.025);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.24);
      oscillator.connect(gain);
      gain.connect(audioContext.destination);
      oscillator.start(now);
      oscillator.stop(now + 0.25);
    }

    function deliverNotification(item: AccountNotification) {
      if (!item.id || seenIds.has(item.id)) return;
      seenIds.add(item.id);
      while (seenIds.size > 300) seenIds.delete(seenIds.values().next().value as string);
      if (item.created_at && (!notificationWatermark || item.created_at > notificationWatermark)) {
        notificationWatermark = item.created_at;
      }
      baselineLoaded = true;
      persistState();
      if (!categoryEnabled(item.type, preferences)) return;

      playTone();
      if ("Notification" in window && Notification.permission === "granted") {
        const notice = new Notification(item.title?.trim() || "LEGEND CLUB", {
          body: item.body?.trim() || "Tienes una nueva notificación.",
          icon: "/brand/icon-192.png",
          tag: item.id,
        });
        notice.onclick = () => {
          window.focus();
          routerRef.current.push(inboxPath);
          notice.close();
        };
      }
    }

    async function loadPreferences() {
      try {
        const { data } = await supabase.from("notification_preferences")
          .select("appointment_notifications,promotion_notifications,chat_notifications,system_notifications,muted_all")
          .eq("user_id", userId)
          .maybeSingle();
        if (!stopped && data) preferences = { ...defaultPreferences, ...data };
      } catch {
        // Use the app's default categories until the preferences endpoint is reachable.
      } finally {
        preferencesLoaded = true;
      }
    }

    async function reconcileNotifications() {
      if (reconciling || stopped) return;
      reconciling = true;
      const pendingBeforeFetch = pendingNotifications.splice(0);
      try {
        await loadPreferences();
        const { data } = await supabase.from("notifications")
          .select("id,title,body,type,created_at")
          .eq("user_id", userId)
          .order("created_at", { ascending: false })
          .limit(100);
        if (stopped || !data) return;

        const recent = [...data].reverse() as AccountNotification[];
        const pending = [...pendingBeforeFetch, ...pendingNotifications.splice(0)];
        if (!baselineLoaded) {
          recent.forEach(item => { if (item.id) seenIds.add(item.id); });
          notificationWatermark = recent.at(-1)?.created_at ?? notificationWatermark;
          baselineLoaded = true;
          persistState();
          pending.filter(item => !item.created_at || item.created_at >= listenerStartedAt).forEach(deliverNotification);
        } else {
          recent.forEach(item => {
            if (!seenIds.has(item.id) && (!notificationWatermark || !item.created_at || item.created_at >= notificationWatermark)) {
              deliverNotification(item);
            }
          });
          pending.forEach(deliverNotification);
          const latest = recent.at(-1)?.created_at;
          if (latest && latest > notificationWatermark) notificationWatermark = latest;
          persistState();
        }
      } catch {
        // Keep the live channel active; a later reconnect or foreground event retries reconciliation.
      } finally {
        reconciling = false;
      }
    }

    function connect() {
      if (stopped) return;
      let nextChannel = supabase.channel(`account-updates-${userId}`);
      for (const table of tables) {
        nextChannel = nextChannel.on("postgres_changes", { event: "*", schema: "public", table }, payload => {
          queueRefresh();
          if (table === "notification_preferences") void loadPreferences();
          if (table === "notifications" && payload.eventType === "INSERT") {
            const item = payload.new as AccountNotification;
            if (baselineLoaded && preferencesLoaded) deliverNotification(item);
            else pendingNotifications.push(item);
          }
        });
      }
      channel = nextChannel;
      nextChannel.subscribe(status => {
        if (stopped) return;
        if (status === "SUBSCRIBED") {
          retryDelay = 1_000;
          queueRefresh();
          void reconcileNotifications();
        } else if (["CHANNEL_ERROR", "TIMED_OUT", "CLOSED"].includes(status) && retryTimer === undefined) {
          retryTimer = window.setTimeout(() => {
            retryTimer = undefined;
            if (channel) void supabase.removeChannel(channel);
            channel = null;
            connect();
          }, retryDelay);
          retryDelay = Math.min(retryDelay * 2, 30_000);
        }
      });
    }

    function unlockAudio() {
      if (audioContext) return;
      const AudioContextConstructor = window.AudioContext;
      if (!AudioContextConstructor) return;
      audioContext = new AudioContextConstructor();
      void audioContext.resume().catch(() => undefined);
    }

    function refreshWhenVisible() {
      if (document.visibilityState !== "visible") return;
      queueRefresh();
      void reconcileNotifications();
    }

    window.addEventListener("pointerdown", unlockAudio, { once: true });
    window.addEventListener("keydown", unlockAudio, { once: true });
    document.addEventListener("visibilitychange", refreshWhenVisible);
    connect();

    return () => {
      stopped = true;
      if (retryTimer !== undefined) window.clearTimeout(retryTimer);
      if (refreshTimer !== undefined) window.clearTimeout(refreshTimer);
      window.removeEventListener("pointerdown", unlockAudio);
      window.removeEventListener("keydown", unlockAudio);
      document.removeEventListener("visibilitychange", refreshWhenVisible);
      if (channel) void supabase.removeChannel(channel);
      if (audioContext) void audioContext.close();
    };
  }, [role, userId]);

  return null;
}
