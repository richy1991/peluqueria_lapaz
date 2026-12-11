"use client";

import { useEffect, useState, type ReactNode } from "react";
import { createClient } from "@/lib/supabase/client";
import legalDocument from "@/shared/legal/terms-es-BO.json";

const acceptanceKey = `legend-club-legal-acceptance:${legalDocument.version}`;
type GateState = "checking" | "required" | "accepted";
type LocalAcceptance = { acceptedAt: string; userId: string; version: string };

function readLocalAcceptance(): LocalAcceptance | null {
  try {
    const value = localStorage.getItem(acceptanceKey);
    if (!value) return null;
    const parsed = JSON.parse(value) as Partial<LocalAcceptance>;
    if (parsed.version !== legalDocument.version || typeof parsed.acceptedAt !== "string") return null;
    return { version: parsed.version, acceptedAt: parsed.acceptedAt, userId: typeof parsed.userId === "string" ? parsed.userId : "" };
  } catch {
    return null;
  }
}

export function LegalConsentGate({ children }: { children: ReactNode }) {
  const [state, setState] = useState<GateState>("checking");
  const [checked, setChecked] = useState(false);
  const [storageError, setStorageError] = useState("");
  const [activeUserId, setActiveUserId] = useState("");

  useEffect(() => {
    const supabase = createClient();
    let disposed = false;
    let evaluation = 0;

    const store = (acceptance: LocalAcceptance) => {
      localStorage.setItem(acceptanceKey, JSON.stringify(acceptance));
    };

    const evaluate = async (userId: string) => {
      const currentEvaluation = ++evaluation;
      const local = readLocalAcceptance();
      if (disposed) return;
      setActiveUserId(userId);

      if (!userId) {
        setState(local ? "accepted" : "required");
        return;
      }

      if (local?.userId === userId) {
        setState("accepted");
        return;
      }

      try {
        const { data, error } = await supabase
          .from("legal_acceptances")
          .select("accepted_at")
          .eq("user_id", userId)
          .eq("document_version", legalDocument.version)
          .maybeSingle();
        if (disposed || currentEvaluation !== evaluation) return;
        if (!error && data?.accepted_at) {
          try {
            store({ version: legalDocument.version, acceptedAt: String(data.accepted_at), userId });
          } catch {
            // The backend acceptance is authoritative even when browser storage is unavailable.
          }
          setState("accepted");
          return;
        }
      } catch {
        if (disposed || currentEvaluation !== evaluation) return;
      }

      if (local && !local.userId) {
        const linkedAcceptance = { ...local, userId };
        try { store(linkedAcceptance); } catch { /* the current acceptance stays usable for this session */ }
        setState("accepted");
      } else {
        setState("required");
      }
    };

    void supabase.auth.getSession().then(({ data }) => {
      void evaluate(data.session?.user.id ?? "");
    }).catch(() => {
      void evaluate("");
    });

    const { data: { subscription } } = supabase.auth.onAuthStateChange((_event, session) => {
      window.setTimeout(() => void evaluate(session?.user.id ?? ""), 0);
    });

    return () => {
      disposed = true;
      evaluation++;
      subscription.unsubscribe();
    };
  }, []);

  useEffect(() => {
    if (state !== "accepted") return;

    const supabase = createClient();
    let disposed = false;
    const recordAcceptance = async (userId: string) => {
      const acceptance = readLocalAcceptance();
      if (!acceptance || disposed) return;
      const recordKey = `legend-club-legal-recorded:${acceptance.version}:${userId}`;
      if (sessionStorage.getItem(recordKey)) return;

      const { error } = await supabase.from("legal_acceptances").insert({
        user_id: userId,
        document_version: acceptance.version,
        accepted_at: acceptance.acceptedAt,
        platform: "web",
      });
      if (!error || error.code === "23505") sessionStorage.setItem(recordKey, "1");
    };

    const acceptance = readLocalAcceptance();
    if (acceptance?.userId) void recordAcceptance(acceptance.userId);

    return () => {
      disposed = true;
    };
  }, [state, activeUserId]);

  function accept() {
    if (!checked) return;
    const acceptance = {
      version: legalDocument.version,
      acceptedAt: new Date().toISOString(),
      userId: activeUserId,
    };
    try {
      localStorage.setItem(acceptanceKey, JSON.stringify(acceptance));
      setState("accepted");
      setStorageError("");
    } catch {
      setStorageError("No se pudo guardar la aceptación en este dispositivo. Habilita el almacenamiento del navegador e inténtalo de nuevo.");
    }
  }

  if (state === "accepted") return children;

  if (state === "checking") {
    return (
      <main className="legal-consent-gate" aria-busy="true">
        <section className="legal-consent-card legal-consent-card--checking">
          <header className="legal-consent-brand" aria-label="LEGEND CLUB Barber-shop">
            <span className="legal-consent-mark" aria-hidden="true">LC</span>
            <span><strong>LEGEND CLUB</strong><small>BARBER-SHOP · LA PAZ</small></span>
          </header>
          <p className="legal-consent-checking" role="status">Verificando tu aceptación…</p>
        </section>
      </main>
    );
  }

  return (
    <main className="legal-consent-gate" aria-labelledby="legal-consent-title">
      <section className="legal-consent-card">
        <header className="legal-consent-brand" aria-label="LEGEND CLUB Barber-shop">
          <span className="legal-consent-mark" aria-hidden="true">LC</span>
          <span><strong>LEGEND CLUB</strong><small>BARBER-SHOP · LA PAZ</small></span>
        </header>

        <div className="legal-consent-intro">
          <p className="legal-consent-eyebrow">ANTES DE CONTINUAR</p>
          <h1 id="legal-consent-title">{legalDocument.title}</h1>
          <p>{legalDocument.summary}</p>
        </div>

        <div className="legal-consent-document" aria-label="Términos y aviso de privacidad">
          {legalDocument.sections.map((section) => (
            <section key={section.title}>
              <h2>{section.title}</h2>
              <p>{section.body}</p>
            </section>
          ))}
          <small>Versión {legalDocument.version} · {legalDocument.updatedOn}</small>
        </div>

        <label className="legal-consent-check">
          <input
            type="checkbox"
            checked={checked}
            onChange={(event) => setChecked(event.target.checked)}
          />
          <span>Leí los términos y condiciones</span>
        </label>

        {storageError && <p className="legal-consent-error" role="alert">{storageError}</p>}

        <button
          className="legal-consent-continue"
          type="button"
          disabled={!checked}
          onClick={accept}
        >
          {legalDocument.continueLabel}
        </button>
      </section>
    </main>
  );
}
