"use client";

import Image from "next/image";
import { FormEvent, useEffect, useMemo, useRef, useState } from "react";
import { Banknote, Check, Gift, ImageOff, Plus, QrCode, Search, ShoppingBag, Trash2, UserRound, X } from "lucide-react";
import { createClient } from "@/lib/supabase/client";
import { publicMediaUrl } from "@/lib/public-media";
import { CashierClientProfileCard, type CashierVisit } from "./cashier-client-profile";
import { isPaymentSplitValid, type PaymentLine } from "./cashier-payment-utils";

type CashierRow = Record<string, unknown> & { id: string };
type CartLine = { productId: string; quantity: number };
type PromotionQuoteState = { code: string; subtotal: number; valid: boolean; discount: number; total: number; message?: string };
const paymentMethods = [
  { id: "cash", label: "Efectivo", icon: Banknote },
  { id: "qr", label: "QR", icon: QrCode },
];

export function useCashierPromotionQuote(code: string, subtotal: number) {
  const [quote, setQuote] = useState<PromotionQuoteState | null>(null);
  const normalizedCode = code.trim().toLocaleUpperCase("es");
  useEffect(() => {
    if (!normalizedCode) return;
    let active = true;
    const timer = window.setTimeout(async () => {
      try {
        const { data, error } = await createClient().rpc("cashier_quote_promotion", { target_code: normalizedCode, target_amount: subtotal });
        if (!active) return;
        if (error) setQuote({ code: normalizedCode, subtotal, valid: false, discount: 0, total: subtotal, message: "No se pudo validar el código." });
        else {
          const value = data as { valid?: boolean; discount?: number; total?: number; message?: string } | null;
          setQuote({ code: normalizedCode, subtotal, valid: Boolean(value?.valid), discount: Number(value?.discount ?? 0), total: Number(value?.total ?? subtotal), message: value?.message });
        }
      } catch {
        if (active) setQuote({ code: normalizedCode, subtotal, valid: false, discount: 0, total: subtotal, message: "No se pudo validar el código." });
      }
    }, 220);
    return () => { active = false; window.clearTimeout(timer); };
  }, [normalizedCode, subtotal]);
  const current = quote?.code === normalizedCode && quote.subtotal === subtotal ? quote : null;
  return { loading: Boolean(normalizedCode) && !current, valid: Boolean(current?.valid), discount: current?.discount ?? 0, total: current?.total ?? subtotal, message: current?.message };
}

