/*
 * Campaña de descuentos (Black Friday, Black Week…) en la tienda: banner con cuenta regresiva, precio tachado e insignia.
 * El servidor decide qué laptops están en oferta y a qué precio (DECORATOR en
 * tienda/Campanas.java); aquí solo se pinta lo que llega de GET /api/tienda/campana.
 * La campaña se activa y vence sola: al llegar el contador a cero se vuelve a consultar.
 */
window.BlackFriday = (() => {
  "use strict";
  const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  // «$3,999» + «USD» al lado, igual que app.js (antes salía «USD 3,999 USD»).
  const dinero = n => "$" + Number(n).toLocaleString("es-PE", { minimumFractionDigits: Number(n) % 1 ? 2 : 0, maximumFractionDigits: Number(n) % 1 ? 2 : 0 });
  const fechaLarga = iso => new Intl.DateTimeFormat("es-PE", { weekday: "long", day: "numeric", month: "long", hour: "2-digit", minute: "2-digit", timeZone: "America/Lima" }).format(new Date(iso));

  let datos = { estado: "NINGUNA", ofertas: {} };
  let desfase = 0;          // hora del servidor − hora del equipo, para que el contador no dependa del reloj local
  let reloj = null;

  async function cargar() {
    try {
      const r = await fetch("/api/tienda/campana");
      if (!r.ok) return datos;
      const nuevo = await r.json();
      const cambio = nuevo.estado !== datos.estado || nuevo.id !== datos.id;
      datos = nuevo;
      desfase = Date.parse(datos.ahora) - Date.now();
      pintarBanners();
      if (cambio) document.dispatchEvent(new CustomEvent("blackfriday:cambio", { detail: datos }));
    } catch { /* sin campaña: la tienda sigue con precios de lista */ }
    return datos;
  }

  const activa = () => datos.estado === "ACTIVA";
  /** «Black Week 2026» → «Black Week»: la etiqueta sale del nombre de la campaña, no está escrita fija. */
  const nombreCampana = () => String(datos.nombre || "Oferta").replace(/\s*\d{4}\s*$/, "").trim() || "Oferta";
  const oferta = id => (activa() ? datos.ofertas[id] : null) || null;

  /** Insignia para la tarjeta: «Black Friday −20 %». */
  function insignia(id) {
    const o = oferta(id);
    return o ? `<span class="card__tag card__tag--bf">${esc(nombreCampana())} −${o.descuento} %</span>` : "";
  }

  /** Bloque de precio: tachado + precio de oferta, o el de siempre. */
  function precio(l, etiqueta = "Precio de referencia") {
    const o = oferta(l.id);
    if (!o) return `<span class="price"><span class="price__label">${esc(etiqueta)}</span>${dinero(l.precio)}<small>USD</small></span>`;
    return `<span class="price price--bf"><span class="price__label">${esc(nombreCampana())} · ahorras ${dinero(o.lista - o.precio)}</span><s class="price__antes" aria-label="Antes ${dinero(o.lista)}">${dinero(o.lista)}</s>${dinero(o.precio)}<small>USD</small></span>`
      + (o.quedan !== undefined ? `<span class="bf-quedan">${o.quedan === 1 ? "Última unidad" : "Quedan " + o.quedan + " unidades"} a este precio</span>` : "");
  }

  // ------------------------------------------------------------ banner
  function restante(ms) {
    const s = Math.max(0, Math.floor(ms / 1000));
    return { d: Math.floor(s / 86400), h: Math.floor(s / 3600) % 24, m: Math.floor(s / 60) % 60, s: s % 60 };
  }
  const dos = n => String(n).padStart(2, "0");

  function htmlBanner() {
    if (datos.estado === "NINGUNA") return "";
    const enCurso = activa();
    return `<div class="bf-banner__marca" aria-hidden="true">${(() => { const p = nombreCampana().toUpperCase().split(/\s+/); return `<span>${esc(p[0])}</span><span>${esc(p.slice(1).join(" "))}</span>`; })()}</div>
      <div class="bf-banner__texto">
        <p class="bf-banner__eyebrow">${esc(datos.nombre)}</p>
        <h2>${enCurso ? `Hasta <b>${datos.maximo} %</b> de descuento` : `Hasta <b>${datos.maximo} %</b> de descuento muy pronto`}</h2>
        <p class="bf-banner__sub">${enCurso ? "Precios ya aplicados en el catálogo, el carrito y el comprobante. Termina el " : "Empieza el "}${esc(fechaLarga(enCurso ? datos.fin : datos.inicio).replace(/\.?$/, "."))}</p>
      </div>
      <div class="bf-banner__reloj" role="timer" aria-label="${enCurso ? "Tiempo para que termine" : "Tiempo para que empiece"}">
        <span class="bf-banner__reloj-titulo">${enCurso ? "Termina en" : "Empieza en"}</span>
        <div class="bf-banner__cifras">${["d", "h", "m", "s"].map(k => `<span><b data-bf="${k}">--</b><small>${{ d: "días", h: "horas", m: "min", s: "seg" }[k]}</small></span>`).join("")}</div>
      </div>
      ${enCurso ? '<button type="button" class="btn btn--primary bf-banner__cta" data-bf-ver>Ver ofertas</button>' : ""}`;
  }

  function pintarBanners() {
    document.querySelectorAll("[data-bf-banner]").forEach(b => {
      b.innerHTML = htmlBanner();
      b.hidden = datos.estado === "NINGUNA";
      b.classList.toggle("is-activa", activa());
    });
    clearInterval(reloj);
    if (datos.estado !== "NINGUNA") { tic(); reloj = setInterval(tic, 1000); }
  }

  function tic() {
    const meta = Date.parse(activa() ? datos.fin : datos.inicio) + (activa() ? 1000 : 0);
    const falta = meta - (Date.now() + desfase);
    const t = restante(falta);
    document.querySelectorAll("[data-bf]").forEach(el => { el.textContent = el.dataset.bf === "d" ? t.d : dos(t[el.dataset.bf]); });
    if (falta <= 0) { clearInterval(reloj); setTimeout(cargar, 1200); }   // se activa o vence sola
  }

  return { cargar, activa, oferta, insignia, precio, datos: () => datos };
})();
