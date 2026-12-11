import { Brand } from "@/components/brand";
import { TypewriterHeading } from "@/components/typewriter-heading";
import type { ReactNode } from "react";

export function ClientFloatingHeader({
  eyebrow,
  title,
  description,
  contentAfter,
  actions,
  className = "",
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  contentAfter?: ReactNode;
  actions?: ReactNode;
  className?: string;
}) {
  return <header
    className={`client-page-hero client-floating-page-hero ${className}`.trim()}
    style={{ backgroundImage: "url('/brand/legend-club-salon-header.jpg')" }}
  >
    <div className="client-hero-top">
      <div className="client-hero-brand"><Brand linked={false} subtitle="BARBER-SHOP" /></div>
      {actions && <div className="client-hero-actions">{actions}</div>}
    </div>
    <div className="client-hero-content">
      {eyebrow && <p className="eyebrow">{eyebrow}</p>}
      <TypewriterHeading text={title} />
      {description && <p>{description}</p>}
      {contentAfter && <div className="client-hero-after">{contentAfter}</div>}
    </div>
  </header>;
}
