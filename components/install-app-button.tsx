"use client";

import Link from "next/link";
import { ArrowRight, ChevronDown, Download, Globe, Smartphone } from "lucide-react";
import { useId } from "react";

const ANDROID_APK_URL = "/downloads/legend-club-android.apk";

export function InstallAppButton() {
  const versionOptionsId = `app-version-options-${useId()}`;

  return (
    <div className="pwa-install">
      <details className="pwa-version-picker">
        <summary className="button pwa-version-trigger" aria-controls={versionOptionsId}>
          <Download size={17} aria-hidden="true" /> Descargar la app <ChevronDown size={16} aria-hidden="true" />
        </summary>
        <div className="pwa-version-options" id={versionOptionsId} role="group" aria-label="Elige una versión de LEGEND CLUB">
          <a className="pwa-version-option" href={ANDROID_APK_URL} download="legend-club-android.apk" onClick={(event) => event.currentTarget.closest("details")?.removeAttribute("open")}>
            <span className="pwa-version-icon"><Smartphone size={20} aria-hidden="true" /></span>
            <span className="pwa-version-copy"><strong>Android (APK)</strong><small>Descarga e instala la app en Android</small></span>
            <Download className="pwa-version-action" size={17} aria-hidden="true" />
          </a>
          <Link href="/login" className="pwa-version-option" onClick={(event) => event.currentTarget.closest("details")?.removeAttribute("open")}>
            <span className="pwa-version-icon"><Globe size={20} aria-hidden="true" /></span>
            <span className="pwa-version-copy"><strong>Versión web</strong><small>Inicia sesión desde el navegador, sin instalar</small></span>
            <ArrowRight className="pwa-version-action" size={17} aria-hidden="true" />
          </Link>
        </div>
      </details>
    </div>
  );
}
