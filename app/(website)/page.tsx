import Link from "next/link";
import {
  ArrowRight,
  Clock3,
  MapPin,
  MessageCircle,
  Scissors,
  UserRound,
  Armchair,
  ShieldCheck,
  Wifi,
} from "lucide-react";
import { SiteHeader, SiteFooter } from "@/modules/public-site";
import { ProductCatalog } from "@/components/product-catalog";
import { LegendCrownIcon, LegendDivider } from "@/components/legend-icons";
import { getPublicData } from "@/lib/public-data";
import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";
import { InstallAppButton } from "@/components/install-app-button";
import { HomePriceDigits, HomeScrollEffects } from "@/components/home-scroll-effects";

export const dynamic = "force-dynamic";

const amenityIcons = [UserRound, Scissors, Armchair, ShieldCheck, Wifi];

function getIntroDescription(description: string, amenities: string[]) {
  const normalizedDescription = description.toLocaleLowerCase();
  const repeatedAmenities = amenities.filter((amenity) => normalizedDescription.includes(amenity.toLocaleLowerCase()));
  return repeatedAmenities.length >= 2
    ? "Un espacio de barrio para disfrutar del oficio, recibir buena atención y salir con estilo."
    : description;
}

export default async function HomePage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();
  if (user) redirect("/panel");
  const { services, barbers, gallery, products, business } = await getPublicData();
  return (
    <HomeScrollEffects>
      <SiteHeader homeUser={user} />
      <main>
        <section className="hero">
          <div className="hero-photo-frame" aria-hidden="true">
            <div
              className="hero-photo"
              style={business.coverImage ? { backgroundImage: `url(${business.coverImage})` } : undefined}
            />
          </div>
          <div className="hero-shade" />
          <div className="container hero-content">
            <p className="eyebrow light">TRADICIÓN · CALLE · PRECISIÓN</p>
            <h1>Respeto al estilo.<br /><em>Leyenda en cada corte.</em></h1>
            <p className="hero-copy">{business.slogan}</p>
            <div className="hero-actions">
              <div id="instalar"><InstallAppButton androidApk /></div>
              <a className="text-link light-link" href="#servicios">Ver servicios</a>
            </div>
          </div>
          <div className="container hero-facts">
            <div><LegendCrownIcon size={19} /><strong>LEGEND CLUB</strong><span>Barber-Shop · La Paz</span></div>
            <div><Clock3 size={18} /><strong>Horario</strong><span>{business.hours}</span></div>
            <div><MapPin size={18} /><strong>La Paz</strong><span>{business.address}</span></div>
          </div>
        </section>

        <LegendDivider />

        <section className="section intro-section">
          <div className="container split-heading">
            <div>
              <p className="eyebrow">CÓDIGO LEGEND</p>
              <h2>El barrio reconoce<br /><em>un corte bien hecho.</em></h2>
            </div>
            <div className="intro-copy">
              <p>{getIntroDescription(business.description, business.amenities)}</p>
              <div className="mini-benefits">
                {business.amenities.map((amenity, index) => {
                  const AmenityIcon = amenityIcons[index % amenityIcons.length];
                  return <span key={amenity}><AmenityIcon size={16} strokeWidth={1.8} /> {amenity}</span>;
                })}
              </div>
            </div>
          </div>
        </section>

        <section className="section services-section" id="servicios">
          <div className="container">
            <div className="section-heading">
              <div>
                <p className="eyebrow">SERVICIOS</p>
                <h2>Clásicos del oficio,<br /><em>con sello Legend.</em></h2>
              </div>
              <p>Precios claros y el tiempo necesario para hacer las cosas bien.</p>
            </div>
            <div className="service-list">
              {services.map((service, index) => (
                <article className="service-row" key={service.id}>
                  <span className="service-number">0{index + 1}</span>
                  <div>
                    <span className="tag">{service.category}</span>
                    <h3>{service.name}</h3>
                    <p>{service.description}</p>
                  </div>
                  <div className="service-meta">
                    <strong>Bs <HomePriceDigits value={service.price} /></strong>
                    <span>{service.duration} min</span>
                  </div>
                </article>
              ))}
            </div>
          </div>
        </section>

        <section className="section team-section" id="equipo">
          <div className="container">
            <div className="section-heading light-heading">
              <div>
                <p className="eyebrow light">EL EQUIPO</p>
                <h2>Manos expertas.<br /><em>Respeto ganado.</em></h2>
              </div>
              <p>Conoce al equipo y el estilo de cada profesional.</p>
            </div>
            <div className="team-grid">
              {barbers.map((barber) => (
                <article className="barber-card" key={barber.id}>
                  <div className="barber-photo" style={{ backgroundImage: `url(${barber.image})` }} />
                  <span>{barber.role}</span>
                  <h3>{barber.name}</h3>
                  <p>{barber.specialties}</p>
                </article>
              ))}
            </div>
          </div>
        </section>

        <section className="section gallery-section" id="galeria">
          <div className="container">
            <div className="section-heading">
              <div>
                <p className="eyebrow">TRABAJOS RECIENTES</p>
                <h2>Trabajos con<br /><em>firma propia.</em></h2>
              </div>
              <a className="text-link" href="#">Síguenos en Instagram <ArrowRight size={16} /></a>
            </div>
            <div className="gallery-grid">
              {gallery.slice(0, 4).map((item, index) => (
                <div
                  className={`gallery-item gallery-${index + 1}`}
                  key={item.id}
                  style={{ backgroundImage: `url(${item.image})` }}
                  aria-label={item.title}
                  role="img"
                />
              ))}
            </div>
            <div className="center-action"><Link className="button button-dark" href="/galeria">Ver toda la galería <ArrowRight size={17}/></Link></div>
          </div>
        </section>

        <section className="section products-section public-products" id="productos">
          <div className="container">
            <div className="section-heading">
              <div>
                <p className="eyebrow">PRODUCTOS</p>
                <h2>Cuidado profesional,<br /><em>también en casa.</em></h2>
              </div>
              <p>Productos seleccionados por el equipo. Consulta disponibilidad y apártalos por 24 horas.</p>
            </div>
            <ProductCatalog products={products} variant="home" expandable />
          </div>
        </section>

        <section className="visit-section" id="visitanos">
          <div className="visit-image" aria-hidden="true" />
          <div className="visit-card">
            <p className="eyebrow">VISÍTANOS</p>
            <h2>Tu próximo corte<br /><em>empieza aquí.</em></h2>
            <div className="visit-details">
              <div><MapPin /><p><strong>{business.address}</strong><span>La Paz, Bolivia</span></p></div>
              <div><Clock3 /><p><strong>Horario de atención</strong><span>{business.hours}</span></p></div>
              <div><MessageCircle /><p><strong>{business.phone}</strong><span>Escríbenos por WhatsApp</span></p></div>
            </div>
            <div className="visit-actions">
              <a className="button button-dark" href="#instalar">Descargar la app</a>
              <a className="button button-outline" href={business.mapUrl} target="_blank" rel="noreferrer">Cómo llegar</a>
            </div>
          </div>
        </section>

        <section className="closing-cta">
          <Scissors size={38} strokeWidth={1.5} aria-hidden="true" />
          <h2>Entra al club.</h2>
          <p>Regístrate e instala la app para gestionar tu cuenta y tus visitas.</p>
          <a className="button" href="#instalar">Descargar la app</a>
        </section>
      </main>
      <SiteFooter business={business} onHomePage />
    </HomeScrollEffects>
  );
}
