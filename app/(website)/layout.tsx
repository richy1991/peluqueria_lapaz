import "@/modules/public-site/styles/public.css";
import "@/modules/public-site/styles/site-header.css";
import "@/modules/public-site/styles/home.css";
import "@/modules/public-site/styles/products.css";
import "@/modules/booking/booking.css";
import { Suspense } from "react";
import { MarketingTracker } from "@/components/marketing-tracker";

export default function PublicWebsiteLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <div className="public-site" data-ui-surface="public">{children}<Suspense><MarketingTracker /></Suspense></div>;
}
