"use client";

import Link from "next/link";
import {useEffect} from "react";
import QRCode from "react-qr-code";
import { Brand } from "@/components/brand";
import { DEFAULT_BUSINESS_TIMEZONE } from "@/lib/business-hours";

type Row=Record<string,unknown>;

export function ReceiptView({receipt,business,autoPrint=false,embedded=false}:{receipt:Row;business:Row|null;autoPrint?:boolean;embedded?:boolean}){
  const sale=receipt.sales as Row;
  const client=sale.profiles as Row|null;
  const items=(sale.sale_items??[]) as Row[];
  const payments=Array.isArray(sale.payments)?sale.payments as Row[]:sale.payments?[sale.payments as Row]:[];
  const productOnly=items.length>0&&items.every(item=>item.item_type==="product");
  const productUnits=items.filter(item=>item.item_type==="product").reduce((sum,item)=>sum+Number(item.quantity),0);
  const timezone=String(business?.timezone??DEFAULT_BUSINESS_TIMEZONE);
  const origin=process.env.NEXT_PUBLIC_SITE_URL??"https://peluqueria-lapaz.vercel.app";
  const url=Boolean(sale.claim_code)?`${origin}/vincular/${String(sale.claim_code)}`:`${origin}/comprobante/${String(receipt.id)}`;
  useEffect(()=>{if(!autoPrint)return;const timer=window.setTimeout(()=>window.print(),350);return()=>window.clearTimeout(timer)},[autoPrint]);
  return <main className={`receipt-shell${embedded?" receipt-shell-embedded":""}`}><section className="receipt-paper">
    <header><Brand linked={!embedded}/><p>COMPROBANTE INTERNO</p><h1>N.º {String(receipt.number).padStart(6,"0")}</h1></header>
    <div className="receipt-meta"><span>{new Intl.DateTimeFormat("es-BO",{dateStyle:"long",timeStyle:"short",timeZone:timezone}).format(new Date(String(receipt.issued_at)))}</span><span>{String(business?.address??"")}</span><span>{String(business?.phone??"")}</span></div>
    <div className="receipt-customer"><small>CLIENTE</small><strong>{String(client?.full_name??client?.email??sale.guest_name??"Consumidor final")}</strong>{Boolean(sale.guest_phone)&&<span>{String(sale.guest_phone)}</span>}</div>
    <div className="receipt-items">{items.map((item)=>{const lineTotal=Number(item.quantity)*Number(item.unit_price_snapshot);const lineDiscount=Number(item.discount_amount??0);const barberName=(item.barber_profiles as Row|null)?.display_name??item.barber_name_snapshot;return <article key={String(item.id)}><div><strong>{String(item.name_snapshot)}</strong><span>{Boolean(item.attendee_label) && `${String(item.attendee_label)} · `}{String(item.quantity)} × Bs {Number(item.unit_price_snapshot).toFixed(2)}{barberName?` · ${String(barberName)}`:""}{lineDiscount>0?` · descuento Bs ${lineDiscount.toFixed(2)}`:""}</span></div><b>Bs {(lineTotal-lineDiscount).toFixed(2)}</b></article>})}</div>
    <dl className="receipt-totals"><div><dt>Subtotal</dt><dd>Bs {Number(sale.list_total).toFixed(2)}</dd></div><div><dt>Descuento</dt><dd>- Bs {Number(sale.discount_total).toFixed(2)}</dd></div><div className="total"><dt>TOTAL PAGADO</dt><dd>Bs {Number(sale.paid_total).toFixed(2)}</dd></div><div><dt>Forma de pago</dt><dd>{payments.map((item)=>`${({cash:"Efectivo",qr:"QR",transfer:"Transferencia",card:"Tarjeta",other:"Otro"} as Record<string,string>)[String(item.method)]??String(item.method)} · Bs ${Number(item.amount).toFixed(2)}`).join(" + ")}</dd></div></dl>
    {productUnits>0&&<aside className="receipt-claim"><strong>Beneficios de la compra</strong><p>Productos comprados: {productUnits} · Puntos generados: {productUnits*5} · Incentivo al peluquero asociado: Bs {(productUnits*5).toFixed(2)}</p></aside>}
    {Boolean(sale.claim_code)&&<aside className="receipt-claim"><strong>Activa tus puntos en la app</strong><p>Escanea el QR, abre o instala la aplicación, inicia sesión y vincula estas atenciones:</p><b>{String(sale.claim_code)}</b></aside>}
    <div className="receipt-verify">{!productOnly&&<QRCode value={url} size={112}/>}<div><small>VERIFICACIÓN</small><strong>{String(receipt.verification_code)}</strong><span>{productOnly?"Comprobante de pago sin beneficios de fidelidad.":"Este documento registra una operación interna de LEGEND CLUB."}</span></div></div>
    <footer><strong>COMPROBANTE INTERNO — NO VÁLIDO COMO CRÉDITO FISCAL</strong><p>Gracias por confiar en LEGEND CLUB.</p></footer>
    {!embedded&&<div className="receipt-actions"><button onClick={()=>window.print()}>Imprimir / guardar PDF</button><Link replace href="/panel">Volver al panel</Link></div>}
  </section></main>;
}
