import { redirect } from "next/navigation";
import { createClient } from "@/lib/supabase/server";
import { safeAuthPath } from "@/lib/supabase/google-redirect";
import { LoginForm } from "./login-form";
import "./login.css";

export const dynamic = "force-dynamic";

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ next?: string; auth_error?: string }> }) {
  const params = await searchParams;
  const next = safeAuthPath(params.next);
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  // safeAuthPath allowlists local paths; next.config.ts blocks framing with frame-ancestors 'none'.
  // react-doctor-disable-next-line react-doctor/clickjacking-redirect-risk
  if (user) redirect(next);
  return <LoginForm next={next} initialError={params.auth_error ?? ""} />;
}
