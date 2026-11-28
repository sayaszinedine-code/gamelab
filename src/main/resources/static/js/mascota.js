/* ===== Mascota de GameLab (cliente, vendedor y administrador) =====
   Un compañero animado en la esquina con un globo de consejos según lo que pasa:
   pedidos por atender, stock bajo, ventas del día, carrito…

   PATRÓN STATE (en el navegador):
     Mascota (contexto) delega en su EstadoMascota actual la cara, la animación, los
     mensajes y qué hacer ante cada evento (datos nuevos, inactividad, vuelta, toque).
     Estados: Saludando · Contento · Animando · Atento · Celebrando · Descansando
     y, solo para el cliente, Conversando (chat abierto, ver js/chat-mascota.js).
     Ningún método de Mascota tiene un switch por estado: cada estado sabe lo suyo.

   Personajes originales de GameLab (dibujados aquí en SVG): Bit, Miga, Lumen y Zep.
   La elección (o «oculta») se guarda por usuario en localStorage: gamelab.mascota.<usuario>,
   y el movimiento (pasea · sigue el cursor · quieta) en gamelab.mascota.<usuario>.mov.
   Si el estado lo permite (EstadoMascota.camina), pasea por el pie de la pantalla o sigue
   al cursor; los ojos siempre miran hacia el puntero.
   También pinta la marca de agua del logo en el fondo del área principal. */
