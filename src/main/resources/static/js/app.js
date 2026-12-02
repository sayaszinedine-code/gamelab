/* =========================================================
   GameLab — aplicación de una sola página (SPA)
   Todos los datos vienen de la API REST en Java:
     GET /api/me · /api/laptops · /api/laptops/filtros · /api/laptops/comparar · /api/laptops/{id}
     POST/PUT/DELETE /api/laptops   (solo rol ADMIN)
   ========================================================= */
(async () => {
  "use strict";

  const MAX_CMP = 4;
  const TAM_PAGINA = 24;
  const $ = (s, c = document) => c.querySelector(s);
  const $$ = (s, c = document) => [...c.querySelectorAll(s)];

  // ===========================================================
  //  1. Cliente de la API (con barra de progreso y manejo de errores)
  // ===========================================================
  let peticiones = 0;
  function progreso(activo) {
    peticiones += activo ? 1 : -1;
    $("#progress").classList.toggle("is-on", peticiones > 0);
  }

  async function pedir(url, opciones = {}) {
    progreso(true);
    try {
      const res = await fetch(url, opciones);
      if (res.status === 401) { location.replace("/login.html"); throw new Error("sin sesión"); }
      const datos = await res.json().catch(() => ({}));
      if (!res.ok || datos.ok === false) throw new Error(datos.error || "Error " + res.status);
      return datos;
    } finally {
      progreso(false);
    }
  }

  const form = obj => new URLSearchParams(Object.entries(obj).filter(([, v]) => v !== undefined && v !== ""));

  const API = {
    me:        ()          => pedir("/api/me"),
    filtros:   ()          => pedir("/api/laptops/filtros"),
    listar:    params      => pedir("/api/laptops?" + form(params)),
    detalle:   id          => pedir("/api/laptops/" + encodeURIComponent(id)),
    comparar:  ids         => pedir("/api/laptops/comparar?ids=" + ids.map(encodeURIComponent).join(",")),
    crear:     datos       => pedir("/api/laptops", { method: "POST", headers: cab, body: form(datos) }),
    actualizar:(id, datos) => pedir("/api/laptops/" + encodeURIComponent(id), { method: "PUT", headers: cab, body: form(datos) }),
    eliminar:  id          => pedir("/api/laptops/" + encodeURIComponent(id), { method: "DELETE" }),
    stock:     ()          => pedir("/api/tienda/catalogo"),
    carrito:   ()          => pedir("/api/tienda/carrito"),
    guardarCarrito: (id, cantidad) => pedir("/api/tienda/carrito", { method: "POST", headers: cab, body: form({ id, cantidad }) }),
    salir:     ()          => fetch("/api/logout", { method: "POST" })
  };
  const cab = { "Content-Type": "application/x-www-form-urlencoded" };

  // ===========================================================
  //  2. Estado de la aplicación
  // ===========================================================
  const state = {
    usuario: null,
    filtros: null,                       // valores y rangos que envía el servidor
    consulta: { q: "", marca: "", gpu: "", pantalla: "", panel: "", precioMax: "", ramMin: "", gaming: "", oferta: "", orden: "destacado" },
    pagina: 1, paginas: 1, total: 0, cargando: false,
    stock: {},                           // unidades por laptop (cliente)
    comparar: [],                        // ids seleccionados (máx 4)
    soloDif: false,
    vista: "inicio", vistaBase: "inicio",
    cache: new Map()                     // id → laptop, para el tray y el comparador
  };

  try {
    state.comparar = (JSON.parse(localStorage.getItem("gamelab.cmp") || "[]") || []).slice(0, MAX_CMP);
  } catch { /* sin persistencia */ }
  const persistir = () => { try { localStorage.setItem("gamelab.cmp", JSON.stringify(state.comparar)); } catch {} };
  const recordar = l => { state.cache.set(l.id, l); return l; };

  // ===========================================================
  //  3. Utilidades de presentación
  // ===========================================================
  const dinero = v => "$" + Number(v).toLocaleString("es");
  const numero = v => (Number(v) === Math.round(Number(v)) ? String(Math.round(Number(v))) : String(v).replace(".", ","));
  const gpuCorta = g => String(g).replace("NVIDIA GeForce ", "").replace(" Laptop", "");
  const esc = s => String(s).replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));

  /** Fotos verificadas por ID, compartidas por catálogo, detalle y comparación. */
  function laptopSVG(l, opts = {}) {
    const photo = (window.LAPTOP_PHOTOS || {})[l.id];
    const fallback = `<span class="product-photo__empty"><span aria-hidden="true">▱</span><small>Foto no disponible</small></span>`;
    if (!photo) return `<span class="product-photo is-missing" role="img" aria-label="Foto no disponible de ${esc(l.modelo || l.marca)}">${fallback}</span>`;
    return `<span class="product-photo"><img src="${esc(photo.src)}" alt="${esc(l.marca)} ${esc(l.modelo)}" width="${photo.width}" height="${photo.height}" loading="${opts.suffix === 'h' ? 'eager' : 'lazy'}" decoding="async" ${opts.suffix === 'h' ? 'fetchpriority="high"' : ''}>${fallback}</span>`;
  }

  document.addEventListener("error", event => {
    if (event.target.matches?.('.product-photo img')) {
      event.target.parentElement.classList.add('is-missing');
      event.target.hidden = true;
    }
  }, true);

  /** Contador animado (0 → objetivo). */
  function contar(el, objetivo, ms = 900) {
    if (!el) return;
    const t0 = performance.now();
    const paso = ahora => {
      const p = Math.min(1, (ahora - t0) / ms);
      el.textContent = Math.round(objetivo * (1 - Math.pow(1 - p, 3)));
      if (p < 1) requestAnimationFrame(paso);
    };
    requestAnimationFrame(paso);
  }

  let toastT;
  function aviso(msg, tipo = "ok") {
    let el = $("#toast");
    if (!el) { el = document.createElement("div"); el.id = "toast"; document.body.appendChild(el); }
    el.className = "toast toast--" + tipo;
    el.textContent = msg;
    el.style.opacity = 1;
    clearTimeout(toastT);
    toastT = setTimeout(() => (el.style.opacity = 0), 2600);
  }

  const debounce = (fn, ms) => { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; };

  /** Aparición progresiva al hacer scroll. */
  const revelador = new IntersectionObserver(
    es => es.forEach(e => { if (e.isIntersecting) { e.target.classList.add("in"); revelador.unobserve(e.target); } }),
    { threshold: 0.1 });
  const revelar = (raiz = document) => $$(".reveal:not(.in)", raiz).forEach(el => revelador.observe(el));

  // ===========================================================
  //  4. Puntuaciones (0–10) con rangos fijos: ver js/puntuacion.js
  // ===========================================================
  const nivelGpu = g => window.Puntuacion.nivelGpu(g);
  const puntuar = l => window.Puntuacion.resumen(l);

  // ===========================================================
  //  5. Tarjetas y esqueletos de carga
  // ===========================================================
  const ssdTexto = v => (Number(v) < 1 ? Math.round(Number(v) * 1024) + " GB" : numero(v) + " TB");
  const esGaming = l => /GeForce/i.test(l.gpu);

  function tarjeta(l, i = 0) {
    const sel = state.comparar.includes(l.id);
    const foto = (window.LAPTOP_PHOTOS || {})[l.id] || {};
    const grafica = Number(l.vram) ? `${esc(gpuCorta(l.gpu))} · ${l.vram} GB${Number(l.tgp) ? " · " + l.tgp + " W" : ""}` : `${esc(gpuCorta(l.gpu))} <small>(integrada)</small>`;
    const peso = Number(l.peso) ? ` · ${Number(l.peso).toFixed(2).replace(".", ",")} kg` : "";
    return `
<article class="card reveal ${sel ? "is-selected" : ""}" data-id="${esc(l.id)}" style="transition-delay:${(i % 4) * 50}ms">
  <div class="card__media">
    <div class="card__tags">${window.BlackFriday?.insignia(l.id) || ""}${l.destacado ? '<span class="card__tag">Destacado</span>' : ""}${esGaming(l) ? '<span class="card__tag card__tag--gaming">Gaming</span>' : ""}${l.panel === "OLED" ? '<span class="card__tag card__tag--soft">OLED</span>' : ""}</div>
    <button class="card__check" data-toggle="${esc(l.id)}" aria-pressed="${sel}" aria-label="${sel ? "Quitar" : "Comparar"} ${esc(l.modelo)}" title="${sel ? "Quitar de la comparación" : "Agregar a la comparación"}">${sel ? "✓" : "+"}</button>
    <a class="card__photo-link" href="#/laptop/${encodeURIComponent(l.id)}" aria-label="Ver ${esc(l.modelo)}">${laptopSVG(l)}</a>
  </div>
  <div class="card__body">
    <span class="card__brand">${esc(l.marca)} · ${esc(l.serie)}</span>
    <h3 class="card__title"><a href="#/laptop/${encodeURIComponent(l.id)}">${esc(l.modelo)}</a></h3>
    <div class="spec-pills"><span>${l.ram} GB RAM</span><span>${ssdTexto(l.ssd)} SSD</span><span>${numero(l.pantalla)}" · ${l.hz} Hz</span></div>
    <ul class="card__specs">
      <li><i aria-hidden="true">CPU</i><b>${esc(l.cpu)}</b></li>
      <li><i aria-hidden="true">GPU</i><span>${grafica}</span></li>
      <li><i aria-hidden="true">PANT</i><span>${esc(l.panel)} · ${esc(String(l.resolucion).split(" (")[0])}${peso}</span></li>
    </ul>
    <div class="card__foot">
      ${precioTarjeta(l, foto.precioEstimado ? "Precio ref. estimado" : "Precio de referencia")}
      ${lineaStock(l)}
      <div class="card__actions">
        <button class="btn btn--ghost btn--sm" data-detail="${esc(l.id)}">Detalles</button>
        <button class="btn btn--sm ${sel ? "btn--outline" : "btn--ghost"}" data-toggle="${esc(l.id)}">${sel ? "Quitar" : "Comparar"}</button>
        ${botonCarrito(l)}
      </div>
    </div>
  </div>
</article>`;
  }

  // Black Friday: precio tachado y precio de oferta cuando la campaña está activa (js/black-friday.js).
  const precioTarjeta = (l, etiqueta) => window.BlackFriday ? window.BlackFriday.precio(l, etiqueta)
    : `<span class="price"><span class="price__label">${esc(etiqueta)}</span>${dinero(l.precio)}<small>USD</small></span>`;
  const botonCarrito = (l, clase = "btn--sm") => {
    const agotado = state.stock[l.id] === 0;
    return `<button class="btn btn--primary ${clase}" data-add="${esc(l.id)}" ${agotado ? "disabled" : ""}>${agotado ? "Agotado" : "Añadir al carrito"}</button>`;
  };
  function lineaStock(l) {
    const n = state.stock[l.id];
    if (n === undefined) return "";
    return `<span class="card__stock">${n === 0 ? "Sin unidades" : n === 1 ? '1 unidad<span class="solo-prueba"> de prueba</span> disponible' : n + ' unidades<span class="solo-prueba"> de prueba</span> disponibles'}</span>`;
  }

  const esqueleto = n => Array.from({ length: n }, () => `
<article class="card card--skeleton">
  <div class="sk sk--media"></div>
  <div class="card__body">
    <div class="sk sk--line" style="width:40%"></div>
    <div class="sk sk--line" style="width:75%;height:20px"></div>
    <div class="sk sk--line"></div><div class="sk sk--line" style="width:85%"></div><div class="sk sk--line" style="width:60%"></div>
  </div>
</article>`).join("");

  // ===========================================================
  //  6. Vista: catálogo (filtros y scroll infinito contra la API)
  // ===========================================================
  function poblarFiltros() {
    const f = state.filtros;
    const llenar = (sel, lista, etiqueta = v => v) => {
      const actual = sel.value;
      sel.length = 1;
      lista.forEach(({ valor, n }) => {
        const o = document.createElement("option");
        o.value = valor; o.textContent = `${etiqueta(valor)} (${n})`;
        sel.appendChild(o);
      });
      sel.value = actual;
    };
    llenar($("#fMarca"), f.marcas);
    llenar($("#fGpu"), f.gpus, gpuCorta);
    llenar($("#fPantalla"), [...f.pantallas].sort((a, b) => a.valor - b.valor), v => numero(v) + '"');
    llenar($("#fPanel"), f.paneles);

    const [minP, maxP] = f.rangos.precio;
    const r = $("#fPrecio");
    r.min = Math.floor(minP / 50) * 50; r.max = Math.ceil(maxP / 50) * 50;
    if (!state.consulta.precioMax) { r.value = r.max; $("#fPrecioOut").textContent = dinero(r.max); }

    contar($("#statModelos"), f.total);
    contar($("#statMarcas"), f.marcas.length);
    $("#totalInicio").textContent = f.total;
    $("#orbitGpu").textContent = gpuCorta(f.gpus.map(g => g.valor).sort((a, b) => nivelGpu(b) - nivelGpu(a))[0]);
    $("#orbitHz").textContent = f.rangos.hz[1] + " Hz";
    $("#orbitPeso").textContent = Number(f.rangos.peso[0]).toFixed(2).replace(".", ",") + " kg";
  }

  /** Chips con los filtros activos (se pueden quitar uno a uno). */
  function pintarChips() {
    const c = state.consulta;
    const activos = [];
    if (c.q) activos.push(["q", `"${c.q}"`]);
    if (c.marca) activos.push(["marca", c.marca]);
    if (c.gpu) activos.push(["gpu", gpuCorta(c.gpu)]);
    if (c.pantalla) activos.push(["pantalla", numero(c.pantalla) + '"']);
    if (c.panel) activos.push(["panel", c.panel]);
    if (c.ramMin) activos.push(["ramMin", c.ramMin + " GB RAM o más"]);
    if (c.gaming) activos.push(["gaming", "Solo gaming"]);
    if (c.oferta) activos.push(["oferta", "Solo Black Friday"]);
    if (c.precioMax && Number(c.precioMax) < Number($("#fPrecio").max)) activos.push(["precioMax", "hasta " + dinero(c.precioMax)]);
    $("#chipsFiltros").innerHTML = activos.length
      ? activos.map(([k, t]) => `<button class="chip-f" data-quitar="${k}">${esc(t)} <span>✕</span></button>`).join("")
        + `<button class="chip-f chip-f--todo" data-quitar="todo">Limpiar todo</button>`
      : "";
  }

  /** Carga una página del catálogo. reinicio=true vacía la lista y vuelve a la página 1. */
  async function cargarCatalogo(reinicio = false) {
    if (state.cargando) return;
    state.cargando = true;
    const grid = $("#gridLaptops");

    if (reinicio) {
      state.pagina = 1;
      grid.innerHTML = esqueleto(8);
      $("#finLista").hidden = true;
    } else {
      $("#cargandoMas").hidden = false;
    }

    try {
      const r = await API.listar({ ...state.consulta, pagina: state.pagina, tam: TAM_PAGINA });
      state.total = r.total; state.paginas = r.paginas;
      r.items.forEach(recordar);

      const html = r.items.map((l, i) => tarjeta(l, i)).join("");
      if (reinicio) grid.innerHTML = html || `<div class="empty"><b>Sin resultados</b><p>Ninguna laptop coincide con estos filtros. Prueba a quitar alguno.</p></div>`;
      else grid.insertAdjacentHTML("beforeend", html);

      $("#resultCount").textContent = `${r.total} ${r.total === 1 ? "modelo" : "modelos"}`;
      const completo = state.pagina >= state.paginas || r.total === 0;
      $("#finLista").hidden = !completo || r.total === 0;
      if (completo && r.total) $("#finLista").innerHTML = `Has visto los <b>${r.total}</b> modelos que coinciden.`;
      revelar(grid);
      pintarChips();
    } catch (e) {
      $("#resultCount").textContent = "Error al cargar";
      aviso(e.message, "error");
    } finally {
      state.cargando = false;
      $("#cargandoMas").hidden = true;
    }
  }

  /** Scroll infinito: cuando el centinela entra en pantalla, pide la página siguiente. */
  new IntersectionObserver(es => {
    if (es[0].isIntersecting && state.vista === "catalogo" && !state.cargando && state.pagina < state.paginas) {
      state.pagina++;
      cargarCatalogo(false);
    }
  }, { rootMargin: "300px" }).observe($("#sentinel"));

  // ===========================================================
  //  7. Vista: comparador
  // ===========================================================
  const COLORES = ["#efc66e", "#22d3ee", "#a78bfa", "#4ade80"];

  async function laptopsSeleccionadas() {
    const faltan = state.comparar.filter(id => !state.cache.has(id));
    if (faltan.length) {
      try { (await API.comparar(faltan)).items.forEach(recordar); } catch { /* ignorar */ }
    }
    const lista = state.comparar.map(id => state.cache.get(id)).filter(Boolean);
    state.comparar = lista.map(l => l.id);   // descarta ids que ya no existen
    return lista;
  }

  async function alternarComparar(id) {
    const i = state.comparar.indexOf(id);
    if (i >= 0) {
      state.comparar.splice(i, 1);
      aviso("Quitado de la comparación");
    } else {
      if (state.comparar.length >= MAX_CMP) { aviso(`Solo puedes comparar ${MAX_CMP} modelos a la vez.`, "error"); return; }
      state.comparar.push(id);
      if (!esAdmin()) fetch("/api/laptops/comparaciones", { method: "POST", headers: cab, body: form({ id }) }).catch(() => {});   // alimenta el panel
      if (!state.cache.has(id)) { try { (await API.comparar([id])).items.forEach(recordar); } catch {} }
      aviso(`Agregado (${state.comparar.length}/${MAX_CMP})`);
    }
    persistir();
    $$(`[data-id="${CSS.escape(id)}"]`).forEach(c => {
      const sel = state.comparar.includes(id);
      c.classList.toggle("is-selected", sel);
      const chk = $(".card__check", c); if (chk) chk.textContent = sel ? "✓" : "+";
      const btn = $(".card__actions .btn:last-child", c);
      if (btn) { btn.textContent = sel ? "Quitar" : "Comparar"; btn.className = "btn btn--sm " + (sel ? "btn--outline" : "btn--primary"); }
    });
    await pintarTray();
    if (state.vista === "comparar") await pintarComparador();
  }

  /** El chat de la mascota (js/chat-mascota.js) carga sus recomendaciones en el comparador. */
  window.GameLabComparar = async ids => {
    state.comparar = [...new Set(ids)].slice(0, MAX_CMP);
    persistir();
    await pintarTray();
    if (state.vista === "comparar") await pintarComparador();
  };

  async function pintarTray() {
    const lista = await laptopsSeleccionadas();
    $("#tray").hidden = lista.length === 0 || esAdmin();
    $("#badgeCompara").textContent = lista.length;
    $("#trayCount").textContent = lista.length;
    $("#trayItems").innerHTML = lista.map(l =>
      `<span class="tray__item">${laptopSVG(l, { suffix: "t", label: false })}${esc(l.modelo)}<button data-toggle="${esc(l.id)}" aria-label="Quitar">✕</button></span>`).join("");
  }

  /** Con 500+ modelos un <select> plano es inmanejable: se agrupa por marca y se ordena por nombre. */
  function opcionesPorMarca(lista, actual = "", etiqueta = l => l.modelo) {
    const grupos = new Map();
    lista.slice().sort((x, y) => x.marca.localeCompare(y.marca) || String(etiqueta(x)).localeCompare(String(etiqueta(y))))
      .forEach(l => { if (!grupos.has(l.marca)) grupos.set(l.marca, []); grupos.get(l.marca).push(l); });
    return [...grupos].map(([marca, ls]) => `<optgroup label="${esc(marca)} (${ls.length})">${ls.map(l =>
      `<option value="${esc(l.id)}" ${l.id === actual ? "selected" : ""}>${esc(etiqueta(l))} · ${dinero(l.precio)}</option>`).join("")}</optgroup>`).join("");
  }

  function pintarSlots(lista) {
    const opciones = (actual) => `<option value="">— Elegir modelo —</option>` +
      opcionesPorMarca((state.opcionesSlot || []).filter(l => l.id === actual || !state.comparar.includes(l.id)), actual);
    $("#slots").innerHTML = Array.from({ length: MAX_CMP }, (_, i) => {
      const l = lista[i];
      if (!l) return `<div class="slot"><div class="slot__empty">Casilla ${i + 1}<br><small>Elige un modelo</small></div><select data-slot="${i}">${opciones("")}</select></div>`;
      return `
<div class="slot is-filled">
  <button class="slot__remove" data-toggle="${esc(l.id)}" aria-label="Quitar">✕</button>
  <div class="slot__media">${laptopSVG(l, { suffix: "s" })}</div>
  <div class="slot__name">${esc(l.modelo)}</div>
  <div class="muted" style="font-size:.85rem">${esc(l.marca)} · ${dinero(l.precio)} USD</div>
  <select data-slot="${i}">${opciones(l.id)}</select>
</div>`;
    }).join("");
  }

  function pintarPuntuaciones(lista) {
    const ejes = [["rendimiento", "Rendimiento"], ["pantalla", "Pantalla"], ["portabilidad", "Portabilidad"], ["valor", "Calidad/precio"]];
    const sc = lista.map(l => ({ l, s: puntuar(l) }));
    const mejor = Math.max(...sc.map(x => x.s.total));
    $("#scores").innerHTML = sc.map(({ l, s }) => `
<div class="score ${s.total === mejor ? "is-best" : ""}">
  <div class="score__name"><span>${esc(l.modelo)}</span><span class="score__total">${s.total.toFixed(1)}</span></div>
  ${ejes.map(([k, lab]) => `
  <div class="bar"><span>${lab}</span><div class="bar__track"><div class="bar__fill" data-w="${(s[k] * 10).toFixed(0)}"></div></div><span class="bar__val">${s[k].toFixed(1)}</span></div>`).join("")}
</div>`).join("");
    requestAnimationFrame(() => $$("#scores .bar__fill").forEach(f => (f.style.width = f.dataset.w + "%")));
  }

  function pintarRadar(lista) {
    const ejes = [["rendimiento", "Rendimiento"], ["pantalla", "Pantalla"], ["portabilidad", "Portabilidad"], ["valor", "Calidad/precio"]];
    const cx = 235, cy = 170, R = 112, n = ejes.length;
    const pt = (i, r) => { const a = -Math.PI / 2 + (i * 2 * Math.PI) / n; return [cx + r * Math.cos(a), cy + r * Math.sin(a)]; };
    let svg = "";
    [0.25, 0.5, 0.75, 1].forEach(f => { svg += `<polygon class="grid-line" points="${ejes.map((_, i) => pt(i, R * f).join(",")).join(" ")}"/>`; });
    ejes.forEach(([, lab], i) => {
      const [x, y] = pt(i, R), [lx, ly] = pt(i, R + 18);
      const anchor = Math.abs(lx - cx) < 1 ? "middle" : lx > cx ? "start" : "end";
      svg += `<line class="axis" x1="${cx}" y1="${cy}" x2="${x}" y2="${y}"/>`;
      svg += `<text class="label" x="${lx}" y="${ly}" text-anchor="${anchor}" dominant-baseline="middle">${lab}</text>`;
    });
    lista.forEach((l, k) => {
      const s = puntuar(l), c = COLORES[k % COLORES.length];
      const pts = ejes.map(([key], i) => pt(i, (R * s[key]) / 10));
      svg += `<polygon class="area" points="${pts.map(p => p.join(",")).join(" ")}" fill="${c}" stroke="${c}"/>`;
      pts.forEach(([x, y]) => { svg += `<circle cx="${x}" cy="${y}" r="3.5" fill="${c}"/>`; });
    });
    $("#radar").innerHTML = svg;
    $("#radarLegend").innerHTML = lista.map((l, k) =>
      `<div><i style="background:${COLORES[k % COLORES.length]}"></i>${esc(l.modelo)} <span class="muted">· ${puntuar(l).total.toFixed(1)}</span></div>`).join("");
  }

  function pintarTabla(lista) {
    const t = $("#cmpTable");
    t.classList.toggle("only-diff", state.soloDif);
    const head = `<thead><tr><th>Especificación</th>${lista.map(l =>
      `<th class="th-model">${esc(l.modelo)}<small>${esc(l.marca)} · ${dinero(l.precio)} USD</small></th>`).join("")}</tr></thead>`;
    const filas = SPECS.map(s => {
      if (s.grupo) return `<tr class="group"><td colspan="${lista.length + 1}">${s.grupo}</td></tr>`;
      const vals = lista.map(l => l[s.key]);
      const iguales = lista.length > 1 && vals.every(v => String(v) === String(vals[0]));
      let ganador = null;
      if (s.mejor && lista.length > 1 && !iguales) {
        const nums = vals.map(Number).filter(n => n > 0);   // 0 = dato no publicado por el fabricante
        if (nums.length > 1) ganador = s.mejor === "max" ? Math.max(...nums) : Math.min(...nums);
      }
      const fmt = s.fmt || (v => v);
      return `<tr class="${iguales ? "same" : ""}"><td>${s.label}</td>${vals.map(v =>
        `<td class="${ganador !== null && Number(v) === ganador ? "best" : ""}">${esc(fmt(v))}</td>`).join("")}</tr>`;
    }).join("");
    t.innerHTML = head + `<tbody>${filas}</tbody>`;
  }

  function pintarVeredicto(lista) {
    if (lista.length < 2) { $("#verdict").innerHTML = ""; return; }
    const sc = lista.map(l => ({ l, s: puntuar(l) }));
    const top = k => sc.reduce((a, b) => (b.s[k] > a.s[k] ? b : a)).l.modelo;
    const menor = campo => lista.reduce((a, b) => (Number(b[campo]) < Number(a[campo]) ? b : a)).modelo;
    $("#verdict").innerHTML = [
      ["🏆 Mejor en general", top("total")], ["🎮 Más rendimiento", top("rendimiento")],
      ["🖥️ Mejor pantalla", top("pantalla")], ["🧳 Más ligera", menor("peso")],
      ["💸 Más económica", menor("precio")], ["⚖️ Mejor calidad/precio", top("valor")]
    ].map(([k, v]) => `<div class="verdict__item"><span>${k}</span><strong>${esc(v)}</strong></div>`).join("");
  }

  async function pintarComparador() {
    const lista = await laptopsSeleccionadas();
    await cargarTodas();
    pintarSlots(lista);
    $("#cmpEmpty").hidden = lista.length > 0;
    $("#cmpContent").hidden = lista.length === 0;
    $("#cmpSoloDif").classList.toggle("is-on", state.soloDif);
    if (!lista.length) return;
    pintarPuntuaciones(lista);
    pintarRadar(lista);
    pintarTabla(lista);
    pintarVeredicto(lista);
  }

  // ===========================================================
  //  8. Detalle (modal, con enlace propio #/laptop/<id>)
  // ===========================================================
  async function abrirDetalle(id) {
    const modal = $("#modal");
    $("#modalBody").innerHTML = `<div class="detail__cargando"><span class="spin"></span> Cargando ficha…</div>`;
    modal.hidden = false;
    document.body.style.overflow = "hidden";
    let l;
    try { l = recordar((await API.detalle(id)).laptop); }
    catch (e) { $("#modalBody").innerHTML = `<div class="detail__cargando">${esc(e.message)}</div>`; return; }

    const s = puntuar(l), sel = state.comparar.includes(l.id);
    $("#modalBody").innerHTML = `
<div class="detail__hero" style="--tint:${esc(l.tema[0])}33">
  <div>${laptopSVG(l, { suffix: "m" })}${window.LAPTOP_PHOTOS?.[l.id] ? `<a class="photo-credit" href="${esc(window.LAPTOP_PHOTOS[l.id].source)}" target="_blank" rel="noopener noreferrer">Fotografía del fabricante ↗</a>${window.LAPTOP_PHOTOS[l.id].note ? `<p class="muted">${esc(window.LAPTOP_PHOTOS[l.id].note)}</p>` : ""}` : ''}</div>
  <div>
    <p class="eyebrow">${esc(l.marca)} · Serie ${esc(l.serie)} · ${l.lanzamiento}</p>
    <h2 id="modalTitle">${esc(l.modelo)}</h2>
    <p class="muted" style="margin-top:.6rem">${esc(l.cpu)} · ${esc(gpuCorta(l.gpu))} · ${numero(l.pantalla)}" ${esc(l.panel)} ${l.hz} Hz</p>
    <div style="margin-top:.6rem">${precioTarjeta(l, "Precio de referencia")}</div>
    ${lineaStock(l)}
    <div class="detail__actions">
      <button class="btn ${sel ? "btn--outline" : "btn--primary"}" data-toggle="${esc(l.id)}">${sel ? "Quitar de la comparación" : "Agregar a comparar"}</button>
      <a href="#/comparar" class="btn btn--ghost" data-close>Ir al comparador</a>
      ${botonCarrito(l, "")}
    </div>
  </div>
</div>
<div class="detail__hl">
  <div class="hl"><span class="hl__label">Puntuación</span><strong>${s.total.toFixed(1)} / 10</strong><span class="hl__sub">Rendimiento ${s.rendimiento.toFixed(1)} · Pantalla ${s.pantalla.toFixed(1)}</span></div>
  <div class="hl"><span class="hl__label">Procesador</span><strong>${esc(String(l.cpu).replace(/^(Intel|AMD) /, ""))}</strong><span class="hl__sub">${l.nucleos} núcleos · ${numero(l.turbo)} GHz · ${l.npu ? l.npu + " TOPS" : "sin NPU"}</span></div>
  <div class="hl"><span class="hl__label">Gráficos</span><strong>${esc(gpuCorta(l.gpu))}</strong><span class="hl__sub">${Number(l.vram) ? l.vram + " GB dedicados" : "Memoria compartida"}${Number(l.tgp) ? " · " + l.tgp + " W" : ""}</span></div>
  <div class="hl"><span class="hl__label">Diseño</span><strong>${Number(l.peso) ? Number(l.peso).toFixed(2).replace(".", ",") + " kg" : "Peso —"} · ${Number(l.grosor) ? numero(l.grosor) + " mm" : "grosor —"}</strong><span class="hl__sub">${esc(l.chasis)}</span></div>
</div>
<div class="detail__specs">
  <section><h3>Pantalla</h3><dl>
    <dt>Tamaño</dt><dd>${numero(l.pantalla)}"</dd><dt>Resolución</dt><dd>${esc(l.resolucion)}</dd><dt>Panel</dt><dd>${esc(l.panel)}</dd>
    <dt>Refresco</dt><dd>${l.hz} Hz</dd><dt>Brillo</dt><dd>${Number(l.brillo) ? l.brillo + " nits" : "No publicado"}</dd></dl></section>
  <section><h3>Memoria y almacenamiento</h3><dl>
    <dt>RAM</dt><dd>${l.ram} GB ${esc(l.ramTipo)}</dd>
    <dt>SSD</dt><dd>${Number(l.ssd) < 1 ? Math.round(l.ssd * 1024) + " GB" : numero(l.ssd) + " TB"} NVMe PCIe</dd>
    <dt>Sistema</dt><dd>${esc(l.so)}</dd></dl></section>
  <section><h3>Diseño</h3><dl>
    <dt>Chasis</dt><dd>${esc(l.chasis)}</dd><dt>Color</dt><dd>${esc(l.color)}</dd>
    <dt>Teclado</dt><dd>${esc(l.teclado)}</dd><dt>Refrigeración</dt><dd>${esc(l.refrigeracion)}</dd></dl></section>
  <section><h3>Conectividad y batería</h3><dl>
    <dt>Puertos</dt><dd>${esc(l.puertos)}</dd><dt>Inalámbrico</dt><dd>${esc(l.wifi)}</dd>
    <dt>Batería</dt><dd>${Number(l.bateria) ? numero(l.bateria) + " Wh" : "No publicada"}</dd></dl></section>
</div>`;
  }

  function cerrarModal() {
    $("#modal").hidden = true;
    document.body.style.overflow = "";
    if (location.hash.startsWith("#/laptop/")) location.hash = "#/" + state.vistaBase;
  }

  // ===========================================================
  //  9. Vista: administración (solo ADMIN)
  // ===========================================================
  async function pintarAdmin() {
    const t = $("#admTabla");
    t.innerHTML = `<tbody><tr><td class="detail__cargando"><span class="spin"></span> Cargando catálogo…</td></tr></tbody>`;
    let items;
    try { items = (await API.listar({ tam: 1000, orden: "marca" })).items.map(recordar); }
    catch (e) { t.innerHTML = `<tbody><tr><td>${esc(e.message)}</td></tr></tbody>`; return; }
    state.admItems = items;
    filtrarAdmin();
  }

  function filtrarAdmin() {
    const q = ($("#admBuscar").value || "").toLowerCase().trim();
    const items = (state.admItems || []).filter(l => !q || (l.marca + " " + l.modelo + " " + l.id).toLowerCase().includes(q));
    $("#admTabla").innerHTML = `
<thead><tr><th>Modelo</th><th>Marca</th><th>GPU</th><th>Precio</th><th>Año</th><th>Acciones</th></tr></thead>
<tbody>${items.map(l => `
<tr>
  <td><b>${esc(l.modelo)}</b><small class="muted"> ${esc(l.id)}</small></td>
  <td>${esc(l.marca)}</td><td>${esc(gpuCorta(l.gpu))}</td><td>${dinero(l.precio)}</td><td>${l.lanzamiento}</td>
  <td class="acciones">
    <button class="btn btn--ghost btn--sm" data-duplicar="${esc(l.id)}">Duplicar</button>
    <button class="btn btn--ghost btn--sm" data-editar="${esc(l.id)}">Editar</button>
    <button class="btn btn--ghost btn--sm btn--peligro" data-borrar="${esc(l.id)}">Eliminar</button>
  </td>
</tr>`).join("") || `<tr><td colspan="6" class="muted">Sin resultados.</td></tr>`}</tbody>`;
  }

  function abrirFormulario(laptop, copia = false) {
    const nueva = !laptop;
    state.admEditando = nueva || copia ? null : laptop.id;
    $("#admTitulo").textContent = copia ? "Nueva laptop desde copia" : nueva ? "Nueva laptop" : "Editar " + laptop.modelo;
    $("#admError").hidden = true;
    $("#admCampos").innerHTML = CAMPOS_ADMIN.map(([k, etiqueta, tipo, ancho]) => {
      const v = nueva ? (k === "temaA" ? "#f2c14e" : k === "temaB" ? "#0b1a3a" : k === "lanzamiento" ? 2026 : "") : laptop[k];
      const bloqueado = !nueva && !copia && k === "id" ? "readonly" : "";
      const paso = tipo === "number" ? ' step="any"' : "";
      return `<label class="campo campo--${ancho}"><span>${etiqueta}</span>
        <input name="${k}" type="${tipo}" value="${esc(v ?? "")}" ${bloqueado}${paso}></label>`;
    }).join("");
    $("#admDestacado").checked = !nueva && !!laptop.destacado;
    $("#modalAdmin").hidden = false;
    document.body.style.overflow = "hidden";
  }

  const cerrarFormulario = () => { $("#modalAdmin").hidden = true; document.body.style.overflow = ""; };

  async function guardarFormulario(e) {
    e.preventDefault();
    const datos = {};
    $$("#admCampos input").forEach(i => (datos[i.name] = i.value.trim()));
    datos.destacado = $("#admDestacado").checked ? "1" : "0";
    const btn = $("#admGuardar");
    btn.classList.add("is-loading");
    try {
      if (state.admEditando) { const { id, ...resto } = datos; await API.actualizar(state.admEditando, resto); aviso("Cambios guardados correctamente"); }
      else { await API.crear(datos); aviso("Laptop agregada al catálogo"); }
      cerrarFormulario();
      state.todas = null; state.opcionesSlot = null;
      state.filtros = await API.filtros();
      await cargarTodas();
      poblarFiltros();
      await pintarAdmin();
    } catch (err) {
      $("#admError").textContent = err.message;
      $("#admError").hidden = false;
    } finally {
      btn.classList.remove("is-loading");
    }
  }

  async function borrarLaptop(id) {
    const l = state.cache.get(id);
    if (!confirm(`¿Eliminar «${l ? l.modelo : id}» del catálogo?\n\nEsta acción no se puede deshacer.`)) return;
    try {
      await API.eliminar(id);
      aviso("Laptop eliminada");
      state.comparar = state.comparar.filter(x => x !== id);
      persistir();
      state.cache.delete(id); state.todas = null; state.opcionesSlot = null;
      state.filtros = await API.filtros(); await cargarTodas(); poblarFiltros();
      await pintarAdmin(); await pintarTray();
    } catch (e) { aviso(e.message, "error"); }
  }

  // ===========================================================
  //  10. Router: cambia de vista sin recargar la página
  // ===========================================================
  const VISTAS_TIENDA = ["carrito", "pedidos", "pedido", "inventario", "alertas"];   // pintadas por js/tienda.js
  const VISTAS = ["inicio", "catalogo", "comparar", "guia", "soporte", "admin", "empresa", "clientes", "panel", "campanas", "cobros", ...VISTAS_TIENDA];
  // El administrador solo ve páginas de gestión; el resto queda para los clientes.
  const VISTAS_ADMIN = ["panel", "clientes", "empresa", "admin", "inventario", "alertas", "campanas", "cobros"];
  const VISTAS_COMUNES = ["pedidos", "pedido"];
  const esAdmin = () => !!state.usuario && state.usuario.rol === "ADMIN";

  async function navegar() {
    const ruta = (location.hash || "#/inicio").replace(/^#\/?/, "");

    if (ruta.startsWith("laptop/")) {                 // enlace directo a una ficha
      const id = decodeURIComponent(ruta.slice(7));
      if ($("#modal").hidden) { mostrarVista(state.vistaBase); await abrirDetalle(id); }
      return;
    }
    if (!$("#modal").hidden) { $("#modal").hidden = true; document.body.style.overflow = ""; }

    const seccion = ruta.startsWith("pedido/") ? "pedido" : ruta.startsWith("carrito/") ? "carrito" : ruta;   // carrito/envio y carrito/pago son pasos del checkout
    const vista = VISTAS.includes(seccion) ? seccion : (esAdmin() ? "panel" : "inicio");
    if (VISTAS_ADMIN.includes(vista) && !esAdmin()) { location.hash = "#/inicio"; return; }
    if (esAdmin() && !VISTAS_ADMIN.includes(vista) && !VISTAS_COMUNES.includes(vista)) { location.hash = vista === "carrito" ? "#/pedidos" : "#/panel"; return; }
    state.vistaBase = vista === "pedido" ? "pedidos" : vista;
    mostrarVista(vista);

    if (VISTAS_TIENDA.includes(vista)) await window.Tienda.mostrar();
    else if (vista === "catalogo" && !state.catalogoIniciado) { state.catalogoIniciado = true; await cargarCatalogo(true); }
    else if (vista === "comparar") await pintarComparador();
    else if (vista === "admin") await pintarAdmin();
    else if (vista === "panel") await window.PanelAdmin.mostrar();
    else if (vista === "campanas") await window.CampanasAdmin.mostrar();
    else if (vista === "cobros") await window.PagosYape.mostrarAdmin();
    else if (vista === "inicio" && !state.destacadosIniciados) {
      state.destacadosIniciados = true;
      try {
        const r = await API.listar({ tam: 8, orden: "destacado" });
        $("#gridDestacados").innerHTML = r.items.map(recordar).map((l, i) => tarjeta(l, i)).join("");
        revelar($("#gridDestacados"));
      } catch { /* ignorar */ }
    }
  }

  function mostrarVista(vista) {
    state.vista = vista;
    $$(".view").forEach(v => {
      const activa = v.dataset.view === (VISTAS_TIENDA.includes(vista) ? "tienda" : vista);
      v.classList.toggle("is-active", activa);
      v.hidden = !activa;
    });
    $$("[data-nav]").forEach(a => a.classList.toggle("active", a.dataset.nav === (vista === "pedido" ? "pedidos" : vista)));
    window.scrollTo({ top: 0, behavior: "instant" });
    revelar($(`.view[data-view="${VISTAS_TIENDA.includes(vista) ? "tienda" : vista}"]`));
  }

  // ===========================================================
  //  Compra desde el catálogo (el carrito sigue en tienda.html)
  // ===========================================================
  const contarCarrito = items => { $("#badgeCarrito").textContent = items.reduce((a, p) => a + Number(p.cantidad), 0); };

  // ---- Black Friday: la campaña se activa o vence sola; al cambiar, se repintan los precios ----
  async function verOfertas() {
    limpiarControles();
    state.consulta.oferta = "1";
    state.catalogoIniciado = true;
    location.hash = "#/catalogo";
    marcarRapido();
    await cargarCatalogo(true);
  }
  function mostrarFiltroOferta() {
    const b = $('.qf[data-qf="bf"]');
    if (b) b.hidden = !window.BlackFriday?.activa();
  }
  document.addEventListener("blackfriday:cambio", async () => {
    mostrarFiltroOferta();
    if (!window.BlackFriday.activa() && state.consulta.oferta) state.consulta.oferta = "";
    if (state.catalogoIniciado) await cargarCatalogo(true);
    if (state.destacadosIniciados) {
      const r = await API.listar({ tam: 8, orden: "destacado" }).catch(() => null);
      if (r) { $("#gridDestacados").innerHTML = r.items.map(recordar).map((l, i) => tarjeta(l, i)).join(""); revelar($("#gridDestacados")); }
    }
  });

  async function cargarTienda() {
    try {
      const [stock, carrito] = await Promise.all([API.stock(), API.carrito()]);
      state.stock = Object.fromEntries(stock.items.map(p => [p.id, Number(p.stock)]));
      contarCarrito(carrito.items);
    } catch { /* El catálogo sigue disponible; el servidor valida las unidades al añadir. */ }
  }

  async function anadirAlCarrito(boton) {
    if (boton.disabled) return;
    boton.disabled = true;
    try {
      const id = boton.dataset.add;
      const actual = (await API.carrito()).items.find(p => p.id === id);
      await API.guardarCarrito(id, Number(actual?.cantidad || 0) + 1);
      contarCarrito((await API.carrito()).items);
      aviso("Laptop añadida. Abre Carrito para continuar.");
    } catch (err) { aviso(err.message, "error"); }
    finally { boton.disabled = false; }
  }

  // ===========================================================
  //  11. Eventos
  // ===========================================================
  document.addEventListener("click", async e => {
    if (e.target.closest("[data-bf-ver]")) { await verOfertas(); return; }
    const t = e.target.closest("[data-add],[data-toggle],[data-detail],[data-close],[data-close-admin],[data-marca],[data-quitar],[data-editar],[data-borrar],[data-duplicar]");
    if (!t) return;
    if (t.dataset.add)           await anadirAlCarrito(t);
    else if (t.dataset.toggle)   await alternarComparar(t.dataset.toggle);
    else if (t.dataset.detail)   { e.preventDefault(); location.hash = "#/laptop/" + encodeURIComponent(t.dataset.detail); }
    else if (t.hasAttribute("data-close"))       cerrarModal();
    else if (t.hasAttribute("data-close-admin")) cerrarFormulario();
    else if (t.dataset.editar)   abrirFormulario(state.cache.get(t.dataset.editar));
    else if (t.dataset.duplicar) {
      try {
        const res=await fetch('/api/laptops/prototipo?id='+encodeURIComponent(t.dataset.duplicar));
        const datos=await res.json(); if(!res.ok)throw new Error(datos.error || 'No se pudo copiar');
        const l=datos.laptop; l.temaA=l.tema[0];l.temaB=l.tema[1]; abrirFormulario(l,true);
      }catch(error){aviso(error.message,'error');}
    }
    else if (t.dataset.borrar)   await borrarLaptop(t.dataset.borrar);
    else if (t.dataset.marca) {
      state.consulta.marca = t.dataset.marca;
      $("#fMarca").value = t.dataset.marca;
      state.catalogoIniciado = true;
      location.hash = "#/catalogo";
      await cargarCatalogo(true);
    } else if (t.dataset.quitar) {
      const k = t.dataset.quitar;
      if (k === "todo") limpiarFiltros();
      else {
        state.consulta[k] = "";
        if (k === "q") $("#buscar").value = "";
        if (k === "precioMax") $("#fPrecio").value = $("#fPrecio").max, $("#fPrecioOut").textContent = dinero($("#fPrecio").max);
        const sel = { marca: "#fMarca", gpu: "#fGpu", pantalla: "#fPantalla", panel: "#fPanel", ramMin: "#fRam" }[k];
        if (sel) $(sel).value = "";
        if (k === "gaming") $("#fGaming").checked = false;
        marcarRapido();
        await cargarCatalogo(true);
      }
    }
  });

  document.addEventListener("keydown", e => {
    if (e.key !== "Escape") return;
    if (!$("#modalAdmin").hidden) cerrarFormulario();
    else if (!$("#modal").hidden) cerrarModal();
  });

  // --- filtros del catálogo (todos consultan al servidor) ---
  const aplicarFiltros = async () => {
    const c = state.consulta;
    c.marca = $("#fMarca").value; c.gpu = $("#fGpu").value;
    c.pantalla = $("#fPantalla").value; c.panel = $("#fPanel").value;
    c.orden = $("#fOrden").value;
    c.ramMin = $("#fRam").value; c.gaming = $("#fGaming").checked ? "1" : "";
    marcarRapido();
    const r = $("#fPrecio");
    c.precioMax = Number(r.value) >= Number(r.max) ? "" : r.value;
    await cargarCatalogo(true);
  };
  ["#fMarca", "#fGpu", "#fPantalla", "#fPanel", "#fOrden", "#fRam", "#fGaming"].forEach(s => $(s).addEventListener("change", aplicarFiltros));

  /** Filtros rápidos: atajos sobre los mismos parámetros que entiende la API. */
  function marcarRapido() {
    const c = state.consulta;
    const activo = c.oferta && !c.gaming && !c.ramMin && !c.panel && !c.precioMax && !c.marca && !c.gpu && !c.pantalla ? "bf"
      : c.gaming && !c.ramMin && !c.panel && !c.precioMax ? "gaming"
      : c.panel === "OLED" && !c.gaming && !c.ramMin && !c.precioMax ? "oled"
      : c.ramMin === "32" && !c.gaming && !c.panel && !c.precioMax ? "ram32"
      : String(c.precioMax) === "1000" && !c.gaming && !c.ramMin && !c.panel ? "economicas"
      : !c.gaming && !c.oferta && !c.ramMin && !c.panel && !c.precioMax && !c.marca && !c.gpu && !c.pantalla ? "todo" : "";
    $$(".qf").forEach(b => b.setAttribute("aria-pressed", String(b.dataset.qf === activo)));
  }
  $(".quick-filters")?.addEventListener("click", e => {
    const b = e.target.closest(".qf");
    if (!b) return;
    ["#fMarca", "#fGpu", "#fPantalla", "#fPanel", "#fRam"].forEach(s => ($(s).value = ""));
    $("#fGaming").checked = false;
    const r = $("#fPrecio"); r.value = r.max; $("#fPrecioOut").textContent = dinero(r.max);
    state.consulta.oferta = b.dataset.qf === "bf" ? "1" : "";
    if (b.dataset.qf === "gaming") $("#fGaming").checked = true;
    if (b.dataset.qf === "oled") $("#fPanel").value = "OLED";
    if (b.dataset.qf === "ram32") $("#fRam").value = "32";
    if (b.dataset.qf === "economicas") { r.value = Math.max(Number(r.min), 1000); $("#fPrecioOut").textContent = dinero(r.value); }
    aplicarFiltros();
  });
  const precioDebounced = debounce(aplicarFiltros, 350);
  $("#fPrecio").addEventListener("input", e => { $("#fPrecioOut").textContent = dinero(e.target.value); precioDebounced(); });

  function limpiarFiltros() {
    limpiarControles();
    cargarCatalogo(true);
  }
  function limpiarControles() {
    ["#fMarca", "#fGpu", "#fPantalla", "#fPanel"].forEach(s => ($(s).value = ""));
    $("#fOrden").value = "destacado";
    $("#fPrecio").value = $("#fPrecio").max;
    $("#fPrecioOut").textContent = dinero($("#fPrecio").max);
    $("#buscar").value = "";
    state.consulta = { q: "", marca: "", gpu: "", pantalla: "", panel: "", precioMax: "", ramMin: "", gaming: "", oferta: "", orden: "destacado" };
    $("#fRam").value = ""; $("#fGaming").checked = false; marcarRapido();
  }
  $("#fReset").addEventListener("click", limpiarFiltros);

  // --- búsqueda global (debounce de 300 ms contra la API) ---
  const buscarDebounced = debounce(async () => {
    state.catalogoIniciado = true;
    await cargarCatalogo(true);
    $("#buscarSpin").hidden = true;
  }, 300);
  $("#buscar").addEventListener("input", e => {
    state.consulta.q = e.target.value;
    $("#buscarSpin").hidden = false;
    if (state.vista !== "catalogo") location.hash = "#/catalogo";
    buscarDebounced();
  });

  // --- comparador ---
  $("#slots").addEventListener("change", async e => {
    const sel = e.target.closest("select[data-slot]");
    if (!sel) return;
    const i = +sel.dataset.slot;
    if (sel.value) state.comparar[i] = sel.value; else state.comparar.splice(i, 1);
    state.comparar = state.comparar.filter(Boolean).slice(0, MAX_CMP);
    persistir();
    await pintarTray();
    await pintarComparador();
  });
  $("#cmpSoloDif").addEventListener("click", () => { state.soloDif = !state.soloDif; pintarComparador(); });
  const limpiarCmp = async () => { state.comparar = []; persistir(); await pintarTray(); await pintarComparador(); $$(".card.is-selected").forEach(c => c.classList.remove("is-selected")); if (state.vista === "catalogo") cargarCatalogo(true); };
  $("#cmpLimpiar").addEventListener("click", limpiarCmp);
  $("#trayLimpiar").addEventListener("click", limpiarCmp);

  // --- administración ---
  $("#admNueva").addEventListener("click", () => abrirFormulario(null));
  $("#admBuscar").addEventListener("input", debounce(filtrarAdmin, 200));
  $("#admForm").addEventListener("submit", guardarFormulario);

  // --- tema y sesión ---
  const aplicarTema = t => { document.documentElement.dataset.theme = t; try { localStorage.setItem("gamelab.theme", t); } catch {} };
  try { const t = localStorage.getItem("gamelab.theme"); if (t) aplicarTema(t); } catch {}
  $("#btnTema").addEventListener("click", () => aplicarTema(document.documentElement.dataset.theme === "light" ? "dark" : "light"));
  $("#btnSalir").addEventListener("click", async () => { await API.salir().catch(() => {}); location.replace("/login.html"); });

  window.addEventListener("hashchange", navegar);

  // ===========================================================
  //  12. Arranque
  // ===========================================================
  /**
   * Carga una sola vez la lista completa (45 filas, ~30 KB) para dos cosas que necesitan
   * ver TODO el catálogo: los desplegables del comparador y el rango real del eje
   * "calidad/precio". El catálogo que se muestra en pantalla sigue paginándose en el servidor.
   */
  async function cargarTodas() {
    if (state.todas) return state.todas;
    try {
      state.todas = (await API.listar({ tam: 1000, orden: "marca" })).items.map(recordar);
      state.opcionesSlot = state.todas;
    } catch {
      state.todas = [];
    }
    return state.todas;
  }

  // Experiencias interactivas del perfil público. Ambas usan el catálogo actual;
  // no muestran FPS inventados ni intervienen en las herramientas del administrador.
  // Cuestionario "Encuentra tu misión": presupuesto + juegos + uso → top 3 con razones.
  // El uso elige el perfil base de js/puntuacion.js; los juegos fijan la gráfica mínima.
  const QUIZ_USO = { estudio: "estudiante", streaming: "creador", competitivo: "competitivo" };
  const QUIZ_JUEGOS = {
    ninguno: { gpuMin: 0, mezcla: 0 },
    ligeros: { gpuMin: 2, mezcla: 0.15, nombre: "juegos ligeros", gpuTexto: "una gráfica integrada moderna (Arc, Radeon 780M) o superior" },
    battle:  { gpuMin: 3.6, mezcla: 0.35, nombre: "battle royale", gpuTexto: "una RTX 4050 o superior" },
    aaa:     { gpuMin: 5.2, mezcla: 0.5, nombre: "juegos AAA", gpuTexto: "una RTX 5060 o superior" }
  };
  const decimal = (n, d = 1) => Number(n).toFixed(d).replace(".", ",");

  /** Frases cortas para los criterios que más suman en el perfil elegido. */
  const FRASES = {
    gpu: (l, c, j) => `${gpuCorta(l.gpu)}${j.gpuMin && c.nivelGpu >= j.gpuMin ? `: suficiente para ${j.nombre}` : ""}`,
    cpu: l => `Procesador ${String(l.cpu).replace(/^(Intel|AMD) /, "")}`,
    ram: l => `${l.ram} GB de RAM para tener muchas cosas abiertas`,
    ssd: l => `${ssdTexto(l.ssd)} de almacenamiento`,
    pantalla: l => `Pantalla ${l.panel} ${String(l.resolucion).replace(/ \(.*\)/, "")}`,
    refresco: l => `${l.hz} Hz: movimientos más fluidos`,
    autonomia: (l, c) => `Unas ${Math.round(c.horas)} h de batería estimadas`,
    peso: l => `Pesa ${decimal(l.peso, 2)} kg, fácil de llevar`,
    grosor: l => `Solo ${numero(l.grosor)} mm de grosor`,
    conectividad: l => `${String(l.wifi).split(" +")[0]}${/Thunderbolt|USB4/i.test(l.puertos) ? " y Thunderbolt/USB4" : ""}`,
    npu: l => `NPU de ${l.npu} TOPS para IA local`,
    precio: (l, c, j, limite) => (limite - l.precio >= 100 ? `Cuesta ${dinero(l.precio)}, te sobran ${dinero(limite - l.precio)}` : `Buen precio para lo que ofrece: ${dinero(l.precio)}`)
  };

  function respuestasQuiz() {
    const valor = n => ($(`#quiz input[name="${n}"]:checked`) || {}).value;
    return { limite: Number($("#missionBudget").value), uso: valor("uso") || "estudio", juegos: valor("juegos") || "ninguno" };
  }

  function evaluarQuiz(l, r) {
    const P = window.Puntuacion, j = QUIZ_JUEGOS[r.juegos];
    const base = P.perfil(l, QUIZ_USO[r.uso]);
    const c = base.criterios;
    // Si también juega, se mezcla con el perfil gamer (salvo en competitivo, que ya es gamer).
    let total = base.total, fallas = [...base.fallas];
    if (j.mezcla && r.uso !== "competitivo") {
      const g = P.perfil(l, "gamer", c);
      total = base.total * (1 - j.mezcla) + g.base * j.mezcla;
    }
    // Los juegos que pidió mandan: una gráfica insuficiente pesa más que los mínimos del perfil (×0,6).
    if (c.nivelGpu < j.gpuMin) { total *= 0.5; fallas.push(`para ${j.nombre} conviene ${j.gpuTexto}`); }
    const pesos = P.PERFILES[QUIZ_USO[r.uso]].pesos;
    const aporta = Object.keys(FRASES).map(k => [k, (pesos[k] + (k === "gpu" ? j.mezcla * 30 : 0)) * c[k]])
      .filter(([k]) => !(k === "autonomia" && !c.horas) && !(k === "grosor" && !Number(l.grosor)) && !(k === "peso" && !Number(l.peso)))
      .sort((a, b) => b[1] - a[1]).slice(0, 3).map(([k]) => FRASES[k](l, c, j, r.limite));
    return { l, total, fallas: [...new Set(fallas)], razones: aporta };
  }

  const limitar = (n, min, max) => Math.max(min, Math.min(max, Number(n) || min));
  const etiquetaModelo = l => `${l.marca} ${l.modelo}`;
  const linkComprar = l => botonCarrito(l);

  function pintarMisiones() {
    const salida = $("#missionResults");
    if (!salida) return;
    const r = respuestasQuiz();
    $("#missionBudgetOut").textContent = dinero(r.limite);
    const vistos = new Set(), lista = [];
    // Mejor puntaje primero; se salta variantes del mismo modelo (mismo nombre antes de " · ").
    for (const x of state.todas.filter(l => Number(l.precio) <= r.limite).map(l => evaluarQuiz(l, r)).sort((a, b) => b.total - a.total)) {
      const familia = `${x.l.marca} ${String(x.l.modelo).split(" · ")[0]}`;
      if (vistos.has(familia)) continue;
      vistos.add(familia); lista.push(x);
      if (lista.length === 3) break;
    }
    if (!lista.length) { salida.innerHTML = `<p class="lab-empty">No encontramos modelos dentro de ese presupuesto. Súbelo un poco para ampliar la búsqueda.</p>`; return; }
    salida.innerHTML = lista.map(({ l, total, razones, fallas }, i) => `<article class="lab-pick"><div class="lab-pick__photo">${laptopSVG(l)}</div><span class="lab-pick__rank">${["MEJOR AJUSTE","ALTERNATIVA","OTRA OPCIÓN"][i]}</span><h5><a href="#/laptop/${encodeURIComponent(l.id)}">${esc(etiquetaModelo(l))}</a></h5><b class="lab-pick__price">${dinero(l.precio)} <small>USD</small></b><br><span class="lab-pick__fit">Ajuste ${Math.round(limitar(total, 0, 10) * 10)}%</span><ul class="lab-pick__why">${razones.map(t => `<li>${esc(t)}</li>`).join("")}</ul>${fallas.length ? `<p class="lab-pick__warn">Ojo: ${esc(fallas.join("; "))}.</p>` : ""}${linkComprar(l)}</article>`).join("");
  }

  function llenarDuelo() {
    const a = $("#duelA"), b = $("#duelB");
    if (!a || !b || !state.todas.length) return;
    const opciones = opcionesPorMarca(state.todas);
    a.innerHTML = opciones; b.innerHTML = opciones;
    const primera = state.todas.find(l => l.id === "asus-rog-strix-scar-18") || state.todas[0];
    const segunda = state.todas.find(l => l.id === "msi-stealth-16-ai") || state.todas.find(l => l.id !== primera.id) || state.todas[0];
    a.value = primera.id; b.value = segunda.id;
    pintarDuelo();
  }

  function pintarDuelo() {
    const salida = $("#duelResults");
    if (!salida) return;
    const a = state.todas.find(l => l.id === $("#duelA").value), b = state.todas.find(l => l.id === $("#duelB").value);
    if (!a || !b) { salida.innerHTML = `<p class="lab-empty">Elige dos equipos diferentes del catálogo.</p>`; return; }
    const pa = puntuar(a), pb = puntuar(b);
    const filas = [["Rendimiento",pa.rendimiento,pb.rendimiento],["Pantalla",pa.pantalla,pb.pantalla],["Portabilidad",pa.portabilidad,pb.portabilidad],["Calidad / precio",pa.valor,pb.valor]];
    const winsA = filas.filter(([,x,y]) => x > y + .05).length, winsB = filas.filter(([,x,y]) => y > x + .05).length;
    salida.innerHTML = filas.map(([nombre,x,y]) => `<div class="duel-row"><span class="${x>y?"winner":""}">${x.toFixed(1)}/10</span><div><div class="duel-row__label">${nombre}</div><div class="duel-bar" aria-hidden="true">${Array.from({length:10},(_,i)=>`<i class="${i<Math.round(x)?"on":""}"></i>`).join("")}</div><div class="duel-bar" aria-hidden="true">${Array.from({length:10},(_,i)=>`<i class="${i<Math.round(y)?"on":""}"></i>`).join("")}</div></div><span class="${y>x?"winner":""}">${y.toFixed(1)}/10</span></div>`).join("") + `<div class="duel-verdict">${winsA===winsB?"Un duelo muy parejo.":`Ventaja en más categorías para <strong>${esc(winsA>winsB?etiquetaModelo(a):etiquetaModelo(b))}</strong>.`} <span>${esc(etiquetaModelo(a))} ${dinero(a.precio)} · ${esc(etiquetaModelo(b))} ${dinero(b.precio)}</span></div>`;
  }


  $("#missionBudget").addEventListener("input", pintarMisiones);
  $("#quiz").addEventListener("change", pintarMisiones);
  $("#quiz").addEventListener("submit", e => e.preventDefault());   // antes era onsubmit inline (bloqueado por la CSP)
  $("#duelA").addEventListener("change", pintarDuelo);
  $("#duelB").addEventListener("change", pintarDuelo);

  try {
    const me = await API.me();
    state.usuario = me.usuario;
  } catch { location.replace("/login.html"); return; }
  // El vendedor tiene su propia página: aquí no ve ni la tienda del cliente ni las vistas de admin.
  if (state.usuario.rol === "VENDEDOR") { location.replace("/vendedor.html"); return; }

  $("#userName").textContent = state.usuario.nombre;
  $("#userName").title = `${state.usuario.usuario} · ${state.usuario.rol}`;
  $("#userAvatar").textContent = (state.usuario.nombre.trim()[0] || "?").toUpperCase();
  if (state.usuario.rol === "ADMIN") {
    $$(".solo-admin").forEach(a => (a.hidden = false));
    $$(".no-admin").forEach(el => (el.hidden = true));
    $("#logoInicio").href = "#/panel";
    window.PagosYape?.vigilar();   // insignia «Cobros Yape» con los pagos por verificar
    $(".subnav__title").textContent = "Panel de administración";
    state.vistaBase = "admin";
  }
  else $$(".solo-cliente").forEach(el => (el.hidden = false));

  // Portada neutral: foto real sin marca visible, para no promocionar a ningún fabricante.
  $("#heroVisual").innerHTML = `<span class="product-photo product-photo--generica"><img src="img/laptop-portada.png" alt="Laptop gaming con fondo de ondas doradas" width="696" height="489" fetchpriority="high"></span>`;

  try {
    state.filtros = await API.filtros();
    poblarFiltros();
    await cargarTodas();
    $("#brandStrip").innerHTML = (state.filtros.marcas || []).map(m => `<button class="brand-link" data-marca="${esc(m.valor)}">${esc(m.valor)}<span>${m.n}</span></button>`).join('');
  } catch (e) { aviso("No se pudieron cargar los filtros: " + e.message, "error"); }

  if (state.usuario.rol !== "ADMIN") {
    await window.BlackFriday?.cargar();   // antes de pintar tarjetas: así salen con su precio de oferta
    mostrarFiltroOferta();
    await cargarTienda();
    pintarMisiones();
    llenarDuelo();
  }

  await window.Tienda.iniciar(state.usuario);
  await pintarTray();
  await navegar();
  revelar();
})();
