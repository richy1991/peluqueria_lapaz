import { Brand } from "@/components/brand";
import { TypewriterHeading } from "@/components/typewriter-heading";
import type { ReactNode } from "react";

export function BarberFloatingHeader({
  eyebrow,
  title,
  description,
  actions,
}: {
  eyebrow: string;
  title: string;
  description: string;
  actions?: ReactNode;
}) {
  return <header className="barber-native-header">
    <div className="barber-native-header-top">
      <div className="barber-native-header-brand"><Brand linked={false} subtitle="BARBER-SHOP" /></div>
      {actions && <div className="barber-native-header-actions">{actions}</div>}
    </div>
    <div className="barber-native-header-copy">
      <p className="barber-native-header-eyebrow">{eyebrow}</p>
      <TypewriterHeading key={title} text={title} className="barber-native-header-title" />
      <p className="barber-native-header-description">{description}</p>
    </div>
  </header>;
}
