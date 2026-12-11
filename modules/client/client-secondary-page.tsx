import { redirect } from "next/navigation";
import { PanelExperience } from "@/modules/panel/panel-experience";
import { createClient } from "@/lib/supabase/server";
import { getUserCapabilities } from "@/lib/user-capabilities";
import { ClientFloatingHeader } from "./client-floating-header";

export async function ClientSecondaryPage({ title, children, className, eyebrow, description, header }: {
  title: string;
  children: React.ReactNode;
  className?: string;
  eyebrow?: string;
  description?: string;
  header?: React.ReactNode;
}) {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (!user) redirect("/login?next=%2Fmi-cuenta");
  const capabilities = await getUserCapabilities(user.id);
  if (capabilities.isAdmin) redirect("/admin");
  if (capabilities.isCashier) redirect("/caja");
  if (capabilities.barber) redirect("/barbero");

  return <PanelExperience surface="client" accountUserId={user.id} accountRole="client" chatInHeader><main className={`portal-shell panel-client-shell client-secondary-page ${className ?? ""}`}>
    {header ?? <ClientFloatingHeader eyebrow={eyebrow} title={title} description={description} />}
    <div className="client-secondary-content">{children}</div>
  </main></PanelExperience>;
}
