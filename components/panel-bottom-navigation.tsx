"use client";

import Link from "next/link";
import { useState, type ReactNode } from "react";

export type PanelNavigationItem = {
  id: string;
  href: string;
  label: string;
  icon: ReactNode;
};

type PanelBottomNavigationProps = {
  items: PanelNavigationItem[];
  activeId: string;
  className: string;
  ariaLabel: string;
  replace?: boolean;
};

/** Gives the selected tab immediate feedback while the route transition is pending. */
export function PanelBottomNavigation({ items, activeId, className, ariaLabel, replace = false }: PanelBottomNavigationProps) {
  const [optimisticActive, setOptimisticActive] = useState<{ routeId: string; itemId: string } | null>(null);
  const visualActiveId = optimisticActive?.routeId === activeId ? optimisticActive.itemId : activeId;

  return <nav className={`panel-bottom-nav ${className}`} aria-label={ariaLabel}>
    {items.map((item) => {
      const active = visualActiveId === item.id;
      return <Link
        key={item.id}
        href={item.href}
        replace={replace}
        data-panel-nav-id={item.id}
        aria-label={item.label}
        aria-current={activeId === item.id ? "page" : undefined}
        className={active ? "active" : ""}
        onPointerDown={() => setOptimisticActive({ routeId: activeId, itemId: item.id })}
        onFocus={() => setOptimisticActive({ routeId: activeId, itemId: item.id })}
      >
        {item.icon}<span>{item.label}</span>
      </Link>;
    })}
  </nav>;
}
