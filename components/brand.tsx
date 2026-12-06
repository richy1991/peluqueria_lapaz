import Link from "next/link";
import Image from "next/image";

export function Brand({ linked = true, href = "/", subtitle = "Barber-Shop" }: { linked?: boolean; href?: string; subtitle?: string }) {
  const brandLabel = subtitle === "Barber-Shop" ? "LEGEND CLUB Barber-Shop" : `LEGEND CLUB ${subtitle}`;
  const identity = (
    <>
      <span className="brand-mark" aria-hidden="true">
        <Image src="/brand/legend-club-bear-mark.png" alt="" width={52} height={52} priority />
      </span>
      <span className="brand-copy">
        <strong>LEGEND CLUB</strong>
        <small>{subtitle}</small>
      </span>
    </>
  );

  if (!linked) return <div className="brand" aria-label={brandLabel}>{identity}</div>;
  const linkProps = { className: "brand", href, "aria-label": `${brandLabel}, ir al inicio` };
  return href.startsWith("#")
    ? <a {...linkProps}>{identity}</a>
    : <Link {...linkProps}>{identity}</Link>;
}
