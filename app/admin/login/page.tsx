import { redirect } from "next/navigation";
import { createClient } from "@/lib/supabase/server";
import { safeAuthPath } from "@/lib/supabase/google-redirect";
import { AdminAccessFrame, AdminLoginForm } from "@/modules/administration";

export const dynamic = "force-dynamic";

export default async function AdminLoginPage({ searchParams }: { searchParams: Promise<{ next?: string; auth_error?: string }> }) {
  const query = await searchParams;
  const requested = safeAuthPath(typeof query.next === "string" ? query.next : null);
  const pathname = requested.split(/[?#]/, 1)[0];
  const next = /^\/admin\/(?!login\/?$)[a-z]+\/?$/.test(pathname) ? requested : "/admin";
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  // safeAuthPath allowlists local paths; next.config.ts blocks framing with frame-ancestors 'none'.
  // react-doctor-disable-next-line react-doctor/clickjacking-redirect-risk
  if (user) redirect(next);
  return <AdminAccessFrame><AdminLoginForm next={next} error={typeof query.auth_error === "string" ? query.auth_error : ""} /></AdminAccessFrame>;
}
