/* ============================================================
   GameLab · Panel del administrador (#/panel)
   GET /api/reportes/panel → ventas por mes, laptops más comparadas y
   clientes nuevos por mes. Gráficos SVG propios, sin librerías externas.
   ============================================================ */
(() => {
  "use strict";
  const $ = s => document.querySelector(s);
  const esc = v => String(v ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const usd = n => "$" + Math.round(Number(n) || 0).toLocaleString("en-US");
  const MESES = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];

  /** Los últimos 12 meses como "AAAA-MM", con 0 en los meses sin datos. */
  function ultimosMeses(filas, campo) {
    const por = Object.fromEntries(filas.map(f => [f.mes, Number(f[campo]) || 0]));
    const hoy = new Date(), out = [];
    for (let i = 11; i >= 0; i--) {
      const d = new Date(hoy.getFullYear(), hoy.getMonth() - i, 1);
      const clave = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
      out.push({ clave, etiqueta: MESES[d.getMonth()], anio: d.getFullYear(), valor: por[clave] || 0 });
    }
    return out;
  }

  // Escala "redonda" para el eje: 1, 2, 5 × 10^n.
  function techo(max) {
    if (max <= 0) return 1;
    const p = 10 ** Math.floor(Math.log10(max)), n = max / p;
    return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * p;
  }

  /** Columnas verticales con eje y recesivo; cada barra tiene su tooltip. */
  function columnas(datos, fmt, unidad) {
    const W = 560, H = 230, iz = 52, ab = 26, ar = 12, de = 8;
    const max = techo(Math.max(...datos.map(d => d.valor))), ancho = (W - iz - de) / datos.length;
    const y = v => ar + (H - ar - ab) * (1 - v / max);
    let svg = "";
    const pasos = String(max)[0] === "2" ? 4 : 5;            // marcas redondas: 0,5k · 1k · 1,5k… o 1k · 2k · 3k…
    for (let k = 0; k <= pasos; k++) {
      const v = (max * k) / pasos, yy = y(v);
      svg += `<line class="dash-grid" x1="${iz}" x2="${W - de}" y1="${yy}" y2="${yy}"/><text class="dash-eje" x="${iz - 8}" y="${yy}" text-anchor="end" dominant-baseline="middle">${esc(fmt(v))}</text>`;
    }
    datos.forEach((d, i) => {
      const x = iz + i * ancho, bw = Math.min(28, ancho - 8), bx = x + (ancho - bw) / 2;
      const alto = (H - ar - ab) * (d.valor / max), tip = `${d.etiqueta} ${d.anio}: ${fmt(d.valor)}${unidad}`;
      if (d.valor > 0) svg += `<path class="dash-bar" d="M${bx},${y(0)} V${y(d.valor) + Math.min(4, alto)} q0,-4 4,-4 h${bw - 8} q4,0 4,4 V${y(0)} Z"/>`;
      svg += `<rect class="dash-hit" x="${x}" y="${ar}" width="${ancho}" height="${H - ar - ab}" data-tip="${esc(tip)}"/>`;
      svg += `<text class="dash-eje" x="${x + ancho / 2}" y="${H - 8}" text-anchor="middle">${d.etiqueta}</text>`;
    });
    svg += `<line class="dash-base" x1="${iz}" x2="${W - de}" y1="${y(0)}" y2="${y(0)}"/>`;
    return `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Gráfico de barras por mes">${svg}</svg>`;
  }

  /** Barras horizontales para el ranking de modelos (nombres largos se leen mejor así). */
  function ranking(items) {
    if (!items.length) return `<p class="dash__vacio">Todavía no hay comparaciones registradas. Se cuentan desde hoy, cada vez que un cliente pulsa "Comparar" en un modelo.</p>`;
    const max = Math.max(...items.map(i => Number(i.veces)));
    return `<ol class="dash-rank">${items.map(i => {
      const tip = `${i.marca} ${i.modelo}: ${i.veces} ${i.veces == 1 ? "vez" : "veces"} · ${i.clientes} ${i.clientes == 1 ? "cliente" : "clientes"}`;
      return `<li data-tip="${esc(tip)}"><span class="dash-rank__nombre"><a href="#/admin">${esc(i.marca)} ${esc(i.modelo)}</a></span><span class="dash-rank__track"><i style="width:${(Number(i.veces) / max) * 100}%"></i></span><b>${esc(i.veces)}</b></li>`;
    }).join("")}</ol>`;
  }

  function kpis(d) {
    const r = d.resumen, pedidos = Number(r.pedidos), ingresos = Number(r.ingresos);
    const tiles = [
      ["Ingresos", usd(ingresos), "USD, sin cancelados"],
      ["Pedidos", pedidos, `${r.cancelados} cancelados aparte`],
      ["Ticket promedio", pedidos ? usd(ingresos / pedidos) : "—", "por pedido"],
      ["Clientes", d.totales.clientes, `${r.compradores} con al menos una compra`],
      ["Comparaciones", d.totales.comparaciones, "modelos añadidos al comparador"]
    ];
    return tiles.map(([t, v, s]) => `<div class="dash-kpi"><span>${t}</span><strong>${esc(v)}</strong><small>${esc(s)}</small></div>`).join("");
  }

  function tabla(ventas, clientes, comparadas) {
    const filas = ventas.map((v, i) => `<tr><td>${v.etiqueta} ${v.anio}</td><td>${usd(v.valor)}</td><td>${clientes[i].valor}</td></tr>`).join("");
    const top = comparadas.map(c => `<tr><td>${esc(c.marca)} ${esc(c.modelo)}</td><td>${esc(c.veces)}</td><td>${esc(c.clientes)}</td></tr>`).join("");
    return `<table class="dash-t"><thead><tr><th>Mes</th><th>Ventas (USD)</th><th>Clientes nuevos</th></tr></thead><tbody>${filas}</tbody></table>
      <table class="dash-t"><thead><tr><th>Modelo</th><th>Veces comparado</th><th>Clientes</th></tr></thead><tbody>${top || `<tr><td colspan="3">Sin datos</td></tr>`}</tbody></table>`;
  }

  async function mostrar() {
    $("#dashKpis").innerHTML = `<p class="muted">Cargando…</p>`;
    let d;
    try {
      const res = await fetch("/api/reportes/panel");
      d = await res.json();
      if (!res.ok || d.ok === false) throw new Error(d.error || "Error " + res.status);
    } catch (e) { $("#dashKpis").innerHTML = `<p class="dash__vacio">No se pudo cargar el panel: ${esc(e.message)}</p>`; return; }
    const ventas = ultimosMeses(d.ventas, "total"), clientes = ultimosMeses(d.clientes, "nuevos");
    $("#dashKpis").innerHTML = kpis(d);
    $("#dashVentas").innerHTML = columnas(ventas, v => (v >= 1000 ? "$" + (v / 1000).toLocaleString("en-US", { maximumFractionDigits: 1 }) + "k" : usd(v)), " USD");
    $("#dashClientes").innerHTML = columnas(clientes, v => (Number.isInteger(v) ? String(v) : ""), " clientes nuevos");
    $("#dashComparadas").innerHTML = ranking(d.comparadas);
    $("#dashTabla").innerHTML = tabla(ventas, clientes, d.comparadas);
  }

  // Tooltip compartido: sigue al puntero sobre cualquier elemento con data-tip.
  document.addEventListener("pointermove", e => {
    const tip = $("#dashTip"), el = e.target.closest && e.target.closest(".dash [data-tip]");
    if (!tip) return;
    if (!el) { tip.hidden = true; return; }
    tip.textContent = el.dataset.tip;
    tip.hidden = false;
    tip.style.left = Math.min(e.clientX + 14, innerWidth - tip.offsetWidth - 8) + "px";
    tip.style.top = e.clientY + 14 + "px";
  });
  document.addEventListener("click", e => { if (e.target.id === "dashRecargar") mostrar(); });

  window.PanelAdmin = { mostrar };
})();
