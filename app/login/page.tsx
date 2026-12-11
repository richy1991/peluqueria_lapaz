import { redirect } from "next/navigation";
import { createClient } from "@/lib/supabase/server";
import { normalizeAuthDestination, resolveAuthDestination } from "@/lib/auth-routing";
import { LoginForm } from "./login-form";
import "./login.css";

export const dynamic = "force-dynamic";

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ next?: string; auth_error?: string }> }) {
  const params = await searchParams;
  const next = normalizeAuthDestination(params.next);
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  // Keep logged-in users inside the account route that matches their role.
  // react-doctor-disable-next-line react-doctor/clickjacking-redirect-risk
  if (user) redirect(await resolveAuthDestination(user.id, next));
  return <LoginForm next={next} initialError={params.auth_error ?? ""} />;
}