(() => {
  "use strict";
  if (window.GameLabMascota) return;
  const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const reducido = matchMedia("(prefers-reduced-motion: reduce)").matches;

  // =========================================================
  //  Personajes (SVG original, viewBox 0 0 120 120)
  //  Cada uno trae las tres variantes de ojos y de boca; el estado elige cuál se ve.
  // =========================================================
  const ojos = (xi, xd, y, r, color = "#0f172a") => `
    <g class="m-ojos m-ojos--abiertos" fill="${color}"><circle cx="${xi}" cy="${y}" r="${r}"/><circle cx="${xd}" cy="${y}" r="${r}"/>
      <circle cx="${xi + r * .35}" cy="${y - r * .35}" r="${r * .32}" fill="#fff"/><circle cx="${xd + r * .35}" cy="${y - r * .35}" r="${r * .32}" fill="#fff"/></g>
    <g class="m-ojos m-ojos--felices" fill="none" stroke="${color}" stroke-width="3" stroke-linecap="round">
      <path d="M${xi - r} ${y + 2}Q${xi} ${y - r - 2} ${xi + r} ${y + 2}"/><path d="M${xd - r} ${y + 2}Q${xd} ${y - r - 2} ${xd + r} ${y + 2}"/></g>
    <g class="m-ojos m-ojos--dormidos" fill="none" stroke="${color}" stroke-width="3" stroke-linecap="round">
      <path d="M${xi - r} ${y}q${r} ${r * .7} ${r * 2} 0"/><path d="M${xd - r} ${y}q${r} ${r * .7} ${r * 2} 0"/></g>`;
  const boca = (x, y, w, color = "#0f172a") => `
    <g fill="none" stroke="${color}" stroke-width="3" stroke-linecap="round">
      <path class="m-boca m-boca--sonrisa" d="M${x - w} ${y}Q${x} ${y + w} ${x + w} ${y}"/>
      <path class="m-boca m-boca--recta" d="M${x - w * .55} ${y + 3}h${w * 1.1}"/></g>
    <ellipse class="m-boca m-boca--o" cx="${x}" cy="${y + 3}" rx="${w * .38}" ry="${w * .5}" fill="${color}"/>`;

  const PERSONAJES = {
    bit: {
      nombre: "Bit", descripcion: "Laptop-robot dorado",
      svg: `<g class="m-cuerpo">
        <path class="m-antena" d="M60 20v-9" stroke="#c59645" stroke-width="3" stroke-linecap="round"/><circle class="m-luz" cx="60" cy="9" r="5" fill="#ffe2a0"/>
        <rect x="22" y="20" width="76" height="56" rx="12" fill="#efc66e"/><rect x="29" y="27" width="62" height="42" rx="7" fill="#0f172a"/>
        ${ojos(47, 73, 45, 5.5, "#ffe2a0")}${boca(60, 56, 8, "#ffe2a0")}
        <circle cx="38" cy="58" r="3.5" fill="#f59e9e" opacity=".35"/><circle cx="82" cy="58" r="3.5" fill="#f59e9e" opacity=".35"/>
        <path d="M14 82h92l-8 12H22z" fill="#c59645"/><rect x="24" y="76" width="72" height="7" rx="2" fill="#d4a24c"/>
        <g fill="#0f172a" opacity=".35"><rect x="32" y="85" width="9" height="3" rx="1"/><rect x="45" y="85" width="9" height="3" rx="1"/><rect x="58" y="85" width="9" height="3" rx="1"/><rect x="71" y="85" width="9" height="3" rx="1"/><rect x="44" y="89" width="32" height="2.5" rx="1"/></g>
        <path class="m-brazo m-brazo--i" d="M22 52q-12 4-12 16" stroke="#c59645" stroke-width="4" fill="none" stroke-linecap="round"/>
        <path class="m-brazo m-brazo--d" d="M98 52q12 4 12 16" stroke="#c59645" stroke-width="4" fill="none" stroke-linecap="round"/>
        <rect x="38" y="94" width="10" height="12" rx="4" fill="#c59645"/><rect x="72" y="94" width="10" height="12" rx="4" fill="#c59645"/></g>`,
    },
    miga: {
      nombre: "Miga", descripcion: "Gata del mostrador",
      svg: `<g class="m-cuerpo">
        <path class="m-cola" d="M92 96q22-6 14-30" stroke="#475569" stroke-width="8" fill="none" stroke-linecap="round"/>
        <ellipse cx="60" cy="92" rx="30" ry="20" fill="#475569"/><ellipse cx="60" cy="96" rx="16" ry="12" fill="#e2e8f0"/>
        <path d="M28 36 32 8l22 18zM92 36 88 8 66 26z" fill="#475569"/><path d="M33 30 35 15l11 10zM87 30 85 15 74 25z" fill="#efc66e"/>
        <ellipse cx="60" cy="48" rx="34" ry="30" fill="#64748b"/>
        ${ojos(47, 73, 46, 6)}<path d="M57 55h6l-3 4z" fill="#f59e9e"/>${boca(60, 60, 6)}
        <g stroke="#e2e8f0" stroke-width="1.6" stroke-linecap="round" opacity=".8"><path d="M30 54h-14M31 59l-13 4M90 54h14M89 59l13 4"/></g>
        <path d="M38 74q22 10 44 0" stroke="#efc66e" stroke-width="5" fill="none" stroke-linecap="round"/><circle cx="60" cy="80" r="5" fill="#ffe2a0"/></g>`,
    },
    lumen: {
      nombre: "Lumen", descripcion: "Búho de las comparaciones",
      svg: `<g class="m-cuerpo">
        <path d="M30 30 26 12l18 12zM90 30l4-18-18 12z" fill="#8a6114"/>
        <ellipse cx="60" cy="64" rx="38" ry="44" fill="#a87a24"/><ellipse cx="60" cy="80" rx="24" ry="24" fill="#faf6ec"/>
        <g stroke="#c59645" stroke-width="2" fill="none" opacity=".6"><path d="M50 74q5 4 10 0q5 4 10 0M46 84q7 5 14 0q7 5 14 0"/></g>
        <circle cx="45" cy="46" r="15" fill="#faf6ec"/><circle cx="75" cy="46" r="15" fill="#faf6ec"/>
        <circle cx="45" cy="46" r="15" fill="none" stroke="#efc66e" stroke-width="3"/><circle cx="75" cy="46" r="15" fill="none" stroke="#efc66e" stroke-width="3"/>
        ${ojos(45, 75, 46, 6.5)}<path d="M55 58h10l-5 8z" fill="#efc66e"/>
        <path class="m-brazo m-brazo--i" d="M24 60q-8 16 4 30" stroke="#8a6114" stroke-width="7" fill="none" stroke-linecap="round"/>
        <path class="m-brazo m-brazo--d" d="M96 60q8 16-4 30" stroke="#8a6114" stroke-width="7" fill="none" stroke-linecap="round"/>
        <path d="M46 106h8M66 106h8" stroke="#efc66e" stroke-width="5" stroke-linecap="round"/></g>`,
    },
    zep: {
      nombre: "Zep", descripcion: "Visitante de otra galaxia",
      svg: `<g class="m-cuerpo">
        <path class="m-antena" d="M44 26 36 8M76 26l8-18" stroke="#14b8a6" stroke-width="3" stroke-linecap="round"/>
        <circle class="m-luz" cx="36" cy="8" r="5" fill="#efc66e"/><circle class="m-luz" cx="84" cy="8" r="5" fill="#efc66e"/>
        <path d="M60 18c26 0 40 18 40 38 0 22-18 34-40 34S20 78 20 56c0-20 14-38 40-38z" fill="#2dd4bf"/>
        <ellipse cx="60" cy="96" rx="22" ry="12" fill="#14b8a6"/><path d="M42 96h36" stroke="#efc66e" stroke-width="4" stroke-linecap="round"/>
        ${ojos(46, 74, 52, 8)}${boca(60, 70, 7)}
        <circle cx="34" cy="64" r="4" fill="#0f766e" opacity=".35"/><circle cx="86" cy="64" r="4" fill="#0f766e" opacity=".35"/>
        <path class="m-brazo m-brazo--i" d="M38 90q-14 2-16 14" stroke="#14b8a6" stroke-width="5" fill="none" stroke-linecap="round"/>
        <path class="m-brazo m-brazo--d" d="M82 90q14 2 16 14" stroke="#14b8a6" stroke-width="5" fill="none" stroke-linecap="round"/></g>`,
    },
  };

  // =========================================================
  //  STATE: un objeto por estado de ánimo
  // =========================================================
  /** Contrato y comportamiento por defecto. Cada estado redefine solo lo que cambia. */
  class EstadoMascota {
    constructor(clave, ojos, boca, camina = true) { this.clave = clave; this.ojos = ojos; this.boca = boca; this.camina = camina; }
    /** Lo que dice en este estado. */
    mensajes(m) { return m.consejos(); }
    entrar(m) {}
    salir(m) {}
    /** Llegan datos nuevos: por defecto se recalcula el ánimo. */
    alRecibirDatos(m) { m.cambiarA(m.estadoSegunDatos()); }
    alQuedarInactivo(m) { m.cambiarA(ESTADOS.descansando); }
    alVolver(m) {}
    /** Cliente: tocar a la mascota abre el chat (estado Conversando). Personal: siguiente consejo. */
    alTocar(m) { if (m.chat) m.cambiarA(ESTADOS.conversando); else m.siguienteMensaje(); }
  }

  class Saludando extends EstadoMascota {
    constructor() { super("saludando", "felices", "sonrisa"); }
    mensajes(m) { return [`¡Hola${m.nombreUsuario ? ", " + m.nombreUsuario : ""}! Soy ${m.personaje.nombre}. ${m.chat ? "Tócame para chatear: te recomiendo laptops y te explico pagos, envíos y pedidos. Con ⋯ eliges otro compañero." : "Toca ⋯ para elegir otro compañero u ocultarme."}`]; }
    entrar(m) { m.temporizar(6500, () => m.cambiarA(m.estadoSegunDatos())); }
    alRecibirDatos() {}   // primero saluda; después mira los datos
  }

  class Contento extends EstadoMascota {
    constructor() { super("contento", "abiertos", "sonrisa"); }
    mensajes(m) { return [...m.lector.logros(m.hechos), ...m.consejos()]; }
  }

  class Animando extends EstadoMascota {
    constructor() { super("animando", "abiertos", "sonrisa"); }
    mensajes(m) { return [...m.lector.animo(m.hechos), ...m.consejos()]; }
  }

  class Atento extends EstadoMascota {
    constructor() { super("atento", "abiertos", "o", false); }   // se detiene para avisar
    mensajes(m) { return m.lector.alertas(m.hechos); }
    entrar(m) { m.abrirGlobo(); }   // una alerta nueva siempre se muestra
  }

  class Celebrando extends EstadoMascota {
    constructor() { super("celebrando", "felices", "sonrisa", false); }
    mensajes(m) { return m.lector.celebracion(m.hechos); }
    entrar(m) { m.abrirGlobo(); m.temporizar(7000, () => m.cambiarA(m.estadoSegunDatos())); }
    alRecibirDatos() {}            // termina de festejar antes de mirar lo nuevo
    alQuedarInactivo() {}
  }

  class Descansando extends EstadoMascota {
    constructor() { super("descansando", "dormidos", "recta", false); }
    mensajes() { return ["Zzz… Mueve el mouse o toca la pantalla y vuelvo al trabajo."]; }
    entrar(m) { m.cerrarGlobo(); }
    alRecibirDatos() {}            // guarda los datos, pero sigue dormido
    alQuedarInactivo() {}
    alVolver(m) { m.cambiarA(m.estadoSegunDatos()); }
    alTocar(m) { if (m.chat) m.cambiarA(ESTADOS.conversando); else this.alVolver(m); }
  }

  /** Solo cliente: el chat está abierto (js/chat-mascota.js). Se queda quieta junto a la ventanita. */
  class Conversando extends EstadoMascota {
    constructor() { super("conversando", "felices", "sonrisa", false); }
    mensajes() { return ["Te escucho en el chat. Escríbeme tu pregunta."]; }
    entrar(m) { m.cerrarGlobo(); m.chat.abrir(); m.andar?.reiniciar(); }
    salir(m) { m.chat.cerrar(); }
    alRecibirDatos() {}            // no interrumpe la conversación; al cerrar mira los datos
    alQuedarInactivo() {}
    alTocar(m) { m.terminarChat(); }
  }

  const ESTADOS = {
    saludando: new Saludando(), contento: new Contento(), animando: new Animando(),
    atento: new Atento(), celebrando: new Celebrando(), descansando: new Descansando(), conversando: new Conversando(),
  };

  // =========================================================
  //  Lectores: de dónde salen los datos en cada área
  // =========================================================
  const plural = (n, uno, varios) => `${n} ${n === 1 ? uno : varios}`;
  const soles = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "USD" }).format(Number(n) || 0);

  /** Personal (vendedor y admin): /api/ventas/resumen. */
  const lectorPersonal = esAdmin => ({
    async leer() {
      const r = await fetch("/api/ventas/resumen");
      return r.ok ? this.desdeResumen(await r.json()) : null;
    },
    desdeResumen(d) {
      const n = e => Number((d.porEstado || []).find(x => x.estado === e)?.n || 0);
      const propio = esAdmin ? d.hoy : d.misVentasHoy;
      return { pendientes: n("CONFIRMADO") + n("PREPARANDO"), stockBajo: Number(d.totalStockBajo || 0), minimo: d.stockMinimo,
               ventasHoy: Number(propio?.n || 0), montoHoy: Number(propio?.monto || 0) };
    },
    hayAlerta: h => h.pendientes > 0 || h.stockBajo > 0,
    sinActividad: h => h.ventasHoy === 0,
    progreso: h => h.ventasHoy,
    alertas: h => [
      h.pendientes ? `Hay ${plural(h.pendientes, "pedido", "pedidos")} por atender (confirmados o en preparación). Revísalos en Pedidos.` : "",
      h.stockBajo ? `${plural(h.stockBajo, "modelo tiene", "modelos tienen")} ${h.minimo} unidades o menos. ${esAdmin ? "Repón desde Inventario." : "Avísale al administrador."}` : "",
    ].filter(Boolean),
    logros: h => [esAdmin ? `Hoy la tienda lleva ${plural(h.ventasHoy, "venta", "ventas")} por ${soles(h.montoHoy)}.` : `Llevas ${plural(h.ventasHoy, "venta", "ventas")} hoy por ${soles(h.montoHoy)}. ¡Buen ritmo!`],
    animo: () => [esAdmin ? "Todavía no hay ventas hoy. ¿Revisamos si conviene activar una campaña?" : "Aún no registras ventas hoy. Cuando entre un cliente, empieza en «Nueva venta»."],
    celebracion: h => [esAdmin ? `¡Nueva venta en la tienda! Hoy ya suman ${plural(h.ventasHoy, "venta", "ventas")}.` : `¡Venta registrada! Ya llevas ${plural(h.ventasHoy, "venta", "ventas")} hoy. 🎉`],
    consejos: esAdmin ? [
      "En Panel ves las laptops más comparadas y buscadas.",
      "Desde Campañas activas o pausas el Black Friday sin tocar precios.",
      "Alertas de stock: elige quién recibe el aviso cuando algo se acaba.",
      "Inventario tiene «Deshacer» por si te equivocas en un ajuste.",
    ] : [
      "En Nueva venta los filtros de un toque encuentran el equipo sin escribir su nombre.",
      "¿El cliente no tiene DNI a la mano? «Imprimir precios» le da la lista sin guardar nada.",
      "Una cotización vale 7 días; búscala en Cotizaciones y conviértela en venta.",
      "En Comparar pones lado a lado hasta cuatro laptops para el cliente.",
    ],
  });

  /** Cliente: carrito (contador de la cabecera). */
  const lectorCliente = {
    async leer() {
      const r = await fetch("/api/tienda/carrito");
      if (!r.ok) return null;
      const d = await r.json();
      return { carrito: (d.items || []).reduce((s, p) => s + Number(p.cantidad || 0), 0) };
    },
    hayAlerta: () => false,
    sinActividad: h => !h.carrito,
    progreso: h => h.carrito,
    alertas: () => [],
    logros: h => [`Tienes ${plural(h.carrito, "laptop", "laptops")} en el carrito. Cuando quieras, termina la compra desde Carrito.`],
    animo: () => ["¿No sabes cuál elegir? Responde el cuestionario del Inicio y te recomiendo una."],
    celebracion: () => ["¡Agregada al carrito! Puedes seguir mirando o pagar cuando quieras."],
    consejos: [
      "Marca «Comparar» en varias laptops y míralas lado a lado.",
      "En cada ficha, «Por dentro» te muestra la laptop en 3D.",
      "Los precios tachados son ofertas de campaña: el descuento ya está aplicado.",
      "En Pedidos sigues el estado de tu compra paso a paso.",
    ],
  };

  // =========================================================
  //  CONTEXTO
  // =========================================================
  const clavePref = u => "gamelab.mascota." + u;
  const leerPref = u => { try { return localStorage.getItem(clavePref(u)); } catch { return null; } };
  const guardarPref = (u, v) => { try { localStorage.setItem(clavePref(u), v); } catch { /* sin almacenamiento: solo esta visita */ } };
  const MOVIMIENTOS = { pasea: "Pasea", sigue: "Sigue el cursor", quieta: "Quieta" };

  class Mascota {
    constructor({ usuario, nombre, area }) {
      this.usuario = usuario; this.nombreUsuario = nombre; this.area = area;
      this.lector = area === "cliente" ? lectorCliente : lectorPersonal(area === "admin");
      this.hechos = null; this.estado = null; this.indice = 0; this.reloj = null; this.rotar = null;
      const pref = leerPref(usuario);
      this.oculta = pref === "oculta";
      this.personaje = PERSONAJES[pref] || PERSONAJES.bit;
      const mov = leerPref(usuario + ".mov");
      this.movimiento = MOVIMIENTOS[mov] ? mov : (reducido ? "quieta" : "pasea");
      this.montar();
      // El chatbot es solo para clientes (vendedor y admin siguen con los consejos del globo).
      if (area === "cliente" && window.GameLabChat) {
        this.chat = new window.GameLabChat(this);
        this.el.querySelector(".gl-mascota__figura").setAttribute("aria-label", "Abrir el chat con el asistente");
      }
      this.andar = new Andar(this);
      this.cambiarA(ESTADOS.saludando);
    }

    // ----- STATE: el contexto delega en el estado actual -----
    cambiarA(estado) {
      if (this.estado === estado) { this.pintarMensaje(); return; }
      clearTimeout(this.reloj);
      this.estado?.salir(this);
      this.estado = estado; this.indice = 0;
      this.el.dataset.estado = estado.clave;
      this.el.dataset.ojos = estado.ojos;
      this.el.dataset.boca = estado.boca;
      estado.entrar(this);
      this.pintarMensaje();
    }
    recibir(hechos) {
      const antes = this.hechos;
      this.hechos = hechos;
      // Subió el progreso (venta nueva / algo al carrito): se festeja, salvo en la primera lectura.
      if (antes && this.lector.progreso(hechos) > this.lector.progreso(antes) && this.estado !== ESTADOS.descansando && this.estado !== ESTADOS.conversando) { this.cambiarA(ESTADOS.celebrando); return; }
      this.estado.alRecibirDatos(this);
    }
    /** Regla de ánimo según los datos: alerta → Atento; sin actividad → Animando; si no, Contento. */
    estadoSegunDatos() {
      const h = this.hechos;
      if (!h) return ESTADOS.contento;
      if (this.lector.hayAlerta(h)) return ESTADOS.atento;
      return this.lector.sinActividad(h) ? ESTADOS.animando : ESTADOS.contento;
    }
    consejos() { return this.lector.consejos; }
    temporizar(ms, fn) { clearTimeout(this.reloj); this.reloj = setTimeout(fn, ms); }

    // ----- Globo -----
    mensajeActual() { const lista = this.estado.mensajes(this); return lista.length ? lista[this.indice % lista.length] : ""; }
    pintarMensaje() { this.texto.textContent = this.mensajeActual(); }
    siguienteMensaje() { this.indice++; this.pintarMensaje(); this.abrirGlobo(); }
    /** El globo se recoge solo a los 12 s (las alertas se quedan) para no tapar el contenido. */
    abrirGlobo() {
      if (this.oculta) return;
      this.globo.hidden = false;
      clearTimeout(this.recoger);
      this.recoger = setTimeout(() => { if (this.estado !== ESTADOS.atento) this.cerrarGlobo(); }, 12000);
    }
    cerrarGlobo() { this.globo.hidden = true; }

    // ----- Chat (solo cliente) -----
    terminarChat() { if (this.estado === ESTADOS.conversando) this.cambiarA(this.estadoSegunDatos()); }
    /** Cada respuesta del asistente: un saltito; si no entendió, ladea la cabeza. */
    alResponderChat(intencion) {
      const clase = intencion === "ayuda" || intencion === "error" ? "is-dudando" : "is-respondiendo";
      this.el.classList.remove("is-dudando", "is-respondiendo");
      void this.el.offsetWidth;
      this.el.classList.add(clase);
      clearTimeout(this.reaccion);
      this.reaccion = setTimeout(() => this.el.classList.remove(clase), 1300);
    }

    // ----- DOM -----
    montar() {
      const el = this.el = document.createElement("aside");
      el.className = "gl-mascota";
      el.setAttribute("aria-label", "Mascota de ayuda");
      el.innerHTML = `
        <div class="gl-mascota__globo" role="status" aria-live="polite">
          <button type="button" class="gl-mascota__x" aria-label="Cerrar mensaje">×</button>
          <p class="gl-mascota__texto"></p>
          <button type="button" class="gl-mascota__mas">Otro consejo →</button>
        </div>
        <button type="button" class="gl-mascota__figura" aria-label="Pedir un consejo"><svg viewBox="0 0 120 120" aria-hidden="true"></svg><span class="gl-mascota__zz" aria-hidden="true">z</span><span class="gl-mascota__alerta" aria-hidden="true">!</span></button>
        <button type="button" class="gl-mascota__menu" aria-haspopup="true" aria-expanded="false" aria-label="Elegir mascota">⋯</button>
        <div class="gl-mascota__selector" role="menu" hidden>
          <p>Elige tu compañero</p>
          <div class="gl-mascota__opciones">${Object.entries(PERSONAJES).map(([id, p]) => `
            <button type="button" role="menuitemradio" data-elegir="${id}" aria-checked="false"><svg viewBox="0 0 120 120" aria-hidden="true">${p.svg}</svg><b>${esc(p.nombre)}</b><small>${esc(p.descripcion)}</small></button>`).join("")}
          </div>
          <p class="gl-mascota__sub">Movimiento</p>
          <div class="gl-mascota__mov">${Object.entries(MOVIMIENTOS).map(([id, t]) => `<button type="button" role="menuitemradio" data-mover="${id}" aria-checked="false">${t}</button>`).join("")}</div>
          <button type="button" class="gl-mascota__ocultar" role="menuitem" data-elegir="oculta">Ocultar mascota</button>
        </div>
        <button type="button" class="gl-mascota__mostrar" hidden>Mostrar mascota</button>`;
      document.body.append(el);
      this.globo = el.querySelector(".gl-mascota__globo");
      this.texto = el.querySelector(".gl-mascota__texto");
      this.selector = el.querySelector(".gl-mascota__selector");
      this.menu = el.querySelector(".gl-mascota__menu");
      this.pintarPersonaje();

      el.querySelector(".gl-mascota__figura").addEventListener("click", () => this.estado.alTocar(this));
      el.querySelector(".gl-mascota__mas").addEventListener("click", () => this.siguienteMensaje());
      el.querySelector(".gl-mascota__x").addEventListener("click", () => this.cerrarGlobo());
      el.querySelector(".gl-mascota__mostrar").addEventListener("click", () => this.elegir(Object.keys(PERSONAJES).find(k => PERSONAJES[k] === this.personaje)));
      this.menu.addEventListener("click", () => this.abrirSelector(this.selector.hidden));
      el.querySelectorAll("[data-elegir]").forEach(b => b.addEventListener("click", () => this.elegir(b.dataset.elegir)));
      el.querySelectorAll("[data-mover]").forEach(b => b.addEventListener("click", () => {
        this.movimiento = b.dataset.mover; guardarPref(this.usuario + ".mov", this.movimiento); this.pintarPersonaje(); this.andar?.reiniciar();
      }));
      document.addEventListener("click", e => { if (!this.selector.hidden && !el.contains(e.target)) this.abrirSelector(false); });
      document.addEventListener("keydown", e => { if (e.key === "Escape" && !this.selector.hidden) { this.abrirSelector(false); this.menu.focus(); } });
      this.aplicarVisibilidad();
    }
    pintarPersonaje() {
      this.el.querySelector(".gl-mascota__figura svg").innerHTML = this.personaje.svg;
      this.chat?.pintarAvatar();
      this.el.dataset.personaje = this.personaje.nombre.toLowerCase();
      this.el.querySelectorAll("[data-elegir]").forEach(b => b.setAttribute("aria-checked", String(PERSONAJES[b.dataset.elegir] === this.personaje && !this.oculta)));
      this.el.querySelectorAll("[data-mover]").forEach(b => b.setAttribute("aria-checked", String(b.dataset.mover === this.movimiento)));
    }
    abrirSelector(abrir) {
      this.selector.hidden = !abrir;
      this.menu.setAttribute("aria-expanded", String(abrir));
      if (abrir) this.selector.querySelector('[aria-checked="true"], [data-elegir]').focus();
    }
    elegir(id) {
      guardarPref(this.usuario, id);
      this.oculta = id === "oculta";
      if (!this.oculta) { this.personaje = PERSONAJES[id] || PERSONAJES.bit; this.pintarPersonaje(); this.indice = 0; this.pintarMensaje(); }
      this.abrirSelector(false);
      this.aplicarVisibilidad();
    }
    aplicarVisibilidad() {
      this.el.classList.toggle("is-oculta", this.oculta);
      this.el.querySelector(".gl-mascota__mostrar").hidden = !this.oculta;
      if (this.oculta) { this.terminarChat(); this.cerrarGlobo(); } else this.abrirGlobo();
      this.pintarPersonaje();
    }
  }

  // =========================================================
  //  Movimiento: pasear por el pie o seguir al cursor (los ojos siempre lo miran)
  // =========================================================
  class Andar {
    constructor(m) {
      this.m = m; this.x = 0; this.y = 0; this.meta = null; this.pausa = 0; this.cursor = null; this.encima = false; this.previo = performance.now();
      addEventListener("pointermove", e => { if (e.pointerType !== "touch") this.cursor = { x: e.clientX, y: e.clientY }; }, { passive: true });
      m.el.addEventListener("pointerenter", () => { this.encima = true; });
      m.el.addEventListener("pointerleave", () => { this.encima = false; });
      addEventListener("resize", () => this.reiniciar());
      requestAnimationFrame(t => this.paso(t));
    }
    reiniciar() { this.meta = null; this.pausa = 0; if (this.m.movimiento === "quieta" || !this.permitido()) { this.x = 0; this.y = 0; this.aplicar(false); } }
    /** Pantallas chicas, mascota oculta o selector abierto: no se mueve. */
    permitido() { return innerWidth > 900 && !this.m.oculta && this.m.selector.hidden && !this.m.chat?.abierto; }
    /** Centro de la figura sin desplazamiento (anclada abajo a la derecha). */
    base() { const f = this.m.el.querySelector(".gl-mascota__figura").getBoundingClientRect(); return { x: f.left + f.width / 2 - this.x, y: f.top + f.height / 2 - this.y, r: f.width / 2 }; }
    paso(t) {
      const dt = Math.min(0.05, (t - this.previo) / 1000); this.previo = t;
      const m = this.m, b = this.base();
      this.mirar(b);
      let moviendo = false;
      if (m.movimiento !== "quieta" && m.estado.camina && this.permitido() && !this.encima) {
        const minX = -(b.x - b.r - 16), minY = -(b.y - b.r - 90);          // no sale de la pantalla ni tapa la cabecera
        let destino = null, vel = 70;
        if (m.movimiento === "pasea") {
          // Pasea arriba y abajo por el margen derecho (no cruza las tarjetas del contenido).
          if (!this.meta && t > this.pausa) this.meta = { x: -Math.random() * 10, y: Math.max(minY, -innerHeight * .55) * Math.random() };
          destino = this.meta;
        } else if (this.cursor) {
          // Se queda a ~110 px del puntero: así nunca queda debajo y se le puede hacer clic acercándose.
          const dx = this.cursor.x - (b.x + this.x), dy = this.cursor.y - (b.y + this.y), d = Math.hypot(dx, dy);
          if (d > 150) destino = { x: this.x + dx * (1 - 110 / d), y: this.y + dy * (1 - 110 / d) };
          vel = Math.min(420, 90 + d);
        }
        if (destino) {
          destino = { x: Math.max(minX, Math.min(0, destino.x)), y: Math.max(minY, Math.min(0, destino.y)) };
          const dx = destino.x - this.x, dy = destino.y - this.y, d = Math.hypot(dx, dy);
          if (d < 2) { if (this.meta) { this.meta = null; this.pausa = t + 4000 + Math.random() * 7000; } }
          else { const k = Math.min(1, vel * dt / d); this.x += dx * k; this.y += dy * k; moviendo = true; if (Math.abs(dx) > 1) this.dir = dx < 0 ? -1 : 1; }
        }
      }
      this.aplicar(moviendo);
      requestAnimationFrame(n => this.paso(n));
    }
    aplicar(moviendo) {
      const el = this.m.el;
      el.style.translate = this.x || this.y ? `${this.x.toFixed(1)}px ${this.y.toFixed(1)}px` : "";
      el.classList.toggle("is-caminando", moviendo);

      el.classList.toggle("is-hacia-izq", moviendo && this.dir < 0);
      // En la mitad izquierda de la pantalla el globo se abre hacia la derecha.
      el.classList.toggle("is-izquierda", el.getBoundingClientRect().right < innerWidth / 2);
    }
    mirar(b) {
      const fig = this.m.el.querySelector(".gl-mascota__figura");
      if (!this.cursor) return;
      const dx = this.cursor.x - (b.x + this.x), dy = this.cursor.y - (b.y + this.y), d = Math.hypot(dx, dy) || 1;
      fig.style.setProperty("--mx", (dx / d * 2.6).toFixed(2) + "px");
      fig.style.setProperty("--my", (dy / d * 2.2).toFixed(2) + "px");
    }
  }

  // =========================================================
  //  Marca de agua y arranque
  // =========================================================
  function marcaDeAgua() {
    if (document.querySelector(".gl-marca-agua")) return;
    const m = document.createElement("div");
    m.className = "gl-marca-agua";
    m.setAttribute("aria-hidden", "true");
    document.body.prepend(m);
  }

  async function iniciar() {
    marcaDeAgua();
    let yo;
    try { const r = await fetch("/api/me"); if (!r.ok) return; yo = (await r.json()).usuario; } catch { return; }
    if (!yo?.usuario) return;
    const area = yo.rol === "ADMIN" ? "admin" : yo.rol === "VENDEDOR" ? "vendedor" : "cliente";
    document.body.dataset.mascotaArea = area;
    const m = new Mascota({ usuario: yo.usuario, nombre: String(yo.nombre || "").split(" ")[0], area });
    window.GameLabMascota.actual = m;

    const leer = () => m.lector.leer().then(h => { if (h) m.recibir(h); }).catch(() => {});
    leer();
    setInterval(leer, 90000);
    // El Inicio del vendedor ya trae el resumen: lo reusa sin otra llamada.
    window.addEventListener("gamelab:resumen", e => { if (m.lector.desdeResumen) m.recibir(m.lector.desdeResumen(e.detail)); });
    // El carrito avisa al cambiar (tienda.js actualiza #badgeCarrito).
    const badge = document.getElementById("badgeCarrito");
    if (badge && area === "cliente") new MutationObserver(() => { const n = Number(badge.textContent) || 0; if (!m.hechos || m.hechos.carrito !== n) m.recibir({ carrito: n }); }).observe(badge, { childList: true, characterData: true, subtree: true });

    // Inactividad → Descansando; cualquier gesto → alVolver().
    let inactivo = null;
    const despertar = () => {
      clearTimeout(inactivo);
      inactivo = setTimeout(() => m.estado.alQuedarInactivo(m), 180000);
      if (m.estado === ESTADOS.descansando) m.estado.alVolver(m);
    };
    ["pointerdown", "keydown", "mousemove", "scroll"].forEach(t => addEventListener(t, despertar, { passive: true }));
    despertar();
    // Fuera del Inicio, el globo se recoge para no tapar el trabajo (las alertas sí se muestran).
    const enInicio = () => /^#?\/?(inicio|panel)?$/.test(location.hash.replace(/^#\//, "")) || location.hash === "";
    const alNavegar = () => { m.el.classList.toggle("is-compacta", !enInicio()); if (!enInicio() && m.estado !== ESTADOS.atento) m.cerrarGlobo(); };
    addEventListener("hashchange", alNavegar);
    alNavegar();
  }

  window.GameLabMascota = { PERSONAJES, ESTADOS, EstadoMascota, Mascota, Andar, reducido };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
