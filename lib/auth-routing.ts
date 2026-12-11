import { getDashboardPath, getUserCapabilities } from "@/lib/user-capabilities";
import { safeAuthPath } from "@/lib/supabase/google-redirect";

const accountRoute = /^\/(?:panel|mi-cuenta|barbero|admin|caja|comprobante|vincular)(?:\/|$)/;

export function normalizeAuthDestination(value?: string | null) {
  const path = safeAuthPath(value);
  const pathname = path.split(/[?#]/, 1)[0];
  return accountRoute.test(pathname) ? path : "/panel";
}

export async function resolveAuthDestination(userId: string, requestedPath?: string | null) {
  const requested = normalizeAuthDestination(requestedPath);
  const pathname = requested.split(/[?#]/, 1)[0];
  const dashboard = getDashboardPath(await getUserCapabilities(userId));

  if (pathname === "/panel" || pathname === "/comprobante" || pathname.startsWith("/comprobante/")
    || pathname === "/vincular" || pathname.startsWith("/vincular/")) {
    return requested;
  }

  return pathname === dashboard || pathname.startsWith(dashboard + "/") ? requested : dashboard;
}
