import Link from "next/link";
import { Brand } from "@/components/brand";
import { FacebookIcon, InstagramIcon, TikTokIcon, WhatsAppIcon } from "@/components/social-icons";
import type { BusinessInfo } from "@/lib/public-data";

export function SiteFooter({ business, onHomePage = false }: { business?: BusinessInfo; onHomePage?: boolean }) {
  const SectionLink = onHomePage ? "a" : Link;
  const publicSection = (section: string) => onHomePage ? `#${section}` : `/#${section}`;
  return (
    <footer className="site-footer">
      <div className="container footer-grid">
        <div className="footer-brand">
          <Brand />
          <p>{business?.slogan ?? "Empezamos como un servicio al cliente y terminamos como amigos."}</p>
        </div>
        <div>
          <h3>Explora</h3>
          <SectionLink href={publicSection("servicios")}>Servicios</SectionLink>
          <SectionLink href={publicSection("equipo")}>Nuestro equipo</SectionLink>
          <SectionLink href={publicSection("galeria")}>Trabajos</SectionLink>
          <SectionLink href={publicSection("productos")}>Productos</SectionLink>
          <Link href="/reservar">Reservar</Link>
        </div>
        <div>
          <h3>Contacto</h3>
          <p>{business?.address ?? "Av. Jaime Freyre, casa N.º 2057, La Paz"}</p>
          <p>{business?.hours ?? "La Paz, Bolivia"}</p>
          <p>{business?.phone ?? "+591 62600874"}</p>
        </div>
        <div>
          <h3>Síguenos</h3>
          <div className="social-row">
            {business?.instagramUrl && business.instagramUrl !== "#" && <a className="social-instagram" href={business.instagramUrl} aria-label="Instagram" target="_blank" rel="noreferrer"><InstagramIcon /></a>}
            {business?.facebookUrl && business.facebookUrl !== "#" && <a className="social-facebook" href={business.facebookUrl} aria-label="Facebook" target="_blank" rel="noreferrer"><FacebookIcon /></a>}
            {business?.tiktokUrl && business.tiktokUrl !== "#" && <a className="social-tiktok" href={business.tiktokUrl} aria-label="TikTok" target="_blank" rel="noreferrer"><TikTokIcon /></a>}
            {business?.whatsapp && <a className="social-whatsapp" href={`https://wa.me/${business.whatsapp}`} aria-label="WhatsApp" target="_blank" rel="noreferrer"><WhatsAppIcon /></a>}
          </div>
        </div>
      </div>
      <div className="container footer-bottom">
        <span>© {new Date().getFullYear()} LEGEND CLUB Barber-Shop.</span>
        <span>Privacidad · Condiciones de reserva</span>
      </div>
    </footer>
  );
}
