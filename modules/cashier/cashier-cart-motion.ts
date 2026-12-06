type CashierCartFlightOptions = {
  itemKey: string;
  label: string;
  imageUrl?: string;
};

const moveEase = "cubic-bezier(0.77, 0, 0.175, 1)";

function imageFromSource(source: HTMLElement) {
  const image = source.querySelector<HTMLImageElement>("img");
  if (image?.currentSrc || image?.src) return image.currentSrc || image.src;

  const visual = source.querySelector<HTMLElement>(".cashier-product-picker-photo, .cashier-console-art");
  const background = visual ? getComputedStyle(visual).backgroundImage : "";
  return background.match(/url\(["']?(.*?)["']?\)/)?.[1] ?? "";
}

function removeMatchingFlight(itemKey: string) {
  for (const flight of document.querySelectorAll<HTMLElement>(".cashier-cart-flight")) {
    if (flight.dataset.cartItemKey !== itemKey) continue;
    flight.getAnimations().forEach(animation => animation.cancel());
    flight.remove();
  }
}

export function animateCashierCartFlight(source: HTMLElement, { itemKey, label, imageUrl }: CashierCartFlightOptions) {
  const form = source.closest("form");
  const cart = form?.querySelector<HTMLElement>(".cashier-checkout-cart");
  if (!cart) return;

  const sourceRect = source.getBoundingClientRect();
  if (!sourceRect.width || !sourceRect.height) return;

  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const paletteHost = source.closest<HTMLElement>(".panel-theme") ?? source.closest<HTMLElement>("[data-ui-surface='cashier']") ?? source;
  const palette = getComputedStyle(paletteHost);
  const token = (name: string, fallback: string) => palette.getPropertyValue(name).trim() || fallback;
  const flightImage = imageUrl || imageFromSource(source);

  requestAnimationFrame(() => {
    const targetRow = Array.from(cart.querySelectorAll<HTMLElement>("[data-cart-item-key]"))
      .find(row => row.dataset.cartItemKey === itemKey);
    const targetRect = (targetRow ?? cart).getBoundingClientRect();
    const width = Math.min(220, Math.max(164, sourceRect.width));
    const height = 58;
    const startX = Math.max(6, Math.min(window.innerWidth - width - 6, sourceRect.left + sourceRect.width / 2 - width / 2));
    const startY = Math.max(6, Math.min(window.innerHeight - height - 6, sourceRect.top + sourceRect.height / 2 - height / 2));
    const endX = targetRect.left + targetRect.width / 2;
    const endY = targetRect.top + targetRect.height / 2;
    const deltaX = endX - (startX + width / 2);
    const deltaY = endY - (startY + height / 2);

    removeMatchingFlight(itemKey);
    if (reducedMotion || typeof HTMLElement.prototype.animate !== "function") return;

    if (targetRow) {
      targetRow.getAnimations().forEach(animation => animation.cancel());
      targetRow.animate(
        [{ opacity: 0.72, transform: "translateY(5px) scale(.99)" }, { opacity: 1, transform: "translateY(0) scale(1)" }],
        { duration: 180, delay: 145, easing: "cubic-bezier(0.23, 1, 0.32, 1)", fill: "both" },
      );
    }

    const flight = document.createElement("div");
    flight.className = "cashier-cart-flight";
    flight.dataset.cartItemKey = itemKey;
    flight.setAttribute("aria-hidden", "true");
    Object.assign(flight.style, {
      position: "fixed",
      zIndex: "2147483000",
      top: `${startY}px`,
      left: `${startX}px`,
      width: `${width}px`,
      height: `${height}px`,
      boxSizing: "border-box",
      display: "grid",
      gridTemplateColumns: "40px minmax(0, 1fr)",
      alignItems: "center",
      gap: "10px",
      padding: "8px 11px",
      overflow: "hidden",
      border: `1px solid ${token("--cashier-palette-border", "rgba(120, 96, 170, .25)")}`,
      borderRadius: "14px",
      color: token("--cashier-palette-text", "#211d2e"),
      backgroundColor: token("--cashier-palette-glass", "rgba(255, 255, 255, .88)"),
      boxShadow: "0 12px 28px rgba(18, 13, 29, .22), inset 0 1px rgba(255, 255, 255, .2)",
      backdropFilter: "blur(16px) saturate(1.12)",
      pointerEvents: "none",
      fontFamily: "inherit",
      willChange: "transform, opacity",
    });

    const visual = document.createElement("span");
    Object.assign(visual.style, {
      width: "40px",
      height: "40px",
      display: "grid",
      placeItems: "center",
      overflow: "hidden",
      border: `1px solid ${token("--cashier-palette-border", "rgba(120, 96, 170, .25)")}`,
      borderRadius: "10px",
      color: token("--cashier-palette-accent-text", "#5d42b3"),
      backgroundColor: token("--cashier-palette-hover", "#f0edfa"),
    });

    if (flightImage) {
      const image = document.createElement("img");
      image.src = flightImage;
      image.alt = "";
      image.draggable = false;
      Object.assign(image.style, { width: "100%", height: "100%", objectFit: "cover" });
      visual.append(image);
    } else {
      const icon = source.querySelector<SVGSVGElement>("svg")?.cloneNode(true);
      if (icon instanceof SVGSVGElement) {
        icon.setAttribute("aria-hidden", "true");
        Object.assign(icon.style, { width: "21px", height: "21px", color: "inherit" });
        visual.append(icon);
      }
    }

    const copy = document.createElement("span");
    copy.textContent = label;
    Object.assign(copy.style, {
      minWidth: "0",
      overflow: "hidden",
      color: "inherit",
      fontSize: "12px",
      fontWeight: "750",
      lineHeight: "1.25",
      textOverflow: "ellipsis",
      whiteSpace: "nowrap",
    });

    flight.append(visual, copy);
    document.body.append(flight);

    const duration = Math.min(285, Math.max(220, Math.hypot(deltaX, deltaY) / 2.4));
    const animation = flight.animate(
      [
        { transform: "translate3d(0, 0, 0) scale(1)", opacity: 1 },
        { transform: `translate3d(${deltaX}px, ${deltaY}px, 0) scale(.68)`, opacity: 0.12 },
      ],
      { duration, easing: moveEase, fill: "forwards" },
    );
    animation.addEventListener("finish", () => flight.remove(), { once: true });
    animation.addEventListener("cancel", () => flight.remove(), { once: true });
  });
}
