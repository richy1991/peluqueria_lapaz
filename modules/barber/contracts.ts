import type { MobileNavigationItem } from "../mobile/shared/contracts";

export type BarberSection = "agenda" | "perfil" | "balance" | "trabajos";

export const BARBER_NAVIGATION = [
  { id: "agenda", href: "/barbero", label: "Inicio" },
  { id: "trabajos", href: "/barbero/trabajos", label: "Trabajos" },
  { id: "balance", href: "/barbero/balance", label: "Balance" },
  { id: "perfil", href: "/barbero/perfil", label: "Perfil" },
] as const satisfies ReadonlyArray<MobileNavigationItem<BarberSection>>;
