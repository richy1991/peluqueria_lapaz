import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, Images } from "lucide-react";
import { GalleryCatalog } from "@/components/gallery-catalog";
import { SiteHeader, SiteFooter } from "@/modules/public-site";
import { getPublicData, getPublicGallery } from "@/lib/public-data";
import { createClient } from "@/lib/supabase/server";

export const dynamic = "force-dynamic";

export default async function GalleryPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (user) redirect("/panel");
  const [{ business }, gallery] = await Promise.all([getPublicData(), getPublicGallery()]);
  return <>
    <SiteHeader currentPage="galeria" />
    <main className="public-collection-page">
      <section className="collection-hero"><div className="container"><p className="eyebrow">GALERÍA LEGEND</p><Images/><h1>Estilos y trabajos.</h1><p>Trabajos realizados por el equipo y referencias visuales acreditadas.</p><Link replace className="text-link" href="/#galeria"><ArrowLeft/> Volver al inicio</Link></div></section>
      <section className="section"><div className="container"><GalleryCatalog items={gallery}/></div></section>
    </main>
    <SiteFooter business={business}/>
  </>;
}
