/* ===== Puesto de trabajo del VENDEDOR =====
   Secciones: Inicio · Nueva venta · Cotizaciones · Comparar · Pedidos · Clientes · Stock · Mi cuenta · Permisos.
   Todo dato sale del servidor (/api/ventas, /api/tienda, /api/laptops, /api/cuenta).
   Lo que el vendedor puede o no hacer lo decide el servidor con el decorador ConRol;
   esta página solo muestra la respuesta. */
(() => {
  "use strict";
  const $ = s => document.querySelector(s);
  const $$ = s => [...document.querySelectorAll(s)];
  const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const dinero = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "USD" }).format(Number(n) || 0);
  const ESTADOS = { PENDIENTE: "Pendiente", POR_VERIFICAR: "Pago por verificar", CONFIRMADO: "Confirmado", PREPARANDO: "Preparando", ENVIADO: "Enviado", LISTO_RECOJO: "Listo para recoger", ENTREGADO: "Entregado", CANCELADO: "Cancelado" };
  const estadoTexto = s => ESTADOS[s] || String(s ?? "").replaceAll("_", " ").toLowerCase();
  const METODOS = { TARJETA: "Tarjeta", QR: "Pago con QR", YAPE: "Yape", PLIN: "Plin", TRANSFERENCIA: "Transferencia", EFECTIVO: "Efectivo" };
  const PAGOS = { PENDIENTE: "Pendiente", POR_VERIFICAR: "Por verificar", APROBADO: "Aprobado", RECHAZADO: "Rechazado", APROBADO_PRUEBA: "Aprobado (prueba)", CONTRA_ENTREGA: "Se paga al recibir", COBRADO_PRUEBA: "Cobrado al entregar (prueba)", CANCELADO: "Cancelado" };
  const badge = e => `<span class="shop-badge vend-estado--${esc(e)}">${esc(estadoTexto(e))}</span>`;
  /** GL-000123; los pedidos sin número (o solo con id) muestran el inicio del id. */
  const codigoPedido = p => (typeof p === "object" && p.numero) || String(typeof p === "object" ? p.id : p).slice(0, 8).toUpperCase();
  const codigoCot = id => "COT-" + String(id).padStart(6, "0");
  const fechaCorta = s => s ? String(s).slice(0, 16) : "";

  let yo = null, productos = [], stockMinimo = 2, version = 0, ocupado = false, relojInicio = null;

  const estado = msg => { $("#vendEstado").textContent = msg; };

  // =========================================================
  //  Comunicación con el servidor
  // =========================================================
  /** Devuelve { estado, datos } sin lanzar error: Permisos necesita ver el 403 tal cual. */
  async function llamar(url, opciones = {}) {
    const res = await fetch(url, opciones);
    if (res.status === 401) { location.replace("/vendedor-login.html"); throw new Error("Tu sesión terminó. Vuelve a ingresar."); }
    const tipo = res.headers.get("Content-Type") || "";
    const datos = tipo.includes("json") ? await res.json().catch(() => ({})) : { ok: res.ok };
    return { estado: res.status, datos };
  }
  async function api(url, opciones) {
    const { estado: codigo, datos } = await llamar(url, opciones);
    if (codigo >= 400 || datos.ok === false) { const e = new Error(datos.error || "Error " + codigo); e.codigo = codigo; throw e; }
    return datos;
  }
  const formulario = (campos, metodo = "POST") => ({
    method: metodo, headers: { "Content-Type": "application/x-www-form-urlencoded" }, body: new URLSearchParams(campos),
  });
  const enviar = (url, campos, metodo) => api(url, formulario(campos, metodo));

  /** Estados de cada bloque: cargando, vacío y error con reintento. */
  const cargando = (el, texto = "Cargando…") => { $(el).innerHTML = `<div class="shop-loading" role="status"><span class="shop-loading__dot" aria-hidden="true"></span>${esc(texto)}</div>`; };
  const vacio = (titulo, texto = "", accion = "") => `<div class="shop-empty vend-vacio"><span class="shop-empty__icon" aria-hidden="true">◇</span><h2>${esc(titulo)}</h2>${texto ? `<p class="muted">${esc(texto)}</p>` : ""}${accion}</div>`;
  const fallo = (el, msg) => { $(el).innerHTML = `<div class="shop-empty vend-vacio vend-vacio--error"><h2>No pudimos cargar esta sección</h2><p class="muted">${esc(msg)}</p><button class="btn btn--ghost" type="button" data-recargar>Volver a intentar</button></div>`; };

  async function cargarProductos(forzar = false) {
    if (productos.length && !forzar) return productos;
    const d = await api("/api/tienda/catalogo");
    productos = d.items.map(p => ({ ...p, stock: Number(p.stock), precio: Number(p.precio), lista: Number(p.precio_lista || p.precio), descuento: Number(p.descuento || 0) }));
    return productos;
  }
  // Black Friday: /api/tienda/catalogo ya trae el precio de oferta (DECORATOR en el servidor) y el de lista.
  const oferta = p => p.descuento > 0 && p.lista > p.precio;
  const precioCon = p => oferta(p) ? `<s class="bf-tachado">${dinero(p.lista)}</s>${dinero(p.precio)}` : dinero(p.precio);
  const insigniaBf = p => oferta(p) ? `<span class="bf-linea">Black Friday −${p.descuento} %</span>` : "";
  const producto = id => productos.find(p => p.id === id);

  // =========================================================
  //  INICIO / RESUMEN
  // =========================================================
  async function pintarInicio(v) {
    const ahora = new Date();
    $("#saludoFecha").textContent = ahora.toLocaleDateString("es-PE", { weekday: "long", day: "numeric", month: "long" });
    $("#saludo").textContent = `Hola, ${yo.nombre}`;
    if (!$("#resumen").children.length) cargando("#resumen", "Calculando el resumen del día…");
    const d = await api("/api/ventas/resumen");
    if (v !== version) return;
    stockMinimo = d.stockMinimo;
    const n = e => Number((d.porEstado.find(x => x.estado === e) || {}).n || 0);
    const tarjeta = (titulo, valor, detalle, clase = "", enlace = "") =>
      `<${enlace ? `a href="${enlace}"` : "div"} class="vend-kpi ${clase}"><small>${esc(titulo)}</small><strong>${valor}</strong><span>${esc(detalle)}</span></${enlace ? "a" : "div"}>`;
    const total = d.porEstado.reduce((s, x) => s + Number(x.n), 0) || 1;
    window.dispatchEvent(new CustomEvent("gamelab:resumen", { detail: d }));   // la mascota reusa estos datos
    $("#resumen").innerHTML = `
      <div class="vend-kpis">
        ${tarjeta("Ventas de hoy (tienda)", esc(d.hoy.n), dinero(d.hoy.monto), "vend-kpi--oro", "#/pedidos")}
        ${tarjeta("Mis ventas de hoy", esc(d.misVentasHoy.n), dinero(d.misVentasHoy.monto), "", "#/pedidos")}
        ${tarjeta("Por atender", n("CONFIRMADO") + n("PREPARANDO"), "confirmados o en preparación", n("CONFIRMADO") + n("PREPARANDO") ? "vend-kpi--alerta" : "", "#/pedidos")}
        ${tarjeta("Stock bajo", esc(d.totalStockBajo), `modelos con ${d.stockMinimo} unidades o menos`, Number(d.totalStockBajo) ? "vend-kpi--alerta" : "", "#/stock")}
        ${tarjeta("Ventas del mes", esc(d.mes.n), dinero(d.mes.monto))}
      </div>
      <div class="vend-dos vend-dos--semana">
        ${panelSemana(d.semana || [])}
        ${panelMasVendidos(d.masVendidos || [])}
      </div>
      <div class="vend-dos">
        <div class="shop-panel">
          <h2>Pedidos por estado</h2>
          ${d.porEstado.length ? `<ul class="vend-barras">${d.porEstado.map(x => `<li><span>${esc(estadoTexto(x.estado))}</span><i style="--p:${(Number(x.n) / total * 100).toFixed(1)}%"></i><b>${esc(x.n)}</b></li>`).join("")}</ul>` : '<p class="muted">Todavía no hay pedidos.</p>'}
        </div>
        <div class="shop-panel">
          <h2>Pedidos por atender</h2>
          ${d.porAtender.length ? `<ul class="vend-lista">${d.porAtender.map(p => `<li><a href="#/pedido/${encodeURIComponent(p.id)}"><b>${codigoPedido(p)}</b> ${esc(p.nombre)}</a>${badge(p.estado)}</li>`).join("")}</ul>` : '<p class="muted">Nada pendiente. ¡Todo al día!</p>'}
        </div>
        <div class="shop-panel">
          <h2>Mis últimas ventas</h2>
          ${d.ultimasMias.length ? `<ul class="vend-lista">${d.ultimasMias.map(p => `<li><a href="#/pedido/${encodeURIComponent(p.id)}"><b>${codigoPedido(p)}</b> ${esc(p.nombre)} · ${dinero(p.total)}</a>${badge(p.estado)}</li>`).join("")}</ul>` : `<p class="muted">Aún no registras ventas.</p><a class="btn btn--ghost" href="#/venta">Registrar la primera</a>`}
        </div>
        <div class="shop-panel">
          <h2>Stock bajo</h2>
          ${d.stockBajo.length ? `<ul class="vend-lista">${d.stockBajo.map(p => `<li><span>${esc(p.marca)} ${esc(p.modelo)}</span><span class="vend-unidades ${Number(p.stock) === 0 ? "is-agotado" : "is-bajo"}">${Number(p.stock) === 0 ? "Agotado" : esc(p.stock) + " u."}</span></li>`).join("")}</ul>` : `<p class="muted">Ningún modelo está por debajo de ${d.stockMinimo} unidades.</p>`}
        </div>
      </div>`;
  }

  /** Barras de los últimos 7 días (monto vendido por la tienda); los días sin ventas valen 0. */
  function panelSemana(filas) {
    const porDia = Object.fromEntries(filas.map(f => [f.dia, f]));
    const dias = [...Array(7)].map((_, i) => {
      const f = new Date(); f.setDate(f.getDate() - 6 + i);
      const clave = `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, "0")}-${String(f.getDate()).padStart(2, "0")}`;
      const x = porDia[clave] || {};
      return { etiqueta: i === 6 ? "Hoy" : f.toLocaleDateString("es-PE", { weekday: "short" }).replace(".", ""), n: Number(x.n || 0), monto: Number(x.monto || 0), hoy: i === 6 };
    });
    const max = Math.max(...dias.map(x => x.monto), 1);
    const suma = dias.reduce((s, x) => s + x.monto, 0), ventas = dias.reduce((s, x) => s + x.n, 0);
    return `<div class="shop-panel vend-semana">
      <div class="vend-panel-titulo"><h2>Ventas de la semana</h2><span class="muted">${esc(ventas)} ${ventas === 1 ? "venta" : "ventas"} · ${dinero(suma)}</span></div>
      <ol class="vend-semana__barras" aria-label="Monto vendido por día, últimos 7 días">
        ${dias.map(x => `<li class="${x.hoy ? "is-hoy" : ""}${x.monto ? "" : " is-cero"}" title="${esc(x.etiqueta)}: ${x.n} ${x.n === 1 ? "venta" : "ventas"} · ${dinero(x.monto)}">
          <span class="vend-semana__valor">${x.monto ? dinero(x.monto).replace(/\.00$/, "") : "—"}</span>
          <i style="--h:${(x.monto / max * 100).toFixed(1)}%"></i>
          <span class="vend-semana__dia">${esc(x.etiqueta)}</span></li>`).join("")}
      </ol>
    </div>`;
  }

  /** Los 5 modelos con más unidades vendidas en los últimos 30 días, con su foto. */
  function panelMasVendidos(lista) {
    const max = Math.max(...lista.map(p => Number(p.unidades)), 1);
    return `<div class="shop-panel vend-top">
      <div class="vend-panel-titulo"><h2>Más vendidos</h2><span class="muted">últimos 30 días</span></div>
      ${lista.length ? `<ol class="vend-top__lista">${lista.map((p, i) => {
        const foto = window.LAPTOP_PHOTOS?.[p.id];
        const nombre = p.modelo.toLowerCase().startsWith(String(p.marca).toLowerCase()) ? p.modelo : `${p.marca} ${p.modelo}`;
        return `<li><span class="vend-top__pos">${i + 1}</span>
          <span class="vend-top__foto">${foto ? `<img src="${esc(foto.src)}" alt="" loading="lazy" decoding="async">` : ""}</span>
          <span class="vend-top__info"><b>${esc(nombre)}</b><i style="--p:${(Number(p.unidades) / max * 100).toFixed(1)}%"></i></span>
          <span class="vend-top__n"><strong>${esc(p.unidades)}</strong> u.</span></li>`;
      }).join("")}</ol>` : `<p class="muted">Aún no hay ventas este mes. Los modelos que más salgan aparecerán aquí con su foto.</p>`}
    </div>`;
  }

  // =========================================================
  //  ALTA DE CLIENTE (se usa en Nueva venta y en Clientes)
  // =========================================================
  /**
   * Formulario para registrar un cliente. El DNI se verifica en el servidor (Strategy VerificadorDni:
   * RENIEC o SIMULACIÓN rotulada) y los nombres salen de esa verificación.
   */
  function formularioCliente(contenedor, dniInicial, alCrear) {
    contenedor.innerHTML = `
      <form class="vend-cliente-form" novalidate>
        <h3>Registrar cliente</h3>
        <div class="vend-dni">
          <label>DNI<input name="dni" inputmode="numeric" maxlength="8" pattern="[0-9]{8}" placeholder="8 dígitos" required value="${esc(dniInicial || "")}"></label>
          <button type="button" class="btn btn--ghost" data-verificar>Verificar DNI</button>
        </div>
        <p class="vend-verificacion" hidden></p>
        <div class="vend-fila2">
          <label>Nombres (según DNI)<input name="nombres" readonly placeholder="Se completa al verificar"></label>
          <label>Apellidos (según DNI)<input name="apellidos" readonly placeholder="Se completa al verificar"></label>
        </div>
        <div class="vend-fila2">
          <label>Teléfono<input name="telefono" inputmode="numeric" maxlength="9" pattern="[0-9]{9}" placeholder="9 dígitos" required></label>
          <label>Correo<input name="correo" type="email" maxlength="150" placeholder="cliente@correo.com" required></label>
        </div>
        <label>Dirección (opcional)<input name="direccion" maxlength="200" placeholder="Av., número, distrito"></label>
        <p class="vend-error" role="alert" hidden></p>
        <div class="shop-actions"><button type="submit" class="btn btn--primary" disabled>Guardar cliente</button><button type="button" class="btn btn--ghost" data-cancelar>Cancelar</button></div>
      </form>`;
    const f = contenedor.querySelector("form"), err = f.querySelector(".vend-error"), guardar = f.querySelector("[type=submit]");
    const verif = f.querySelector(".vend-verificacion");
    let verificado = "";
    const mostrarError = m => { err.textContent = m; err.hidden = !m; };
    f.dni.addEventListener("input", () => {
      f.dni.value = f.dni.value.replace(/\D/g, "").slice(0, 8);
      if (f.dni.value !== verificado) { verificado = ""; f.nombres.value = f.apellidos.value = ""; verif.hidden = true; guardar.disabled = true; }
    });
    f.telefono.addEventListener("input", () => { f.telefono.value = f.telefono.value.replace(/\D/g, "").slice(0, 9); });
    f.querySelector("[data-cancelar]").addEventListener("click", () => { contenedor.innerHTML = ""; });
    f.querySelector("[data-verificar]").addEventListener("click", async e => {
      mostrarError("");
      if (!/^[0-9]{8}$/.test(f.dni.value)) { mostrarError("El DNI debe tener exactamente 8 dígitos."); f.dni.focus(); return; }
      e.target.disabled = true; e.target.textContent = "Verificando…";
      try {
        const d = await enviar("/api/ventas/clientes/dni", { dni: f.dni.value });
        verificado = f.dni.value;
        f.nombres.value = d.nombres; f.apellidos.value = d.apellidos;
        verif.className = "vend-verificacion " + (d.simulada ? "is-simulada" : "is-real");
        verif.innerHTML = d.simulada ? "<strong>SIMULACIÓN — verificación de prueba.</strong> Datos ficticios; no se consultó RENIEC." : "✓ Verificado con <strong>RENIEC (Decolecta)</strong>.";
        verif.hidden = false;
        guardar.disabled = false;
        f.telefono.focus();
      } catch (x) { mostrarError(x.message); }
      finally { e.target.disabled = false; e.target.textContent = "Verificar DNI"; }
    });
    f.addEventListener("submit", async e => {
      e.preventDefault();
      mostrarError("");
      if (!verificado) { mostrarError("Primero verifica el DNI."); return; }
      if (!/^[0-9]{9}$/.test(f.telefono.value)) { mostrarError("El teléfono debe tener 9 dígitos."); f.telefono.focus(); return; }
      if (!f.correo.checkValidity()) { mostrarError("Escribe un correo válido."); f.correo.focus(); return; }
      guardar.disabled = true;
      try {
        await enviar("/api/ventas/clientes", { dni: verificado, telefono: f.telefono.value, correo: f.correo.value.trim(), direccion: f.direccion.value.trim() });
        estado(`Cliente con DNI ${verificado} registrado.`);
        alCrear(verificado);
      } catch (x) { mostrarError(x.message); guardar.disabled = false; }
    });
    (dniInicial ? f.querySelector("[data-verificar]") : f.dni).focus();
  }

  // =========================================================
  //  NUEVA VENTA
  // =========================================================
  const venta = { cliente: null, items: new Map(), clave: crypto.randomUUID(), dniPendiente: "" };

  function pintarVentaCliente() {
    const caja = $("#ventaCliente");
    if (venta.cliente) {
      const c = venta.cliente;
      caja.innerHTML = `<h2><span class="vend-num">2</span> Cliente</h2>
        <div class="vend-cliente"><div><strong>${esc(c.nombres)} ${esc(c.apellidos)}</strong><br><span class="muted">DNI ${esc(c.dni)} · ${esc(c.telefono || "sin teléfono")} · ${esc(c.correo)}</span></div>
        <button type="button" class="btn btn--ghost" data-cambiar-cliente>Cambiar</button></div>
        ${/^[0-9]{9}$/.test(c.telefono || "") ? "" : `<label>Teléfono del cliente <small class="muted">(se registró en la web sin teléfono; se guardará en su ficha)</small><input id="ventaTelefonoCliente" inputmode="numeric" maxlength="9" pattern="[0-9]{9}" placeholder="9 dígitos" autocomplete="off"></label>`}`;
      const tel = $("#ventaTelefonoCliente");
      if (tel) tel.addEventListener("input", () => { tel.value = tel.value.replace(/\D/g, "").slice(0, 9); });
      return;
    }
    caja.innerHTML = `<h2><span class="vend-num">2</span> Cliente</h2>
      <form class="vend-dni vend-dni--grande" id="ventaBuscarCliente" novalidate>
        <label>DNI del cliente<input name="dni" inputmode="numeric" maxlength="8" pattern="[0-9]{8}" placeholder="8 dígitos" required autocomplete="off"></label>
        <button class="btn btn--primary" type="submit">Buscar</button>
      </form>
      <p class="vend-error" id="ventaClienteError" role="alert" hidden></p>
      <details class="vend-por-nombre">
        <summary>¿No tiene el DNI a la mano? Búscalo por su nombre</summary>
        <label class="vend-sr" for="ventaClienteNombre">Nombre o apellido del cliente</label>
        <input id="ventaClienteNombre" type="search" maxlength="60" placeholder="Nombre o apellido (clientes ya registrados)" autocomplete="off">
        <div id="ventaClienteLista" class="vend-sugerencias"></div>
      </details>
      <p class="vend-nota">¿Solo pregunta precios? No hace falta el DNI: usa <b>«Imprimir precios»</b> en la venta actual. Para vender o guardar una cotización sí se pide, porque la boleta de más de S/ 700 lleva el DNI del comprador.</p>
      <div id="ventaAlta"></div>`;
    const f = $("#ventaBuscarCliente");
    f.dni.addEventListener("input", () => { f.dni.value = f.dni.value.replace(/\D/g, "").slice(0, 8); });
    f.addEventListener("submit", e => { e.preventDefault(); buscarClienteVenta(f.dni.value); });
    let espera = null;
    $("#ventaClienteNombre").addEventListener("input", e => { clearTimeout(espera); espera = setTimeout(() => clientesPorNombre(e.target.value.trim()), 300); });
  }

  /** Búsqueda de apoyo cuando el cliente ya está registrado pero no recuerda su DNI. */
  async function clientesPorNombre(q) {
    const caja = $("#ventaClienteLista");
    if (!caja) return;
    if (q.length < 3) { caja.innerHTML = q ? '<p class="muted">Escribe al menos 3 letras.</p>' : ""; return; }
    try {
      const d = await api("/api/ventas/clientes?q=" + encodeURIComponent(q));
      caja.innerHTML = d.items.length ? d.items.slice(0, 6).map(c => `<button type="button" class="vend-sugerencia vend-sugerencia--cliente" data-elegir-cliente="${esc(c.dni)}"><span>${esc(c.nombres)} ${esc(c.apellidos)}<small>DNI ${esc(c.dni)}</small></span><b>Elegir</b></button>`).join("")
        : '<p class="muted">Nadie registrado con ese nombre. Pídele el DNI para registrarlo.</p>';
    } catch (e) { caja.innerHTML = `<p class="vend-error">${esc(e.message)}</p>`; }
  }

  async function buscarClienteVenta(dni) {
    const err = $("#ventaClienteError");
    err.hidden = true;
    if (!/^[0-9]{8}$/.test(dni)) { err.textContent = "El DNI debe tener exactamente 8 dígitos, solo números."; err.hidden = false; return; }
    try {
      const d = await api("/api/ventas/cliente?dni=" + dni);
      venta.cliente = d.cliente;
      pintarVentaCliente();
      prellenarDomicilio();
      totalVenta();
    } catch (e) {
      if (e.codigo !== 404) { err.textContent = e.message; err.hidden = false; return; }
      err.innerHTML = `No hay ningún cliente con DNI <b>${esc(dni)}</b>. Regístralo para continuar.`;
      err.hidden = false;
      formularioCliente($("#ventaAlta"), dni, nuevo => { $("#ventaAlta").innerHTML = ""; buscarClienteVenta(nuevo); });
    }
  }

  function prellenarDomicilio() {
    const f = $("#ventaPago");
    if (venta.cliente && !f.direccion.value) f.direccion.value = venta.cliente.direccion || "";
  }

  // ---------- Catálogo visual del mostrador ----------
  // Las fichas técnicas (/api/laptops) se cruzan con el stock (/api/tienda/catalogo) para filtrar
  // con un toque: uso, marca, precio, pantalla y gráfica. El texto queda como ayuda opcional.
  let fichas = null;
  const FILTROS_VACIOS = { uso: "", marca: "", precio: "", pantalla: "", gpu: "", q: "", orden: "recomendado", agotadas: false };
  const filtros = { ...FILTROS_VACIOS };
  const POR_PAGINA = 24;
  let mostrar = POR_PAGINA;

  const USOS = [["gaming", "🎮 Gaming"], ["estudio", "📚 Estudio"], ["trabajo", "💼 Trabajo y diseño"]];
  const PRECIOS = [["0-700", "Hasta $700"], ["700-1200", "$700 – 1 200"], ["1200-2000", "$1 200 – 2 000"], ["2000-3000", "$2 000 – 3 000"], ["3000-99999", "Más de $3 000"]];
  const PANTALLAS = [["chica", "13–14\" (liviana)"], ["media", "15–16\""], ["grande", "17–18\" (grande)"]];
  const GPUS = [["integrada", "Integrada (oficina)"], ["basica", "RTX 3050 · 4050 · 5050"], ["media", "RTX 4060 · 5060"], ["alta", "RTX 4070 · 5070"], ["tope", "RTX 5080 · 5090"], ["pro", "RTX PRO (3D)"]];
  const ORDENES = [["recomendado", "Recomendadas primero"], ["precio-asc", "Precio: menor a mayor"], ["precio-desc", "Precio: mayor a menor"], ["rendimiento", "Más potentes"], ["liviana", "Más livianas"]];

  function grupoGpu(g) {
    const s = String(g).toLowerCase();
    if (!window.Puntuacion?.gpuDedicada(g)) return "integrada";
    if (/rtx\s*pro|rtx\s*a\d|quadro/.test(s)) return "pro";
    if (/(40|50)(80|90)/.test(s)) return "tope";
    if (/(40|50)70/.test(s)) return "alta";
    if (/(30|40|50)60/.test(s)) return "media";
    return "basica";
  }
  const gpuCorta = l => l.gpuGrupo === "integrada" ? "Gráfica integrada"
    : String(l.gpu).replace(/NVIDIA\s*|GeForce\s*|Laptop\s*|GPU|Blackwell/gi, "").replace(/\s+/g, " ").trim();
  const ssdTexto = t => Number(t) < 1 ? Math.round(Number(t) * 1000) + " GB" : Number(t) + " TB";

  async function cargarFichas() {
    if (fichas) return fichas;
    const d = await api("/api/laptops?tam=1000&orden=destacado");
    const P = window.Puntuacion;
    fichas = new Map(d.items.map(l => {
      const libre = clave => { try { return !P.perfil(l, clave).fallas.length; } catch { return false; } };
      const r = P ? P.resumen(l) : { total: 0, rendimiento: 0 };
      const usos = P ? [libre("gamer") && "gaming", libre("estudiante") && "estudio", (libre("oficina") || libre("creador")) && "trabajo"].filter(Boolean) : [];
      const pulgadas = Number(l.pantalla);
      return [l.id, { ...l, usos, nota: r.total, potencia: r.rendimiento, gpuGrupo: grupoGpu(l.gpu),
        tamano: pulgadas < 14.8 ? "chica" : pulgadas < 17 ? "media" : "grande" }];
    }));
    return fichas;
  }

  /** Une stock y ficha; los productos sin ficha igual se pueden vender (solo no entran en los filtros técnicos). */
  const equipo = p => ({ ...(fichas?.get(p.id) || { usos: [], gpu: "", nota: 0, potencia: 0 }), ...p });

  function cumple(l, sin = "") {
    const f = filtros;
    if (!f.agotadas && !l.stock) return false;
    if (sin !== "uso" && f.uso && !l.usos.includes(f.uso)) return false;
    if (sin !== "marca" && f.marca && l.marca !== f.marca) return false;
    if (sin !== "precio" && f.precio) { const [a, b] = f.precio.split("-").map(Number); if (l.precio < a || l.precio >= b) return false; }
    if (sin !== "pantalla" && f.pantalla && l.tamano !== f.pantalla) return false;
    if (sin !== "gpu" && f.gpu && l.gpuGrupo !== f.gpu) return false;
    if (f.q) {
      const texto = `${l.marca} ${l.modelo} ${l.cpu || ""} ${l.gpu || ""}`.toLowerCase();
      if (!f.q.toLowerCase().split(/\s+/).every(t => texto.includes(t))) return false;
    }
    return true;
  }

  function ordenar(lista) {
    const por = {
      "recomendado": (a, b) => (b.destacado ? 1 : 0) - (a.destacado ? 1 : 0) || b.nota - a.nota,
      "precio-asc": (a, b) => a.precio - b.precio,
      "precio-desc": (a, b) => b.precio - a.precio,
      "rendimiento": (a, b) => b.potencia - a.potencia,
      "liviana": (a, b) => (Number(a.peso) || 99) - (Number(b.peso) || 99),
    }[filtros.orden];
    return lista.sort(por);
  }

  function pintarCatalogo() {
    const caja = $("#ventaCatalogo");
    if (!caja.querySelector("#ventaGrilla")) {
      caja.innerHTML = `
        <div class="vend-catalogo__cabeza">
          <h2><span class="vend-num">1</span> Elige las laptops</h2>
          <label class="vend-buscar-opcional"><span>¿Sabes el nombre? <small>(opcional)</small></span>
            <input id="ventaBuscarEquipo" type="search" placeholder="Ej.: Nitro, ROG, RTX 5060…" maxlength="60" autocomplete="off"></label>
        </div>
        <div id="ventaFiltros" class="vend-filtros-chips"></div>
        <div class="vend-catalogo__barra">
          <p id="ventaConteo" class="vend-conteo" role="status"></p>
          <label class="vend-check"><input type="checkbox" id="ventaAgotadas"> Mostrar también agotadas</label>
          <label class="vend-orden">Ordenar<select id="ventaOrden">${ORDENES.map(([v, t]) => `<option value="${v}">${t}</option>`).join("")}</select></label>
        </div>
        <div id="ventaGrilla" class="vend-grilla"></div>
        <div id="ventaMas" class="vend-mas"></div>`;
      $("#ventaBuscarEquipo").addEventListener("input", e => { filtros.q = e.target.value.trim(); mostrar = POR_PAGINA; pintarGrilla(); });
      $("#ventaAgotadas").addEventListener("change", e => { filtros.agotadas = e.target.checked; mostrar = POR_PAGINA; pintarGrilla(); });
      $("#ventaOrden").addEventListener("change", e => { filtros.orden = e.target.value; mostrar = POR_PAGINA; pintarGrilla(); });
    }
    $("#ventaBuscarEquipo").value = filtros.q;
    $("#ventaAgotadas").checked = filtros.agotadas;
    $("#ventaOrden").value = filtros.orden;
    pintarGrilla();
  }

  function grupoChips(clave, titulo, opciones, todos) {
    const lista = productos.map(equipo).filter(l => cumple(l, clave));
    const cuenta = v => lista.filter(l =>
      clave === "uso" ? l.usos.includes(v) : clave === "marca" ? l.marca === v : clave === "gpu" ? l.gpuGrupo === v
        : clave === "pantalla" ? l.tamano === v : (() => { const [a, b] = v.split("-").map(Number); return l.precio >= a && l.precio < b; })()).length;
    const chip = (v, t, n) => `<button type="button" class="vend-fchip" data-filtro="${clave}" data-valor="${esc(v)}" aria-pressed="${filtros[clave] === v}" ${n === 0 && filtros[clave] !== v ? "disabled" : ""}>${esc(t)}${n === null ? "" : ` <small>${n}</small>`}</button>`;
    return `<div class="vend-filtro${clave === "marca" ? " vend-filtro--ancho" : ""}" role="group" aria-label="${esc(titulo)}"><span class="vend-filtro__titulo">${esc(titulo)}</span>
      <div class="vend-filtro__chips">${chip("", todos, null)}${opciones.map(([v, t]) => chip(v, t, cuenta(v))).join("")}</div></div>`;
  }

  function pintarGrilla() {
    const grilla = $("#ventaGrilla");
    if (!grilla) return;
    const marcas = [...new Set(productos.map(p => p.marca))].sort((a, b) => a.localeCompare(b, "es")).map(m => [m, m]);
    $("#ventaFiltros").innerHTML = grupoChips("uso", "¿Para qué la quiere?", USOS, "Cualquier uso")
      + grupoChips("precio", "Presupuesto", PRECIOS, "Cualquier precio")
      + grupoChips("marca", "Marca", marcas, "Todas")
      + grupoChips("pantalla", "Tamaño de pantalla", PANTALLAS, "Cualquiera")
      + grupoChips("gpu", "Tarjeta gráfica", GPUS, "Cualquiera");
    const lista = ordenar(productos.map(equipo).filter(l => cumple(l)));
    const activos = ["uso", "marca", "precio", "pantalla", "gpu", "q"].filter(k => filtros[k]).length;
    $("#ventaConteo").innerHTML = `<b>${lista.length}</b> ${lista.length === 1 ? "laptop coincide" : "laptops coinciden"}${activos ? ` <button type="button" class="vend-enlace" data-limpiar-filtros>Quitar filtros</button>` : ""}`;
    grilla.innerHTML = lista.length ? lista.slice(0, mostrar).map(tarjetaEquipo).join("")
      : vacio("Ninguna laptop cumple todo eso", "Quita algún filtro (por ejemplo, la marca o el presupuesto) para ver más opciones.", '<button type="button" class="btn btn--ghost" data-limpiar-filtros>Quitar filtros</button>');
    const resto = lista.length - mostrar;
    $("#ventaMas").innerHTML = resto > 0 ? `<button type="button" class="btn btn--ghost" data-ver-mas>Ver ${Math.min(resto, POR_PAGINA)} más <small>(quedan ${resto})</small></button>` : "";
  }

  function tarjetaEquipo(l) {
    const foto = window.LAPTOP_PHOTOS?.[l.id];
    const n = venta.items.get(l.id) || 0;
    const specs = [l.gpu && gpuCorta(l), l.ram && l.ram + " GB RAM", l.ssd && ssdTexto(l.ssd), l.pantalla && Number(l.pantalla) + "\""].filter(Boolean);
    const accion = !l.stock ? `<button type="button" class="btn btn--ghost vend-prod__agregar" disabled>Agotado</button>`
      : n ? `<div class="vend-cantidad" role="group" aria-label="Unidades de ${esc(l.modelo)}"><button type="button" data-menos="${esc(l.id)}" aria-label="Quitar una">−</button><span><b>${n}</b> en la venta</span><button type="button" data-agregar="${esc(l.id)}" aria-label="Agregar otra" ${n >= Math.min(l.stock, 10) ? "disabled" : ""}>＋</button></div>`
      : `<button type="button" class="btn btn--primary vend-prod__agregar" data-agregar="${esc(l.id)}">＋ Agregar</button>`;
    return `<article class="vend-prod${n ? " is-elegido" : ""}${l.stock ? "" : " is-agotado"}" data-tarjeta="${esc(l.id)}">
      <div class="vend-prod__foto">${foto ? `<img src="${esc(foto.src)}" alt="" loading="lazy" decoding="async">` : `<svg viewBox="0 0 240 160" aria-hidden="true"><rect x="40" y="22" width="160" height="100" rx="8"/><path d="M28 132h184l-14 12H42z"/></svg><small>Sin foto</small>`}
        ${n ? `<span class="vend-prod__marca-elegido">✓ ${n}</span>` : ""}</div>
      <span class="vend-prod__marca">${esc(l.marca)}</span>${insigniaBf(l)}
      <h3 title="${esc(l.modelo)}">${esc(l.modelo)}</h3>
      ${specs.length ? `<ul class="vend-prod__specs">${specs.map(t => `<li>${esc(t)}</li>`).join("")}</ul>` : ""}
      <div class="vend-prod__pie"><strong>${precioCon(l)}</strong><span class="${l.stock ? (l.stock <= stockMinimo ? "is-bajo" : "") : "is-agotado"}">${l.stock ? l.stock + " en tienda" : "Sin stock"}</span></div>
      ${accion}</article>`;
  }

  /** Solo se repinta la tarjeta tocada para no recargar todas las fotos. */
  function refrescarTarjeta(id) {
    const vieja = document.querySelector(`[data-tarjeta="${CSS.escape(id)}"]`);
    const p = producto(id);
    if (vieja && p) vieja.outerHTML = tarjetaEquipo(equipo(p));
  }

  function pintarVentaEquipos() {
    const filas = [...venta.items.entries()].map(([id, n]) => ({ p: producto(id), n })).filter(x => x.p);
    const unidades = filas.reduce((s, x) => s + x.n, 0);
    $("#ventaEquipos").innerHTML = `<h2>Venta actual ${unidades ? `<span class="vend-contador">${unidades}</span>` : ""}</h2>
      ${filas.length ? `<ul class="vend-elegidos">${filas.map(({ p, n }) => {
        const foto = window.LAPTOP_PHOTOS?.[p.id];
        return `<li><span class="vend-elegidos__foto">${foto ? `<img src="${esc(foto.src)}" alt="" loading="lazy">` : ""}</span>
          <div class="vend-elegidos__info"><b>${esc(p.marca)} ${esc(p.modelo)}</b><small>${insigniaBf(p)} ${precioCon(p)} c/u · ${p.stock} en tienda</small>
            <div class="vend-cantidad vend-cantidad--chica" role="group" aria-label="Unidades de ${esc(p.modelo)}"><button type="button" data-menos="${esc(p.id)}" aria-label="Quitar una">−</button><span><b>${n}</b></span><button type="button" data-agregar="${esc(p.id)}" aria-label="Agregar otra" ${n >= Math.min(p.stock, 10) ? "disabled" : ""}>＋</button></div></div>
          <div class="vend-elegidos__fin"><b>${dinero(p.precio * n)}</b><button type="button" class="vend-quitar" data-quitar="${esc(p.id)}" aria-label="Quitar ${esc(p.modelo)} de la venta">✕</button></div></li>`;
      }).join("")}</ul>
      <div class="shop-actions vend-elegidos__acciones"><button type="button" class="btn btn--ghost" data-imprimir-precios>🖨 Imprimir precios (sin DNI)</button></div>`
      : '<p class="muted vend-carrito-vacio">Todavía no hay equipos. Toca <b>«＋ Agregar»</b> en las laptops del catálogo.</p>'}`;
    totalVenta();
  }

  function agregarAVenta(id) {
    const p = producto(id);
    if (!p || !p.stock) { estado("Ese equipo no tiene stock."); return; }
    if (venta.items.size >= 10 && !venta.items.has(id)) { estado("Máximo 10 equipos distintos por venta."); return; }
    const n = venta.items.get(id) || 0;
    if (n >= Math.min(p.stock, 10)) { estado(`No hay más unidades de ${p.modelo} (máximo ${Math.min(p.stock, 10)}).`); return; }
    venta.items.set(id, n + 1);
    estado(`${p.marca} ${p.modelo} agregado a la venta.`);
  }

  function quitarUnaDeVenta(id) {
    const n = (venta.items.get(id) || 0) - 1;
    if (n > 0) venta.items.set(id, n); else venta.items.delete(id);
  }

  /** Lista de precios del día para quien solo pregunta: no guarda nada ni pide DNI. */
  function imprimirPrecios() {
    const filas = [...venta.items.entries()].map(([id, n]) => ({ p: producto(id), n })).filter(x => x.p);
    if (!filas.length) return;
    const total = filas.reduce((s, { p, n }) => s + p.precio * n, 0);
    const w = window.open("", "_blank");
    if (!w) { estado("El navegador bloqueó la ventana. Permite ventanas emergentes para imprimir."); return; }
    w.document.write(`<!DOCTYPE html><html lang="es"><head><meta charset="UTF-8"><title>Precios del día — GameLab</title>
      <style>body{font:14px/1.5 Inter,system-ui,sans-serif;color:#0f172a;max-width:720px;margin:32px auto;padding:0 16px}h1{font-size:22px;margin:0}table{width:100%;border-collapse:collapse;margin:18px 0}th,td{padding:8px;border-bottom:1px solid #ddd;text-align:left}td.n,th.n{text-align:right}tfoot td{font-weight:700;font-size:16px;border:0}.nota{color:#555;font-size:12px}</style></head><body>
      <h1>GameLab · Precios del día</h1><p class="nota">${esc(new Date().toLocaleString("es-PE"))} · Atendido por ${esc(yo?.nombre || "")}</p>
      <table><thead><tr><th>Equipo</th><th class="n">Unid.</th><th class="n">Precio</th><th class="n">Subtotal</th></tr></thead><tbody>
      ${filas.map(({ p, n }) => `<tr><td>${esc(p.marca)} ${esc(p.modelo)}</td><td class="n">${n}</td><td class="n">${oferta(p) ? `<s>${dinero(p.lista)}</s> ` : ""}${dinero(p.precio)}${oferta(p) ? `<br><small>Black Friday −${p.descuento} %</small>` : ""}</td><td class="n">${dinero(p.precio * n)}</td></tr>`).join("")}
      </tbody><tfoot><tr><td colspan="3" class="n">Total</td><td class="n">${dinero(total)}</td></tr></tfoot></table>
      <p class="nota">Precios referenciales en dólares, válidos solo hoy y sujetos a stock${filas.some(({ p }) => oferta(p)) ? "; los de Black Friday, mientras dure la campaña y queden unidades en oferta" : ""}. <b>No es comprobante de pago ni cotización registrada.</b> Modo PRUEBA.</p>
      <script>window.onload=()=>window.print()<\/script></body></html>`);
    w.document.close();
  }

  function totalVenta() {
    const f = $("#ventaPago");
    const subtotal = [...venta.items.entries()].reduce((s, [id, n]) => s + (producto(id)?.precio || 0) * n, 0);
    const envio = f.entrega.value === "DOMICILIO" ? Number(envioVenta?.costo || 0) : 0;
    const unidades = [...venta.items.values()].reduce((a, b) => a + b, 0);
    const total = subtotal + envio;
    // El delivery en Lima es gratis desde cierto monto: si cambió el subtotal, se vuelve a cotizar.
    if (f.entrega.value === "DOMICILIO" && subtotal !== ultimoSubtotal) { ultimoSubtotal = subtotal; entregaVenta?.cotizar(); }
    $("#ventaTotal").innerHTML = `<span>${unidades} unidad(es)</span><span>Subtotal ${dinero(subtotal)}</span>${f.entrega.value === "DOMICILIO" && envioVenta ? `<span>Envío ${envio ? dinero(envio) : "gratis"} · llega ${esc(Entrega.rango(envioVenta.desde, envioVenta.hasta))}</span>` : ""}<strong>Total ${dinero(total)}</strong>`;
    $("#ventaConfirmar").disabled = $("#ventaCotizar").disabled = !venta.cliente || !venta.items.size;
    // En tablet y celular la venta queda debajo del catálogo: esta barra siempre muestra el total.
    const barra = $("#ventaBarra");
    barra.hidden = !unidades;
    barra.innerHTML = `<span>🛒 <b>${unidades}</b> en la venta</span><strong>${dinero(subtotal + envio)}</strong><span>Ver venta ↓</span>`;
  }

  function mostrarMetodo() {
    const f = $("#ventaPago"), m = f.metodo.value;
    $$("#ventaPago .vend-metodo").forEach(fs => { const activo = fs.dataset.metodo.split(" ").includes(m); fs.hidden = !activo; fs.disabled = !activo; });
    const domicilio = f.entrega.value === "DOMICILIO";
    $("#ventaDomicilio").hidden = !domicilio; $("#ventaDomicilio").disabled = !domicilio;
    $("#ventaAhoraLbl").hidden = domicilio;
    if (domicilio) { prellenarDomicilio(); entregaVenta?.cotizar(); }
    const factura = f.comprobante.value === "FACTURA";
    $("#ventaFactura").hidden = $("#ventaFactura").disabled = !factura;
    totalVenta();
  }

  // Envío del mostrador: mismo formulario que la tienda web; el servidor cotiza costo y fechas (STRATEGY).
  let envioVenta = null, entregaVenta = null, ultimoSubtotal = 0;
  const subtotalVenta = () => [...venta.items.entries()].reduce((s, [id, n]) => s + (producto(id)?.precio || 0) * n, 0);
  function montarEntregaVenta() {
    entregaVenta = Entrega.montar($("#ventaPago"), $("#ventaEnvioOpciones"), { subtotal: subtotalVenta, alCambiar: o => { envioVenta = o; totalVenta(); } });
    entregaVenta.fijar("Lima", "Lima");
  }

  function errorVenta(msg) { const e = $("#ventaError"); e.textContent = msg; e.hidden = !msg; }

  function pintarVenta() {
    $("#ventaResultado").hidden = true;
    $(".vend-pos").hidden = false;
    pintarVentaCliente();
    pintarCatalogo();
    pintarVentaEquipos();
    mostrarMetodo();
    // «Nueva venta» desde la ficha de un cliente: se carga ese cliente directamente.
    if (venta.dniPendiente) { const dni = venta.dniPendiente; venta.dniPendiente = ""; buscarClienteVenta(dni); }
  }

  function nuevaVenta() {
    venta.cliente = null; venta.items.clear(); venta.clave = crypto.randomUUID();
    $("#ventaPago").reset();
    entregaVenta?.fijar("Lima", "Lima");
    errorVenta("");
    pintarVenta();
  }

  /** Comprobante o proforma: se ve en la página y se abre aparte para imprimir con Ctrl+P. */
  function mostrarDocumento(titulo, detalle, url, extra = "") {
    $(".vend-pos").hidden = true;
    $("#ventaBarra").hidden = true;
    const r = $("#ventaResultado");
    r.hidden = false;
    r.innerHTML = `<div class="shop-panel vend-exito"><span class="vend-exito__icono" aria-hidden="true">✓</span><div><h2>${esc(titulo)}</h2><p>${detalle}</p></div>
      <div class="shop-actions"><a class="btn btn--primary" href="${url}" target="_blank" rel="noopener">Abrir para imprimir (Ctrl+P)</a>${extra}<button type="button" class="btn btn--ghost" data-nueva-venta>Nueva venta</button></div></div>
      <iframe class="vend-documento" src="${url}" title="${esc(titulo)}"></iframe>`;
    r.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function itemsTexto() { return [...venta.items.entries()].map(([id, n]) => `${id}:${n}`).join(","); }

  $("#ventaPago").addEventListener("submit", async e => {
    e.preventDefault();
    if (ocupado) return;
    errorVenta("");
    if (!venta.cliente) { errorVenta("Primero identifica al cliente por su DNI (paso 1)."); return; }
    if (!venta.items.size) { errorVenta("La venta está vacía: agrega al menos una laptop (paso 2)."); return; }
    const f = e.target;
    if (!f.checkValidity()) { f.reportValidity(); return; }
    ocupado = true;
    $("#ventaConfirmar").disabled = true;
    estado("Registrando la venta…");
    try {
      const datos = Object.fromEntries(new FormData(f));
      datos.entregarAhora = f.entregarAhora.checked && f.entrega.value === "RECOJO" ? "true" : "false";
      const tel = $("#ventaTelefonoCliente");
      if (tel) datos.telefonoCliente = tel.value;
      const d = await enviar("/api/ventas/mostrador", { ...datos, dni: venta.cliente.dni, items: itemsTexto(), clave: venta.clave });
      await cargarProductos(true);
      venta.clave = crypto.randomUUID();
      estado(`Venta ${codigoPedido(d)} registrada.`);
      mostrarDocumento(`Venta registrada · Pedido ${codigoPedido(d)}`,
        `Estado: <b>${esc(estadoTexto(d.estado))}</b> · Total <b>${dinero(d.total)}</b> · Cliente ${esc(venta.cliente.nombres)} ${esc(venta.cliente.apellidos)} (DNI ${esc(venta.cliente.dni)})`,
        "/api/ventas/comprobante?id=" + encodeURIComponent(d.id),
        `<a class="btn btn--ghost" href="#/pedido/${encodeURIComponent(d.id)}">Ver seguimiento</a>`);
      venta.cliente = null; venta.items.clear(); f.reset(); entregaVenta?.fijar("Lima", "Lima");
    } catch (x) {
      errorVenta(x.message);
      estado("");
      // El stock pudo cambiar en otra caja: se refresca para que el vendedor vea lo real.
      if (/stock/i.test(x.message)) { await cargarProductos(true); pintarVentaEquipos(); }
    } finally { ocupado = false; totalVenta(); }
  });

  $("#ventaCotizar").addEventListener("click", async () => {
    errorVenta("");
    if (!venta.cliente || !venta.items.size) { errorVenta("Para cotizar necesitas un cliente y al menos un equipo."); return; }
    try {
      const d = await enviar("/api/ventas/cotizaciones", { dni: venta.cliente.dni, items: itemsTexto() });
      estado(`Cotización ${codigoCot(d.id)} guardada. No se descontó stock.`);
      mostrarDocumento(`Cotización ${codigoCot(d.id)} guardada`, "Válida por 7 días. <b>No reserva unidades:</b> el stock se descuenta solo al vender.",
        "/api/ventas/proforma?id=" + d.id, '<a class="btn btn--ghost" href="#/cotizaciones">Ver cotizaciones</a>');
    } catch (x) { errorVenta(x.message); }
  });

  $("#ventaLimpiar").addEventListener("click", nuevaVenta);
  $("#ventaMetodo").addEventListener("change", mostrarMetodo);
  $("#ventaEntrega").addEventListener("change", mostrarMetodo);
  $("#ventaComprobante").addEventListener("change", mostrarMetodo);
  $("#ventaPago").addEventListener("input", e => {
    const n = e.target.name;
    if (["tarjetaNumero", "tarjetaCvv", "billeteraCelular", "billeteraCodigo", "transferenciaOperacion", "ruc"].includes(n)) {
      const max = { tarjetaNumero: 19, tarjetaCvv: 4, billeteraCelular: 9, billeteraCodigo: 6, transferenciaOperacion: 12, ruc: 11 }[n];
      let v = e.target.value.replace(/\D/g, "").slice(0, max);
      if (n === "tarjetaNumero") v = v.replace(/(.{4})(?=.)/g, "$1 ");
      e.target.value = v;
    }
    if (n === "tarjetaVencimiento") { const d = e.target.value.replace(/\D/g, "").slice(0, 4); e.target.value = d.length > 2 ? d.slice(0, 2) + "/" + d.slice(2) : d; }
  });

  // =========================================================
  //  COTIZACIONES
  // =========================================================
  async function pintarCotizaciones(v) {
    cargando("#listaCotizaciones");
    const d = await api("/api/ventas/cotizaciones");
    if (v !== version) return;
    $("#listaCotizaciones").innerHTML = d.items.length ? `<div class="vend-tabla"><table>
      <thead><tr><th>N.º</th><th>Cliente</th><th>DNI</th><th>Emitida</th><th>Válida hasta</th><th class="num">Total</th><th>Estado</th><th></th></tr></thead><tbody>
      ${d.items.map(q => `<tr><td class="nw"><b>${codigoCot(q.id)}</b></td><td>${esc(q.cliente)}</td><td class="nw">${esc(q.dni)}</td><td class="nw">${esc(fechaCorta(q.creado))}</td><td class="nw">${esc(q.vence)}</td>
        <td class="num nw">${dinero(q.total)}</td><td class="nw">${q.vigente === "1" ? '<span class="vend-unidades">Vigente</span>' : '<span class="vend-unidades is-agotado">Vencida</span>'}</td>
        <td><a class="btn btn--ghost" href="/api/ventas/proforma?id=${encodeURIComponent(q.id)}" target="_blank" rel="noopener">Ver proforma</a></td></tr>`).join("")}
      </tbody></table></div>` : vacio("Aún no emitiste cotizaciones", "Arma una en «Nueva venta» con el cliente y los equipos, y pulsa «Guardar como cotización».", '<a class="btn btn--primary" href="#/venta">Armar cotización</a>');
  }

  // =========================================================
  //  COMPARAR PARA ASESORAR (reutiliza window.Puntuacion)
  // =========================================================
  const comparar = [];
  function pintarSugerenciasComparar() {
    const q = $("#compararBuscar").value.toLowerCase().trim();
    $("#compararSugerencias").innerHTML = !q ? "" : productos.filter(p => (p.marca + " " + p.modelo).toLowerCase().includes(q)).slice(0, 6)
      .map(p => `<div class="vend-sugerencia"><span>${esc(p.marca)} ${esc(p.modelo)}<small>${dinero(p.precio)} · ${p.stock} en stock</small></span>
        <button type="button" class="btn btn--ghost" data-comparar="${esc(p.id)}" ${comparar.includes(p.id) || comparar.length >= 3 ? "disabled" : ""}>${comparar.includes(p.id) ? "Elegido" : "Comparar"}</button></div>`).join("")
      || '<p class="muted">Sin resultados.</p>';
    $("#compararElegidos").innerHTML = comparar.map(id => { const p = producto(id); return `<span class="vend-chip">${esc(p ? p.modelo : id)} <button type="button" data-descomparar="${esc(id)}" aria-label="Quitar">✕</button></span>`; }).join("")
      || '<span class="muted">Elige hasta 3 equipos.</span>';
  }

  async function pintarComparacion() {
    pintarSugerenciasComparar();
    const caja = $("#compararTabla");
    if (comparar.length < 2) { caja.innerHTML = vacio("Elige al menos 2 equipos", "Busca arriba y pulsa «Comparar» en 2 o 3 laptops."); return; }
    cargando("#compararTabla");
    try {
      const d = await api("/api/laptops/comparar?ids=" + comparar.map(encodeURIComponent).join(","));
      const perfilClave = $("#compararPerfil").value, P = window.Puntuacion;
      const datos = d.items.map(l => ({ l, r: P.resumen(l), pf: P.perfil(l, perfilClave), stock: producto(l.id)?.stock ?? 0 }));
      const filas = [
        ["Precio", x => dinero(x.l.precio), x => -x.l.precio],
        ["Stock en tienda", x => x.stock ? x.stock + " u." : "Agotado", x => x.stock],
        [`Puntaje para «${P.PERFILES[perfilClave].titulo}»`, x => x.pf.total.toFixed(1) + " / 10" + (x.pf.fallas.length ? `<small class="vend-falla">No cumple: ${esc(x.pf.fallas.join(", "))}</small>` : ""), x => x.pf.total],
        ["Puntaje general", x => x.r.total.toFixed(1), x => x.r.total],
        ["Rendimiento", x => x.r.rendimiento.toFixed(1), x => x.r.rendimiento],
        ["Pantalla", x => x.r.pantalla.toFixed(1), x => x.r.pantalla],
        ["Portabilidad", x => x.r.portabilidad.toFixed(1), x => x.r.portabilidad],
        ["Calidad / precio", x => x.r.valor.toFixed(1), x => x.r.valor],
        ["Procesador", x => esc(x.l.cpu), null], ["Gráfica", x => esc(x.l.gpu) + (x.l.vram ? ` · ${x.l.vram} GB` : ""), null],
        ["RAM", x => x.l.ram + " GB " + esc(x.l.ramTipo), x => x.l.ram], ["Almacenamiento", x => (x.l.ssd >= 1 ? x.l.ssd + " TB" : x.l.ssd * 1000 + " GB"), x => x.l.ssd],
        ["Pantalla (detalle)", x => `${x.l.pantalla}" ${esc(x.l.resolucion)} ${esc(x.l.panel)} · ${x.l.hz} Hz`, x => x.l.hz],
        ["Peso", x => x.l.peso ? x.l.peso + " kg" : "—", x => x.l.peso ? -x.l.peso : -99],
      ];
      caja.innerHTML = `<div class="vend-tabla"><table class="vend-comparar"><thead><tr><th></th>${datos.map(x => `<th>${esc(x.l.marca)}<br>${esc(x.l.modelo)}</th>`).join("")}</tr></thead><tbody>
        ${filas.map(([nombre, ver, valor]) => {
          const mejor = valor ? Math.max(...datos.map(valor)) : null;
          return `<tr><th scope="row">${esc(nombre)}</th>${datos.map(x => `<td class="${valor && valor(x) === mejor ? "vend-mejor" : ""}">${ver(x)}</td>`).join("")}</tr>`;
        }).join("")}
        <tr><th scope="row"></th>${datos.map(x => `<td><button type="button" class="btn btn--primary" data-vender="${esc(x.l.id)}" ${x.stock ? "" : "disabled"}>Agregar a la venta</button></td>`).join("")}</tr>
      </tbody></table></div><p class="muted">En dorado, el mejor valor de cada fila. Escala 0–10 con los mismos criterios del comparador público.</p>`;
    } catch (e) { fallo("#compararTabla", e.message); }
  }

  // =========================================================
  //  PEDIDOS
  // =========================================================
  /** Siguiente paso que se puede dar desde la lista sin pedir datos extra. */
  function pasoRapido(p) {
    if (p.estado === "CONFIRMADO") return "PREPARANDO";
    if (p.estado === "PREPARANDO" && p.entrega === "RECOJO") return "LISTO_RECOJO";
    if (p.estado === "ENVIADO" || p.estado === "LISTO_RECOJO") return "ENTREGADO";
    return null;
  }

  async function pintarPedidos(v) {
    cargando("#listaPedidos");
    const filtro = new URLSearchParams(new FormData($("#filtrosPedidos")));
    for (const [k, val] of [...filtro.entries()]) if (!val) filtro.delete(k);
    const d = await api("/api/ventas/pedidos?" + filtro);
    if (v !== version) return;
    const total = d.items.filter(p => p.estado !== "CANCELADO").reduce((s, p) => s + Number(p.total), 0);
    $("#resumenPedidos").textContent = `${d.items.length} pedido(s)${d.items.length === 200 ? " (se muestran los 200 más recientes)" : ""} · ${dinero(total)} sin contar cancelados`;
    $("#listaPedidos").innerHTML = d.items.length ? d.items.map(p => {
      const paso = pasoRapido(p);
      return `<article class="shop-row vend-pedido">
        <div>
          ${badge(p.estado)} <span class="vend-origen ${p.vendedor ? "is-mostrador" : ""}">${p.vendedor ? "Mostrador · " + esc(p.vendedor) : "Tienda web"}</span>
          <h2>Pedido ${codigoPedido(p)}</h2>
          <p>${esc(fechaCorta(p.creado))} · ${esc(p.nombre)}${p.dni ? " · DNI " + esc(p.dni) : ""}</p>
          <p>${dinero(p.total)} · ${esc(METODOS[p.metodo] || p.metodo)} · ${esc(PAGOS[p.pago] || p.pago)}</p>
          <p class="pedido-envio">${esc(Seguimiento.resumen(p))}${p.seguimiento ? " · guía " + esc(p.seguimiento) : ""}</p>
        </div>
        <div class="shop-actions">
          ${paso ? `<button type="button" class="btn btn--primary" data-avanzar="${esc(p.id)}" data-numero="${esc(p.numero)}" data-estado="${paso}">Marcar ${esc(estadoTexto(paso).toLowerCase())}</button>` : ""}
          ${p.estado === "PREPARANDO" && p.entrega !== "RECOJO" ? `<a class="btn btn--primary" href="#/pedido/${encodeURIComponent(p.id)}">Registrar envío</a>` : ""}
          <a class="btn btn--ghost" href="#/pedido/${encodeURIComponent(p.id)}">Ver detalle</a>
        </div></article>`;
    }).join("") : vacio("No hay pedidos con esos filtros", "Cambia el estado, las fechas o la búsqueda.");
  }

  async function pintarDetalle(id, v) {
    cargando("#detallePedido");
    const d = await api("/api/tienda/pedido?id=" + encodeURIComponent(id));
    if (v !== version) return;
    const p = d.pedido, sig = d.acciones.siguiente;
    const recojo = p.entrega === "RECOJO";
    $("#detallePedido").innerHTML = `
      <div class="vend-titulo"><div><h1>Pedido ${codigoPedido(p)}</h1>${badge(p.estado)} <span class="vend-origen ${p.vendedor ? "is-mostrador" : ""}">${p.vendedor ? "Venta en mostrador · " + esc(p.vendedor) : "Compra en la tienda web"}</span></div>
        <div class="shop-actions"><a class="btn btn--ghost" href="/api/ventas/comprobante?id=${encodeURIComponent(p.id)}" target="_blank" rel="noopener">${p.comprobante_numero ? "Imprimir " + esc(p.comprobante_numero) : "Nota de pedido (imprimir)"}</a></div></div>
      <section class="shop-panel pedido-estado">${Seguimiento.linea(p, d.eventos)}</section>
      <div class="shop-columns">
        <div class="shop-panel">
          <h2>Detalle</h2>
          <p>Fecha: ${esc(p.creado)}<br><span class="muted">Id interno ${esc(p.id)}</span></p>
          <p><strong>${esc(p.nombre)}</strong>${p.dni ? " · DNI " + esc(p.dni) : ""}<br>${esc(p.correo)} · ${esc(p.telefono)}</p>
          <table>
            <thead><tr><th>Equipo</th><th>Unid.</th><th>Precio</th><th>Subtotal</th></tr></thead>
            <tbody>${d.lineas.map(l => `<tr><td>${esc(l.modelo)}${Number(l.descuento) > 0 ? ` <span class="bf-linea">${esc(p.campana || "Black Friday")} −${esc(l.descuento)} %</span>` : ""}</td><td>${esc(l.cantidad)}</td><td>${Number(l.descuento) > 0 ? `<s class="bf-tachado">${dinero(l.precio_lista)}</s>` : ""}${dinero(l.precio)}</td><td>${dinero(Number(l.precio) * Number(l.cantidad))}</td></tr>`).join("")}</tbody>
          </table>
          <p class="shop-total">${Number(p.ahorro) > 0 ? `<span class="bf-ahorro">Ahorro ${esc(p.campana)}: ${dinero(p.ahorro)}</span><br>` : ""}Subtotal: ${dinero(p.subtotal)}<br>Envío: ${Number(p.envio) ? dinero(p.envio) : "sin costo"}<br><strong>Total: ${dinero(p.total)}</strong></p>
          <h3>Entrega · ${esc(Entrega.envioTexto(p))}</h3>
          <p>${recojo ? "Recojo en tienda · Av. Arequipa 2450, Lince" : esc(p.direccion) + "<br>" + esc(p.ciudad)}${p.entrega_hasta && p.estado !== "ENTREGADO" ? `<br><b>${recojo ? "Listo " : "Llega "}${esc(Entrega.rango(p.entrega_desde, p.entrega_hasta))}</b>` : ""}</p>
          ${p.seguimiento ? `<p class="pedido-guia">${esc(p.transportista)}<br><span>Guía</span> <b>${esc(p.seguimiento)}</b></p>` : ""}
          <h3>Pago</h3><p>${esc([METODOS[p.metodo] || p.metodo, p.metodo_detalle].filter(Boolean).join(" · "))}<br>Estado del pago: ${esc(PAGOS[p.pago] || p.pago)}</p>
          ${Seguimiento.comprobante(p, "/api/ventas/comprobante?id=" + encodeURIComponent(p.id))}
        </div>
        <div class="shop-panel">
          <h2>Siguiente paso</h2>
          ${sig ? `<form id="avanzarPedido" data-id="${esc(p.id)}">
              <input type="hidden" name="estado" value="${esc(sig)}">
              ${sig === "ENVIADO" ? `<p class="muted">Entrega el paquete a <b>${esc(d.acciones.transportista || "la empresa de envío")}</b> y anota la guía que te dan.<span class="solo-prueba"> Sugerimos una guía de prueba.</span></p>
                <label>Transportista<input name="transportista" minlength="2" maxlength="80" required value="${esc(d.acciones.transportista)}"></label>
                <label>Número de guía<input name="seguimiento" minlength="3" maxlength="100" required value="${esc(d.acciones.guia)}"></label>` : ""}
              <button class="btn btn--primary" type="submit">Marcar como ${esc(estadoTexto(sig).toLowerCase())}</button>
            </form>` : `<p class="muted">${p.estado === "PENDIENTE" ? "Esperando el pago o la confirmación del cliente." : "Este pedido ya no tiene un siguiente paso."}</p>`}
          ${d.acciones.cancelar ? `<button type="button" class="btn btn--ghost vend-peligro" data-cancelar-pedido="${esc(p.id)}">Cancelar pedido y liberar unidades</button>` : ""}
          <h2 style="margin-top:24px">Historial</h2>
          <ol class="shop-timeline">${d.eventos.map(e => `<li><small>${esc(e.creado)}</small>${esc(e.mensaje)}</li>`).join("")}</ol>
        </div>
      </div>`;
  }

  async function cambiarEstado(id, campos, mensaje) {
    if (ocupado) return;
    ocupado = true;
    estado("Guardando…");
    try { await enviar("/api/tienda/estado", { id, ...campos }); await navegar(); estado(mensaje); }
    catch (e) { estado(e.message); }
    finally { ocupado = false; }
  }

  // =========================================================
  //  CLIENTES
  // =========================================================
  let temporizador = null;
  async function pintarListaClientes() {
    const q = $("#buscarCliente").value.trim();
    cargando("#listaClientes", "Buscando…");
    try {
      const d = await api("/api/ventas/clientes?q=" + encodeURIComponent(q));
      $("#listaClientes").innerHTML = d.items.length ? `<ul class="vend-lista vend-lista--clientes">${d.items.map(c => `<li><button type="button" data-ficha="${esc(c.dni)}"><b>${esc(c.nombres)} ${esc(c.apellidos)}</b><small>DNI ${esc(c.dni)} · ${esc(c.telefono)}</small></button></li>`).join("")}</ul>`
        : vacio(q ? "Sin coincidencias" : "Aún no hay clientes", q ? "Prueba con otro DNI o nombre, o regístralo." : "");
    } catch (e) { fallo("#listaClientes", e.message); }
  }

  async function pintarFicha(dni) {
    const caja = $("#fichaCliente");
    cargando("#fichaCliente");
    try {
      const d = await api("/api/ventas/cliente?dni=" + encodeURIComponent(dni));
      const c = d.cliente;
      caja.innerHTML = `<div class="shop-panel">
        <div class="vend-titulo"><div><span class="eyebrow">Ficha del cliente</span><h2>${esc(c.nombres)} ${esc(c.apellidos)}</h2></div>
          <div class="shop-actions"><button type="button" class="btn btn--primary" data-vender-a="${esc(c.dni)}">Nueva venta</button></div></div>
        <dl class="vend-datos"><dt>DNI</dt><dd>${esc(c.dni)}</dd><dt>Teléfono</dt><dd>${esc(c.telefono)}</dd><dt>Correo</dt><dd>${esc(c.correo)}</dd>
          <dt>Dirección</dt><dd>${esc(c.direccion || "—")}</dd><dt>Cuenta web</dt><dd>${c.cuenta ? esc(c.cuenta) : "No tiene"}</dd><dt>Cliente desde</dt><dd>${esc(fechaCorta(c.creado))}</dd>
          <dt>Total comprado</dt><dd><b>${dinero(d.totalComprado)}</b></dd></dl>
        <h3>Compras (${d.compras.length})</h3>
        ${d.compras.length ? `<ul class="vend-lista">${d.compras.map(p => `<li><a href="#/pedido/${encodeURIComponent(p.id)}"><b>${codigoPedido(p)}</b> ${esc(fechaCorta(p.creado))} · ${dinero(p.total)} · ${p.vendedor ? "mostrador" : "web"}</a>${badge(p.estado)}</li>`).join("")}</ul>` : '<p class="muted">Todavía no compró.</p>'}
        <h3>Cotizaciones (${d.cotizaciones.length})</h3>
        ${d.cotizaciones.length ? `<ul class="vend-lista">${d.cotizaciones.map(q => `<li><a href="/api/ventas/proforma?id=${encodeURIComponent(q.id)}" target="_blank" rel="noopener"><b>${codigoCot(q.id)}</b> ${dinero(q.total)} · vence ${esc(q.vence)}</a></li>`).join("")}</ul>` : '<p class="muted">Sin cotizaciones.</p>'}
        <div class="vend-solo-admin"><p class="muted">Editar o borrar la ficha es del administrador. Si lo intentas, el servidor responde 403:</p>
          <div class="shop-actions"><button type="button" class="btn btn--ghost" data-intentar="PUT" data-id="${esc(c.id)}">✎ Editar (solo admin)</button>
          <button type="button" class="btn btn--ghost" data-intentar="DELETE" data-id="${esc(c.id)}">🗑 Borrar (solo admin)</button></div>
          <output class="vend-resultado" id="resultadoIntento"></output></div>
      </div>`;
    } catch (e) {
      caja.innerHTML = vacio(e.codigo === 404 ? "Cliente no encontrado" : "No se pudo cargar la ficha", e.message);
    }
  }

  // =========================================================
  //  STOCK (solo lectura)
  // =========================================================
  const MAX_FILAS = 150;
  function pintarStock() {
    const q = $("#buscarStock").value.toLowerCase().trim(), f = $("#filtroStock").value;
    const lista = productos.filter(p => (p.marca + " " + p.modelo).toLowerCase().includes(q)
      && (f === "" || (f === "bajo" && p.stock <= stockMinimo) || (f === "agotado" && p.stock === 0) || (f === "disponible" && p.stock > 0)));
    const unidades = lista.reduce((s, p) => s + p.stock, 0);
    $("#resumenStock").textContent = `${lista.length} modelos · ${unidades} unidades · stock bajo = ${stockMinimo} unidades o menos`
      + (lista.length > MAX_FILAS ? ` · se muestran los primeros ${MAX_FILAS}; afina la búsqueda` : "");
    $("#tablaStock").innerHTML = lista.length ? `<table>
      <thead><tr><th>Marca</th><th>Modelo</th><th class="num">Precio</th><th class="num">Unidades</th><th></th></tr></thead>
      <tbody>${lista.slice(0, MAX_FILAS).map(p => `<tr><td>${esc(p.marca)}</td><td>${esc(p.modelo)}</td><td class="num nw">${dinero(p.precio)}</td>
        <td class="num nw"><span class="vend-unidades ${p.stock === 0 ? "is-agotado" : p.stock <= stockMinimo ? "is-bajo" : ""}">${p.stock === 0 ? "Agotado" : p.stock}</span></td>
        <td><button type="button" class="btn btn--ghost" data-vender="${esc(p.id)}" ${p.stock ? "" : "disabled"}>Vender</button></td></tr>`).join("")}</tbody></table>`
      : vacio("No hay equipos con ese filtro");
  }

  // =========================================================
  //  MI CUENTA
  // =========================================================
  async function pintarCuenta(v) {
    cargando("#datosCuenta");
    const d = await api("/api/cuenta");
    if (v !== version) return;
    $("#datosCuenta").innerHTML = `<h2>${esc(d.nombre)}</h2>
      <dl class="vend-datos"><dt>Usuario</dt><dd>${esc(d.usuario)}</dd><dt>Rol</dt><dd>${esc(d.rol)}</dd>
      <dt>DNI</dt><dd>${esc(d.dni || "—")} ${d.dniFuente ? `<span class="vend-fuente ${d.dniFuente === "SIMULACIÓN" ? "is-simulada" : ""}">${esc(d.dniFuente === "SIMULACIÓN" ? "SIMULACIÓN · ficticio" : d.dniFuente)}</span>` : ""}</dd>
      <dt>Correo</dt><dd>${esc(d.correo || "Usa el correo de administración")}</dd><dt>Cuenta creada</dt><dd>${esc(fechaCorta(d.creado))}</dd>
      <dt>Sesión vence</dt><dd>${esc(new Date(d.sesionExpira).toLocaleString("es-PE"))}</dd></dl>
      <p class="muted">Inicias sesión con tu DNI en <a href="/vendedor-login.html">/vendedor-login.html</a>. Tras 4 contraseñas incorrectas seguidas la cuenta se bloquea.</p>`;
  }

  const reglasClave = v => ({ largo: v.length >= 8 && v.length <= 64, minus: /[a-z]/.test(v), mayus: /[A-Z]/.test(v), numero: /[0-9]/.test(v),
    simbolo: /[^A-Za-z0-9]/.test(v) && /^[!-~]*$/.test(v), espacio: v.length > 0 && /^[!-~]*$/.test(v) });
  function validarClave() {
    const f = $("#formClave"), r = reglasClave(f.nueva.value);
    $$("#reglasClave li").forEach(li => li.classList.toggle("ok", r[li.dataset.r]));
    $("#claveGuardar").disabled = !(f.actual.value && Object.values(r).every(Boolean) && f.nueva.value === f.nueva2.value);
  }
  $("#formClave").addEventListener("input", validarClave);
  $("#formClave").addEventListener("submit", async e => {
    e.preventDefault();
    const f = e.target, err = $("#claveError");
    err.hidden = true;
    if (f.nueva.value !== f.nueva2.value) { err.textContent = "La confirmación no coincide."; err.hidden = false; return; }
    $("#claveGuardar").disabled = true;
    try { const d = await enviar("/api/cuenta/clave", Object.fromEntries(new FormData(f))); f.reset(); validarClave(); estado(d.mensaje); }
    catch (x) { err.textContent = x.message; err.hidden = false; validarClave(); }
  });

  // =========================================================
  //  PERMISOS: cada prueba llama de verdad a la ruta
  // =========================================================
  const primerId = () => productos[0]?.id || "asus-rog-strix-scar-18";
  const PRUEBAS = [
    { funcion: "Resumen del día", ruta: "GET /api/ventas/resumen", admin: true, vendedor: true, probar: () => llamar("/api/ventas/resumen") },
    { funcion: "Ver y filtrar pedidos", ruta: "GET /api/ventas/pedidos", admin: true, vendedor: true, probar: () => llamar("/api/ventas/pedidos?mias=1") },
    { funcion: "Avanzar estado de un pedido", ruta: "POST /api/tienda/estado", admin: true, vendedor: true, nota: "Se prueba en Pedidos." },
    { funcion: "Venta en mostrador", ruta: "POST /api/ventas/mostrador", admin: true, vendedor: true, nota: "Se prueba en Nueva venta." },
    { funcion: "Cotizaciones", ruta: "GET /api/ventas/cotizaciones", admin: true, vendedor: true, probar: () => llamar("/api/ventas/cotizaciones") },
    { funcion: "Buscar clientes y ver ficha", ruta: "GET /api/ventas/clientes", admin: true, vendedor: true, probar: () => llamar("/api/ventas/clientes?q=") },
    { funcion: "Registrar cliente", ruta: "POST /api/ventas/clientes", admin: true, vendedor: true, nota: "Se prueba en Clientes." },
    { funcion: "Editar cliente", ruta: "PUT /api/ventas/clientes/{id}", admin: true, vendedor: false, probar: () => llamar("/api/ventas/clientes/1", formulario({}, "PUT")) },
    { funcion: "Borrar cliente", ruta: "DELETE /api/ventas/clientes/{id}", admin: true, vendedor: false, probar: () => llamar("/api/ventas/clientes/1", { method: "DELETE" }) },
    { funcion: "Gestión completa de clientes (admin)", ruta: "GET /api/clientes", admin: true, vendedor: false, probar: () => llamar("/api/clientes") },
    { funcion: "Consultar catálogo y stock", ruta: "GET /api/tienda/catalogo", admin: true, vendedor: true, probar: () => llamar("/api/tienda/catalogo") },
    { funcion: "Guardar stock", ruta: "POST /api/tienda/stock", admin: true, vendedor: false,
      // Se envía el mismo número de unidades que ya tiene: aunque pasara, no cambiaría nada.
      probar: () => llamar("/api/tienda/stock", formulario({ id: primerId(), stock: productos[0]?.stock ?? 0 })) },
    { funcion: "Deshacer ajuste de inventario", ruta: "POST /api/tienda/stock/deshacer", admin: true, vendedor: false, probar: () => llamar("/api/tienda/stock/deshacer", formulario({})) },
    { funcion: "Alertas de stock", ruta: "GET /api/tienda/alertas", admin: true, vendedor: false, probar: () => llamar("/api/tienda/alertas") },
    { funcion: "Crear laptop", ruta: "POST /api/laptops", admin: true, vendedor: false, probar: () => llamar("/api/laptops", formulario({ id: "prueba-vendedor", marca: "Prueba" })) },
    { funcion: "Borrar laptop", ruta: "DELETE /api/laptops/{id}", admin: true, vendedor: false, probar: () => llamar("/api/laptops/prueba-vendedor", { method: "DELETE" }) },
    { funcion: "Empresas asociadas", ruta: "GET /api/empresa", admin: true, vendedor: false, probar: () => llamar("/api/empresa") },
    { funcion: "Reporte del catálogo", ruta: "GET /api/reportes/catalogo", admin: true, vendedor: false, probar: () => llamar("/api/reportes/catalogo?formato=csv") },
    { funcion: "Panel de ventas", ruta: "GET /api/reportes/panel", admin: true, vendedor: false, probar: () => llamar("/api/reportes/panel") },
    { funcion: "Comprar como cliente (carrito)", ruta: "POST /api/tienda/carrito", admin: false, vendedor: false, probar: () => llamar("/api/tienda/carrito", formulario({ id: primerId(), cantidad: 1 })) },
    { funcion: "Mi cuenta y cambio de contraseña", ruta: "GET /api/cuenta", admin: true, vendedor: true, probar: () => llamar("/api/cuenta") },
  ];
  const marca = si => si ? '<span class="vend-si" aria-label="Permitido">✓</span>' : '<span class="vend-no" aria-label="Denegado">✗</span>';
  function pintarPermisos() {
    $("#tablaPermisos").innerHTML = PRUEBAS.map((p, i) => `<tr>
      <td>${esc(p.funcion)}</td><td><code>${esc(p.ruta)}</code></td><td class="centro">${marca(p.admin)}</td><td class="centro">${marca(p.vendedor)}</td>
      <td>${p.probar ? `<button type="button" class="btn btn--ghost vend-probar" data-prueba="${i}">Probar acceso</button>` : `<small class="muted">${esc(p.nota)}</small>`}</td>
      <td><output id="resultado${i}" class="vend-resultado"></output></td></tr>`).join("");
  }
  async function probar(i) {
    const p = PRUEBAS[i], salida = $("#resultado" + i);
    salida.className = "vend-resultado";
    salida.textContent = "Probando…";
    try {
      const { estado: codigo, datos } = await p.probar();
      const permitido = codigo < 400;
      salida.classList.add(permitido ? "is-ok" : "is-denegado");
      salida.textContent = permitido ? `${codigo} · Permitido` : `${codigo} · ${datos.error || "Denegado"}`;
    } catch (e) { salida.textContent = e.message; }
  }

  // =========================================================
  //  NAVEGACIÓN
  // =========================================================
  const SECCIONES = ["inicio", "venta", "cotizaciones", "comparar", "pedidos", "pedido", "verificar", "clientes", "stock", "cuenta", "permisos"];
  async function navegar() {
    const v = ++version;
    const [seccion, id] = location.hash.replace(/^#\/?/, "").split("/");
    const actual = SECCIONES.includes(seccion) ? seccion : "inicio";
    $$(".vend-main > section").forEach(s => { s.hidden = s.id !== actual; });
    const menu = actual === "pedido" ? "pedidos" : actual;
    $$("[data-nav]").forEach(a => { if (a.dataset.nav === menu) a.setAttribute("aria-current", "page"); else a.removeAttribute("aria-current"); });
    document.body.classList.remove("vend-menu-abierto");
    $("#vendMenuBtn").setAttribute("aria-expanded", "false");
    clearInterval(relojInicio);
    estado("");
    try {
      if (["venta", "comparar", "stock", "permisos"].includes(actual)) await cargarProductos();
      if (actual === "inicio") { await pintarInicio(v); relojInicio = setInterval(() => pintarInicio(version).catch(() => {}), 60000); }
      if (actual === "venta") { await cargarFichas().catch(() => estado("No se pudieron cargar las fichas técnicas: los filtros de uso y gráfica no estarán completos.")); pintarVenta(); }
      if (actual === "cotizaciones") await pintarCotizaciones(v);
      if (actual === "comparar") await pintarComparacion();
      if (actual === "pedidos") await pintarPedidos(v);
      if (actual === "verificar") { if (!$("#listaVerificar").dataset.yvConectado) { window.PagosYape.conectar($("#listaVerificar"), estado); $("#listaVerificar").dataset.yvConectado = "1"; } await window.PagosYape.lista($("#listaVerificar")); }
      if (actual === "pedido") await pintarDetalle(decodeURIComponent(id || ""), v);
      if (actual === "clientes") { await pintarListaClientes(); if (!$("#fichaCliente").children.length) $("#fichaCliente").innerHTML = vacio("Elige un cliente", "Busca por DNI o nombre y pulsa sobre él para ver su ficha."); }
      if (actual === "stock") pintarStock();
      if (actual === "cuenta") await pintarCuenta(v);
    } catch (e) {
      if (v !== version) return;
      const destino = { inicio: "#resumen", cotizaciones: "#listaCotizaciones", pedidos: "#listaPedidos", pedido: "#detallePedido", cuenta: "#datosCuenta", stock: "#tablaStock" }[actual];
      if (destino) fallo(destino, e.message); else estado(e.message);
    }
  }

  // ---------- Delegación de eventos ----------
  document.addEventListener("click", e => {
    const b = e.target.closest("button, [data-recargar]");
    if (!b) return;
    if (b.hasAttribute("data-recargar")) { cargarProductos(true).catch(() => {}); navegar(); return; }
    if (b.dataset.prueba) { probar(Number(b.dataset.prueba)); return; }
    if (b.dataset.agregar) { agregarAVenta(b.dataset.agregar); pintarVentaEquipos(); refrescarTarjeta(b.dataset.agregar); return; }
    if (b.dataset.menos) { quitarUnaDeVenta(b.dataset.menos); pintarVentaEquipos(); refrescarTarjeta(b.dataset.menos); return; }
    if (b.dataset.quitar) { venta.items.delete(b.dataset.quitar); pintarVentaEquipos(); refrescarTarjeta(b.dataset.quitar); return; }
    if (b.dataset.filtro) { filtros[b.dataset.filtro] = filtros[b.dataset.filtro] === b.dataset.valor ? "" : b.dataset.valor; mostrar = POR_PAGINA; pintarGrilla(); return; }
    if (b.hasAttribute("data-limpiar-filtros")) { Object.assign(filtros, FILTROS_VACIOS); mostrar = POR_PAGINA; pintarCatalogo(); return; }
    if (b.hasAttribute("data-ver-mas")) { mostrar += POR_PAGINA; pintarGrilla(); return; }
    if (b.hasAttribute("data-imprimir-precios")) { imprimirPrecios(); return; }
    if (b.dataset.elegirCliente) { buscarClienteVenta(b.dataset.elegirCliente); return; }
    if (b.hasAttribute("data-cambiar-cliente")) { venta.cliente = null; pintarVentaCliente(); totalVenta(); return; }
    if (b.hasAttribute("data-nueva-venta")) { nuevaVenta(); return; }
    if (b.dataset.vender) { agregarAVenta(b.dataset.vender); location.hash = "#/venta"; return; }
    if (b.dataset.venderA) { venta.cliente = null; venta.dniPendiente = b.dataset.venderA; location.hash = "#/venta"; return; }
    if (b.dataset.comparar) { if (comparar.length < 3 && !comparar.includes(b.dataset.comparar)) comparar.push(b.dataset.comparar); pintarComparacion(); return; }
    if (b.dataset.descomparar) { comparar.splice(comparar.indexOf(b.dataset.descomparar), 1); pintarComparacion(); return; }
    if (b.dataset.ficha) { pintarFicha(b.dataset.ficha); return; }
    if (b.dataset.avanzar) { cambiarEstado(b.dataset.avanzar, { estado: b.dataset.estado }, `Pedido ${b.dataset.numero || codigoPedido(b.dataset.avanzar)}: ${estadoTexto(b.dataset.estado)}.`); return; }
    if (b.dataset.cancelarPedido) {
      if (confirm("¿Cancelar este pedido? Las unidades vuelven al stock.")) cambiarEstado(b.dataset.cancelarPedido, { estado: "CANCELADO" }, "Pedido cancelado y unidades liberadas.");
      return;
    }
    if (b.dataset.intentar) {
      const salida = $("#resultadoIntento");
      llamar("/api/ventas/clientes/" + b.dataset.id, b.dataset.intentar === "PUT" ? formulario({}, "PUT") : { method: "DELETE" })
        .then(({ estado: codigo, datos }) => { salida.className = "vend-resultado " + (codigo < 400 ? "is-ok" : "is-denegado"); salida.textContent = `${codigo} · ${datos.error || "Permitido"}`; });
    }
  });
  document.addEventListener("change", e => {
    const n = e.target.dataset?.cantidad;
    if (!n) return;
    const p = producto(n), v = Math.max(1, Math.min(Number(e.target.value) || 1, p.stock, 10));
    if (Number(e.target.value) > p.stock) estado(`Solo hay ${p.stock} unidades de ${p.modelo}.`);
    venta.items.set(n, v);
    pintarVentaEquipos();
  });
  document.addEventListener("submit", e => {
    if (e.target.id !== "avanzarPedido") return;
    e.preventDefault();
    cambiarEstado(e.target.dataset.id, Object.fromEntries(new FormData(e.target)), "Seguimiento actualizado.");
  });
  $("#filtrosPedidos").addEventListener("submit", e => { e.preventDefault(); navegar(); });
  $("#filtrosPedidos").addEventListener("reset", () => setTimeout(navegar, 0));
  $("#filtrosPedidos").addEventListener("change", e => { if (e.target.type === "checkbox" || e.target.tagName === "SELECT") navegar(); });
  $("#buscarCliente").addEventListener("input", () => { clearTimeout(temporizador); temporizador = setTimeout(pintarListaClientes, 300); });
  $("#nuevoClienteBtn").addEventListener("click", () => formularioCliente($("#fichaCliente"), "", dni => pintarFicha(dni).then(pintarListaClientes)));
  $("#buscarStock").addEventListener("input", pintarStock);
  $("#filtroStock").addEventListener("change", pintarStock);
  $("#compararBuscar").addEventListener("input", pintarSugerenciasComparar);
  $("#compararPerfil").addEventListener("change", pintarComparacion);
  $("#probarTodo").addEventListener("click", async () => { for (let i = 0; i < PRUEBAS.length; i++) if (PRUEBAS[i].probar) await probar(i); });
  $("#vendMenuBtn").addEventListener("click", () => {
    const abierto = document.body.classList.toggle("vend-menu-abierto");
    $("#vendMenuBtn").setAttribute("aria-expanded", String(abierto));
  });
  // Menú móvil: se cierra con Escape o tocando fuera de él.
  const cerrarMenu = () => { document.body.classList.remove("vend-menu-abierto"); $("#vendMenuBtn").setAttribute("aria-expanded", "false"); };
  document.addEventListener("keydown", e => { if (e.key === "Escape" && document.body.classList.contains("vend-menu-abierto")) { cerrarMenu(); $("#vendMenuBtn").focus(); } });
  document.addEventListener("pointerdown", e => { if (document.body.classList.contains("vend-menu-abierto") && !e.target.closest("#vendNav, #vendMenuBtn")) cerrarMenu(); });
  $("#vendSalir").addEventListener("click", async () => {
    await fetch("/api/logout", { method: "POST" }).catch(() => {});
    location.replace("/vendedor-login.html");
  });
  window.addEventListener("hashchange", navegar);
  window.PagosYape?.vigilar();   // insignia «Pagos Yape» con los pagos por verificar

  // Solo entra una sesión VENDEDOR; cualquier otra vuelve a su acceso.
  (async () => {
    try { yo = (await api("/api/me")).usuario; } catch { location.replace("/vendedor-login.html"); return; }
    if (yo.rol !== "VENDEDOR") { location.replace("/vendedor-login.html"); return; }
    $("#vendUsuario").innerHTML = `${esc(yo.nombre)} · DNI ${esc(yo.dni || "—")}`;
    pintarPermisos();
    montarEntregaVenta();
    if (!location.hash) history.replaceState(null, "", "#/inicio");
    navegar();
  })();
})();