export function CashierProductSaleForm({ products, barbers, clients, visitHistory, customerMode, clientId, onClientChange, guestName, onGuestNameChange, guestPhone, onGuestPhoneChange, busy, onSubmit }: {
  products: CashierRow[];
  barbers: CashierRow[];
  clients: CashierRow[];
  visitHistory: CashierVisit[];
  customerMode: "new" | "existing";
  clientId: string;
  onClientChange: (id: string) => void;
  guestName: string;
  onGuestNameChange: (name: string) => void;
  guestPhone: string;
  onGuestPhoneChange: (phone: string) => void;
  busy: boolean;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
}) {
  const [lines, setLines] = useState<CartLine[]>([]);
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("Todos");
  const [selectedClient, setSelectedClient] = useState<CashierRow | null>(null);
  const [clientQuery, setClientQuery] = useState("");
  const [clientSearchState, setClientSearchState] = useState<{ query: string; results: CashierRow[] }>({ query: "", results: [] });
  const [barberId, setBarberId] = useState("");
  const [promotion, setPromotion] = useState(false);
  const [promotionCode, setPromotionCode] = useState("");
  const [payments, setPayments] = useState<PaymentLine[]>([{ id: "payment-1", method: "cash", amount: "" }]);

  const categories = ["Todos", ...Array.from(new Set(products.map(product => String(product.category ?? "").trim()).filter(Boolean))).sort((a, b) => a.localeCompare(b, "es"))];
  const filteredProducts = products.filter(product => {
    const matchesCategory = category === "Todos" || String(product.category ?? "") === category;
    const term = query.trim().toLocaleLowerCase("es");
    const searchable = [product.name, product.brand, product.presentation, product.category].map(value => String(value ?? "")).join(" ").toLocaleLowerCase("es");
    return matchesCategory && (!term || searchable.includes(term));
  });
  const total = lines.reduce((sum, line) => sum + Number(products.find(product => product.id === line.productId)?.price ?? 0) * line.quantity, 0);
  const units = lines.reduce((sum, line) => sum + line.quantity, 0);
  const promotionQuote = useCashierPromotionQuote(promotion ? promotionCode : "", total);
  const payableTotal = promotion ? promotionQuote.total : total;
  const promotionReady = !promotion || (!promotionQuote.loading && promotionQuote.valid);
  const client = selectedClient ?? clients.find(item => item.id === clientId);
  const paymentValid = isPaymentSplitValid(payableTotal, payments);
  const checkoutBlocker = units === 0
    ? "Agrega al menos un producto para iniciar la venta."
    : units > 100
      ? "El cobro admite hasta 100 unidades de producto."
      : customerMode === "new" && guestName.trim().length < 3
        ? "Escribe el nombre del cliente con al menos 3 caracteres."
        : customerMode === "existing" && !clientId
          ? "Busca y selecciona un cliente registrado antes de cobrar."
      : clientId && !barberId
        ? "Selecciona el peluquero que recomendó la compra."
        : promotion && !promotionReady
          ? promotionQuote.loading ? "Espera a que se valide el código de promoción." : promotionQuote.message ?? "El código de promoción no es válido. Corrígelo o quítalo para continuar."
          : !Number.isFinite(payableTotal) || payableTotal < 0
            ? "El total no es válido. Revisa los precios y descuentos."
            : !paymentValid
              ? `El pago distribuido debe sumar Bs ${payableTotal.toFixed(2)}. Ajusta los montos de efectivo y QR.`
              : "";
  const clientSearchTerm = clientQuery.trim().replace(/[%,_()]/g, " ");
  const normalizedClientSearch = clientSearchTerm.toLocaleLowerCase("es");
  const shouldSearchClients = normalizedClientSearch.length >= 2 && !clientId;
  const localClientMatches = useMemo(() => shouldSearchClients
    ? clients.filter(item => [item.full_name, item.email, item.phone, item.referral_code].some(value => String(value ?? "").toLocaleLowerCase("es").includes(normalizedClientSearch))).slice(0, 8)
    : [], [clients, normalizedClientSearch, shouldSearchClients]);
  const clientSearchIsCurrent = clientSearchState.query === normalizedClientSearch;
  const clientResults = clientSearchIsCurrent ? clientSearchState.results : localClientMatches;
  const isClientSearchPending = shouldSearchClients && !clientSearchIsCurrent;
  const recommenderPicker = <label className="cashier-product-recommender" title="Peluquero que recomendó estos productos">
    <UserRound aria-hidden="true" />
    <span className="sr-only">Peluquero que recomendó estos productos</span>
    <select name="recommended_by" aria-label="Peluquero que recomendó estos productos" value={barberId} onChange={event => setBarberId(event.target.value)} required={Boolean(clientId)}>
      <option value="">{clientId ? "Elegir peluquero" : "Sin recomendación"}</option>
      {barbers.map(barber => <option key={barber.id} value={barber.id}>{String(barber.display_name)}</option>)}
    </select>
  </label>;

  useEffect(() => {
    if (!shouldSearchClients) return;
    let active = true;
    const timer = window.setTimeout(async () => {
      try {
        const pattern = `%${clientSearchTerm}%`;
        const { data } = await createClient().from("profiles").select("id,full_name,email,phone,referral_code").eq("status", "active")
          .or(`full_name.ilike.${pattern},email.ilike.${pattern},phone.ilike.${pattern},referral_code.ilike.${pattern}`).order("full_name").limit(8);
        if (active) setClientSearchState({ query: normalizedClientSearch, results: (data as CashierRow[] | null) ?? localClientMatches });
      } catch {
        if (active) setClientSearchState({ query: normalizedClientSearch, results: localClientMatches });
      }
    }, 220);
    return () => { active = false; window.clearTimeout(timer); };
  }, [clientSearchTerm, localClientMatches, normalizedClientSearch, shouldSearchClients]);

  function addProduct(product: CashierRow) {
    const stock = Number(product.stock ?? 0);
    setLines(current => {
      const existing = current.find(line => line.productId === product.id);
      if (existing) return current.map(line => line.productId === product.id ? { ...line, quantity: Math.min(stock, line.quantity + 1) } : line);
      return stock > 0 ? [...current, { productId: product.id, quantity: 1 }] : current;
    });
  }

  function setQuantity(productId: string, quantity: number) {
    const stock = Number(products.find(product => product.id === productId)?.stock ?? 0);
    if (quantity < 1) {
      setLines(current => current.filter(line => line.productId !== productId));
      return;
    }
    setLines(current => current.map(line => line.productId === productId ? { ...line, quantity: Math.min(stock, quantity) } : line));
  }

  function chooseClient(selected: CashierRow) {
    onClientChange(selected.id);
    setSelectedClient(selected);
    setClientQuery("");
    setClientSearchState({ query: "", results: [] });
  }

  return <form className="cashier-pos-form" noValidate onSubmit={onSubmit}>
    <input type="hidden" name="sale_kind" value="product" />
    <input type="hidden" name="checkout_blocker" value={checkoutBlocker} />
    <input type="hidden" name="customer_mode" value={customerMode} />
    {lines.map(line => <span className="cashier-hidden-fields" key={line.productId}><input type="hidden" name="product_id" value={line.productId} /><input type="hidden" name="quantity" value={line.quantity} /></span>)}
    <div className="cashier-pos-layout">
      <section id="cashier-product-sale-catalog" className="cashier-product-sale-catalog-window cashier-product-sale-catalog-page" aria-labelledby="cashier-product-sale-catalog-title">
          <header className="cashier-product-sale-catalog-heading"><h2 id="cashier-product-sale-catalog-title">Catálogo</h2><label className="cashier-product-sale-search"><Search aria-hidden="true" /><span className="sr-only">Buscar productos</span><input type="search" value={query} onChange={event => setQuery(event.target.value)} placeholder="Buscar nombre, marca o presentación" /></label><span className="cashier-product-sale-catalog-count">{filteredProducts.length} disponibles</span></header>
          <div className="cashier-product-sale-catalog-content">
            <div className="cashier-category-tabs" role="group" aria-label="Filtrar por categoría">{categories.map(item => <button type="button" key={item} aria-pressed={category === item} className={category === item ? "active" : ""} onClick={() => setCategory(item)}>{item}</button>)}</div>
            <div className="cashier-product-grid">{filteredProducts.map(product => {
              const imagePaths = Array.isArray(product.image_paths) ? product.image_paths.map(String) : [];
              const imageUrl = publicMediaUrl(imagePaths[0] ?? String(product.image_path ?? ""));
              const quantity = lines.find(line => line.productId === product.id)?.quantity ?? 0;
              const stock = Number(product.stock ?? 0);
              return <button type="button" className={`cashier-product-tile ${quantity ? "in-cart" : ""}`} key={product.id} onClick={() => addProduct(product)} disabled={stock < 1} aria-label={`Agregar ${String(product.name)}, Bs ${Number(product.price).toFixed(2)}, stock ${stock}`}>
                <span className="cashier-product-photo">{imageUrl ? <Image src={imageUrl} alt={String(product.name)} fill sizes="(max-width: 700px) 42vw, 220px" unoptimized /> : <ImageOff aria-hidden="true" />}{quantity > 0 && <b className="cashier-product-quantity">{quantity}</b>}</span>
                <span className="cashier-product-tile-copy"><strong>{String(product.name)}</strong><small>{[product.brand, product.presentation].filter(Boolean).map(String).join(" · ") || `${stock} en stock`}</small><span><b>Bs {Number(product.price).toFixed(2)}</b><i>{stock} disponibles</i></span></span>
              </button>;
            })}{filteredProducts.length === 0 && <div className="cashier-catalog-empty"><Search /><strong>No hay coincidencias</strong><span>Prueba otra palabra o categoría.</span></div>}</div>
          </div>
      </section>

      <aside className="cashier-cart cashier-service-payment cashier-product-payment">
        <header className="cashier-checkout-summary-heading"><h2>Detalle del cobro</h2><span>{units} {units === 1 ? "artículo" : "artículos"}</span></header>
        <fieldset className="cashier-product-client-fields" aria-label="Datos del cliente">
          <input type="hidden" name="client_id" value={clientId} />
          {customerMode === "new" ? <div className="cashier-product-new-customer-fields">
            <input aria-label="Nombre completo del cliente" name="guest_name" value={guestName} onChange={event => onGuestNameChange(event.target.value)} placeholder="Nombre y apellidos" autoComplete="name" />
            <input aria-label="Teléfono opcional del cliente" name="guest_phone" value={guestPhone} onChange={event => onGuestPhoneChange(event.target.value)} placeholder="Teléfono (opcional)" autoComplete="tel" />
          </div> : client ? <div className="cashier-checkout-client-profile cashier-product-client-profile"><CashierClientProfileCard client={client} visitHistory={visitHistory} compact showPoints={false} actions={<div className="cashier-product-client-actions">{recommenderPicker}<button type="button" className={"cashier-benefit-icon-trigger" + (promotion ? " is-open" : "")} aria-label={promotion ? "Quitar promoción" : "Aplicar promoción"} aria-pressed={promotion} onClick={() => { setPromotion(value => !value); setPromotionCode(""); }}><Gift aria-hidden="true" /></button><button type="button" className="cashier-product-client-change" onClick={() => { onClientChange(""); setSelectedClient(null); setClientQuery(""); }}>Cambiar</button></div>} /></div> : <div className="cashier-product-client-search-wrap">
            <div className="cashier-product-client-search"><Search aria-hidden="true" /><input id="cashier-product-client-search" type="search" aria-label="Buscar cliente por nombre, teléfono, código o correo" value={clientQuery} onChange={event => { setClientQuery(event.target.value); onClientChange(""); setSelectedClient(null); }} placeholder="Buscar por nombre, teléfono o código" autoComplete="off" aria-autocomplete="list" aria-controls="cashier-product-client-results" /></div>
            {clientQuery.trim().length >= 2 && <div id="cashier-product-client-results" className="cashier-client-results" role="listbox" aria-label="Clientes encontrados" aria-busy={isClientSearchPending}>{clientResults.map(item => <button type="button" role="option" aria-selected="false" key={item.id} onClick={() => chooseClient(item)}><strong>{String(item.full_name ?? "Sin nombre")}</strong><small>{String(item.phone ?? item.email ?? "")}{item.referral_code ? " · " + String(item.referral_code) : ""}</small></button>)}{isClientSearchPending && <p role="status">Buscando…</p>}{!isClientSearchPending && clientResults.length === 0 && <p>No encontramos clientes.</p>}</div>}
          </div>}
          {!(customerMode === "existing" && client) && <div className="cashier-product-client-actions">{recommenderPicker}<button type="button" className={"cashier-benefit-icon-trigger" + (promotion ? " is-open" : "")} aria-label={promotion ? "Quitar promoción" : "Aplicar promoción"} aria-pressed={promotion} onClick={() => { setPromotion(value => !value); setPromotionCode(""); }}><Gift aria-hidden="true" /></button></div>}
        </fieldset>
        <section className="cashier-checkout-cart cashier-product-checkout-cart" aria-label="Productos incluidos en el cobro"><div className="cashier-checkout-cart-list">{lines.length ? lines.map(line => {
          const product = products.find(item => item.id === line.productId);
          if (!product) return null;
          return <article className="cashier-checkout-cart-line" key={line.productId}><span><strong>{String(product.name)}</strong><small>{line.quantity} {line.quantity === 1 ? "unidad" : "unidades"}{product.brand ? " \u00b7 " + String(product.brand) : ""}</small></span><b>Bs {(Number(product.price) * line.quantity).toFixed(2)}</b><button type="button" className="cashier-checkout-cart-remove" aria-label={"Quitar " + String(product.name) + " del cobro"} onClick={() => setQuantity(line.productId, 0)}><Trash2 aria-hidden="true" /></button></article>;
        }) : <p className="cashier-checkout-cart-empty"><ShoppingBag aria-hidden="true" />Agrega productos desde el cat&#225;logo.</p>}</div></section>
        <div className="cashier-total-preview">{promotion && promotionQuote.discount > 0 && <span>Descuento promocional <b>- Bs {promotionQuote.discount.toFixed(2)}</b></span>}<strong>Total a cobrar <b>Bs {payableTotal.toFixed(2)}</b></strong></div>
        {promotion && <label className="cashier-benefit-code">C&#243;digo de promoci&#243;n<input name="promotion_code" value={promotionCode} onChange={event => setPromotionCode(event.target.value)} autoCapitalize="characters" required />{promotionQuote.loading ? <small role="status">Validando...</small> : promotionCode.trim() && !promotionQuote.valid ? <small role="alert">{promotionQuote.message ?? "C\u00f3digo no v\u00e1lido o agotado."}</small> : promotionQuote.valid ? <small className="cashier-promotion-valid">Descuento aplicado: Bs {promotionQuote.discount.toFixed(2)}</small> : null}</label>}
        {!promotion && <input type="hidden" name="promotion_code" value="" />}
        <PaymentSplits total={payableTotal} payments={payments} setPayments={setPayments} inlineAdd />
        {units > 0 && checkoutBlocker && <p id="cashier-product-submit-guidance" className="cashier-submit-guidance" role="status" aria-live="polite">{checkoutBlocker}</p>}
        <button className="button button-dark wide cashier-checkout-button" type="submit" disabled={busy}><Check aria-hidden="true" />{busy ? "Registrando cobro..." : "Confirmar pago \u00b7 Bs " + payableTotal.toFixed(2)}</button>
      </aside>
    </div>
  </form>;
}

export function PaymentSplits({ total, payments, setPayments, inlineAdd = false }: {
  total: number;
  payments: PaymentLine[];
  setPayments: (update: (current: PaymentLine[]) => PaymentLine[]) => void;
  inlineAdd?: boolean;
}) {
  const [splitAmountEdit, setSplitAmountEdit] = useState<{ paymentId: string; amount: string } | null>(null);
  const totalCents = Math.max(0, Math.round((Number(total) || 0) * 100));
  const toCents = (amount: string) => {
    const numeric = Number(amount);
    return Number.isFinite(numeric) ? Math.max(0, Math.round(numeric * 100)) : 0;
  };
  const formatCents = (amount: number) => (Math.max(0, amount) / 100).toFixed(2);
  const splitAnchor = payments.length === 2 && splitAmountEdit && payments.some(line => line.id === splitAmountEdit.paymentId)
    ? splitAmountEdit
    : null;
  const previousTotalCents = useRef(totalCents);
  const anchorPaymentId = splitAnchor?.paymentId ?? payments[0]?.id;
  const anchorCents = splitAnchor ? Math.min(totalCents, toCents(splitAnchor.amount)) : totalCents;
  const displayedPayments = inlineAdd && payments.length === 2
    ? !splitAnchor
      ? payments.map(payment => ({ ...payment, amount: "" }))
      : payments.map(payment => ({
        ...payment,
        amount: payment.id === anchorPaymentId
          ? splitAnchor.amount.trim() === ""
            ? ""
            : anchorCents === toCents(splitAnchor.amount)
              ? splitAnchor.amount
              : formatCents(anchorCents)
          : formatCents(totalCents - anchorCents),
      }))
    : payments.length === 1 && payments[0].amount.trim() === ""
      ? [{ ...payments[0], amount: formatCents(totalCents) }]
      : payments;
  const orderedInlinePayments = paymentMethods.flatMap(method => {
    const payment = displayedPayments.find(line => line.method === method.id);
    return payment ? [payment] : [];
  });
  const assigned = displayedPayments.reduce((sum, line) => sum + (Number(line.amount) || 0), 0);
  const complete = isPaymentSplitValid(total, displayedPayments);
  const remaining = Math.max(0, total - assigned);

  useEffect(() => {
    const totalChanged = previousTotalCents.current !== totalCents;
    previousTotalCents.current = totalCents;
    if (!totalChanged || !inlineAdd || payments.length !== 2) return;

    const anchor = splitAnchor ?? { paymentId: payments[0].id, amount: payments[0].amount };
    const amountCents = Math.min(totalCents, toCents(anchor.amount));
    setPayments(current => current.length === 2
      ? current.map(line => line.id === anchor.paymentId
        ? { ...line, amount: anchor.amount.trim() === "" ? "" : formatCents(amountCents) }
        : { ...line, amount: formatCents(totalCents - amountCents) })
      : current);
  }, [inlineAdd, payments, setPayments, splitAnchor, totalCents]);

  const addPayment = () => {
    setSplitAmountEdit(null);
    setPayments(current => {
      const emptyCurrentPayments = current.map(line => ({ ...line, amount: "" }));
      const method = paymentMethods.find(option => !emptyCurrentPayments.some(line => line.method === option.id));
      return method
        ? [...emptyCurrentPayments, { id: "payment-" + Date.now(), method: method.id, amount: "" }]
        : emptyCurrentPayments;
    });
  };

  const selectSingleMethod = (methodId: string) => {
    if (payments.length !== 1 || payments[0].method === methodId) return;
    setSplitAmountEdit(null);
    setPayments(current => current.length === 1
      ? current.map(line => ({ ...line, method: methodId, amount: "" }))
      : current);
  };

  const updateSplitAmount = (paymentId: string, rawAmount: string) => {
    const numericAmount = Number(rawAmount);
    const parsedCents = Number.isFinite(numericAmount) ? Math.round(numericAmount * 100) : 0;
    const amountCents = Math.max(0, Math.min(totalCents, parsedCents));
    const amount = rawAmount.trim() === "" ? "" : parsedCents === amountCents ? rawAmount : formatCents(amountCents);
    setSplitAmountEdit({ paymentId, amount });
    setPayments(current => current.map(line => line.id === paymentId
      ? { ...line, amount }
      : { ...line, amount: formatCents(totalCents - amountCents) }));
  };

  const cancelSplit = () => {
    setSplitAmountEdit(null);
    setPayments(current => current.length === 2 ? [{ ...current[0], amount: "" }] : current);
  };

  if (totalCents === 0) return <>
    <input type="hidden" name="payment_amount" value="0.00" />
    <input type="hidden" name="payment_method" value={payments[0]?.method ?? "cash"} />
  </>;

  return <section className={"cashier-payment-splits" + (inlineAdd ? " has-inline-add" : "")} aria-label="Pago distribuido">
    {payments.length > 1 && <div className="cashier-split-heading"><strong>Pago distribuido</strong><span className={complete ? "complete" : ""}>{complete ? "Completo" : "Falta Bs " + remaining.toFixed(2)}</span></div>}
    {inlineAdd ? <>
      {payments.length === 1
        ? <div className="cashier-payment-methods has-inline-add" role="group" aria-label="Seleccionar forma de pago">
            {paymentMethods.map(method => {
              const Icon = method.icon;
              const selected = payments[0].method === method.id;
              return <button type="button" key={method.id} aria-pressed={selected} className={selected ? "active" : ""} onClick={() => selectSingleMethod(method.id)}>
                <Icon aria-hidden="true" /><span>{method.label}</span>
              </button>;
            })}
            {payments.length < paymentMethods.length && <button type="button" className="cashier-split-add cashier-split-add-inline" aria-label="Dividir el pago entre Efectivo y QR" title="Dividir el pago" onClick={addPayment}><span>Dividir</span></button>}
          </div>
        : <div className="cashier-inline-payment-amounts" role="group" aria-label="Distribuir el total entre Efectivo y QR">
            {paymentMethods.map(method => {
              const payment = orderedInlinePayments.find(line => line.method === method.id);
              if (!payment) return null;
              return <label className="cashier-inline-payment-field" key={payment.id}>
                <span className="cashier-inline-payment-label">{method.label}</span>
                <input id={"cashier-payment-amount-" + payment.id} type="number" name="payment_amount_display" aria-label={"Monto en " + method.label} min="0" max={total} step="0.01" value={payment.amount} onChange={event => updateSplitAmount(payment.id, event.target.value)} />
              </label>;
            })}
            <button type="button" className="cashier-inline-payment-cancel" onClick={cancelSplit}>Cancelar</button>
          </div>}
      {displayedPayments.map(payment => <input key={"amount-" + payment.id} type="hidden" name="payment_amount" value={formatCents(toCents(payment.amount))} />)}
      {displayedPayments.map(payment => <input key={"method-" + payment.id} type="hidden" name="payment_method" value={payment.method} />)}
    </> : <>
      {displayedPayments.map((payment, index) => <div className="cashier-payment-split" key={payment.id}>
        <input type="hidden" name="payment_amount" value={payment.amount} />
        <div className="cashier-payment-methods" role="group" aria-label={"Forma de pago " + (index + 1)}>
          {paymentMethods.map(method => {
            const Icon = method.icon;
            const usedElsewhere = displayedPayments.some(line => line.id !== payment.id && line.method === method.id);
            return <button type="button" key={method.id} aria-pressed={payment.method === method.id} disabled={usedElsewhere} className={payment.method === method.id ? "active" : ""} onClick={() => setPayments(current => current.map(line => line.id === payment.id ? { ...line, method: method.id } : line))}>
              <Icon aria-hidden="true" /><span>{method.label}</span>
            </button>;
          })}
        </div>
        <label className="cashier-split-amount">Monto<input type="number" name="payment_amount_display" min="0" max={total} step="0.01" value={payment.amount} onChange={event => setPayments(current => current.map(line => line.id === payment.id ? { ...line, amount: event.target.value } : line))} /></label>
        {displayedPayments.length > 1 && <button type="button" className="cashier-split-remove" aria-label={"Quitar pago " + (index + 1)} onClick={() => setPayments(current => current.filter(line => line.id !== payment.id))}><X /></button>}
        <input type="hidden" name="payment_method" value={payment.method} />
      </div>)}
      {payments.length < paymentMethods.length && <button type="button" className="cashier-split-add" aria-label="Agregar otra forma de pago" onClick={addPayment}><Plus /> Agregar otra forma de pago</button>}
      {!complete && <p className="cashier-split-hint">Asigna el total entre una o más formas de pago.</p>}
    </>}
  </section>;
}
