import type { Metadata, Viewport } from "next";
import "./globals.css";
import "@/modules/legal/legal-consent.css";
import { PwaRegistration } from "@/components/pwa-registration";
import { RouteNavigationIndicator } from "@/components/route-navigation-indicator";
import { SystemTypographyScope } from "@/components/system-typography-scope";

export const metadata: Metadata = {
  title: {
    default: "LEGEND CLUB Barber-Shop",
    template: "%s | LEGEND CLUB Barber-Shop",
  },
  description:
    "LEGEND CLUB Barber-Shop en La Paz. Tradición, calle y precisión. Conoce nuestros servicios y reserva tu cita.",
  applicationName: "LEGEND CLUB Barber-Shop",
  manifest: "/manifest.webmanifest",
  icons: {
    icon: [
      { url: "/brand/icon-192.png", sizes: "192x192", type: "image/png" },
      { url: "/brand/icon-512.png", sizes: "512x512", type: "image/png" },
      { url: "/icon.svg", type: "image/svg+xml" },
    ],
    apple: "/brand/icon-180.png",
  },
  other: {
    google: "notranslate",
  },
  appleWebApp: {
    capable: true,
    statusBarStyle: "black-translucent",
    title: "LEGEND CLUB",
  },
};

export const viewport: Viewport = {
  themeColor: "#0B0D10",
  colorScheme: "light dark",
  width: "device-width",
  initialScale: 1,
  maximumScale: 1,
  userScalable: false,
  viewportFit: "cover",
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="es-BO" translate="no" data-scroll-behavior="smooth">
      <body lang="es-BO" translate="no"><SystemTypographyScope/>{children}<RouteNavigationIndicator/><PwaRegistration/></body>
    </html>
  );
}
