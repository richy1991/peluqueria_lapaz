import Image from "next/image";

const legendLetters = Array.from("LEGEND");
const clubLetters = Array.from("CLUB");

export function RouteLoading() {
  return <main className="route-loading" aria-busy="true" aria-label="Cargando LEGEND CLUB">
    <div className="route-loading-lockup">
      <div className="route-loading-emblem" aria-hidden="true">
        <Image src="/brand/legend-club-bear-mark.png" alt="" fill sizes="184px" priority />
      </div>
      <div className="route-loading-legend" aria-label="LEGEND">
        {legendLetters.map((letter, index) => <span key={`${letter}-${index}`} aria-hidden="true">{letter}</span>)}
      </div>
      <div className="route-loading-club" aria-label="CLUB">
        {clubLetters.map((letter, index) => <span key={`${letter}-${index}`} aria-hidden="true">{letter}</span>)}
      </div>
      <div className="route-loading-pole" aria-hidden="true" />
    </div>
  </main>;
}
