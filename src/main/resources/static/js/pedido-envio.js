/* ===== Envío y seguimiento del pedido (compartido por la tienda del cliente, el admin y el vendedor) =====
   Entrega.montar: departamento → provincia → distrito y opciones de envío. El costo y las fechas
   los calcula el servidor (/api/tienda/envio, patrón Strategy); aquí solo se dibujan.
   Seguimiento.linea: la línea de estado Recibido → Pagado → Preparando → Enviado → Entregado. */
(() => {
  "use strict";
  const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const usd = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "USD" }).format(Number(n) || 0);
  /** "2026-11-17" → "mar. 17 nov." (sin desfase de zona horaria). */
  const dia = iso => { if (!iso) return ""; const [y, m, d] = String(iso).slice(0, 10).split("-").map(Number); return new Date(y, m - 1, d).toLocaleDateString("es-PE", { weekday: "short", day: "numeric", month: "short" }); };
  const rango = (desde, hasta) => !desde ? "" : desde === hasta || !hasta ? dia(desde) : `entre el ${dia(desde)} y el ${dia(hasta)}`;
  /** "2026-11-14 08:43:41" → "14 nov., 08:43". */
  const momento = s => { if (!s) return ""; const [f, h = ""] = String(s).split(" "); const [y, m, d] = f.split("-").map(Number); return new Date(y, m - 1, d).toLocaleDateString("es-PE", { day: "numeric", month: "short" }) + (h ? ", " + h.slice(0, 5) : ""); };

  const ENVIOS = { RECOJO: "Recojo en tienda", LIMA: "Delivery GameLab (Lima y Callao)", OLVA: "Olva Courier a domicilio", SHALOM: "Shalom, recojo en agencia" };
  const envioTexto = p => ENVIOS[p.envio_tipo] || (p.entrega === "RECOJO" ? "Recojo en tienda" : "Envío a domicilio");

  // =========================================================
  //  Formulario de entrega
  // =========================================================
  let ubigeo = null;
  async function cargarUbigeo() {
    if (!ubigeo) { const r = await fetch("/api/tienda/ubigeo"); if (!r.ok) throw new Error("No se pudo cargar la lista de departamentos"); ubigeo = await r.json(); }
    return ubigeo;
  }
  const opciones = (lista, elegido, vacio) => `<option value="">${esc(vacio)}</option>` + lista.map(v => `<option${v === elegido ? " selected" : ""}>${esc(v)}</option>`).join("");

  /**
   * f: el formulario. Debe tener select[name=departamento], select[name=provincia],
   * select.js-distrito-lista y input.js-distrito-texto (ambos name=distrito; solo uno habilitado),
   * y el contenedor caja (radios name=envio). subtotal() da el monto actual; alCambiar(opcion) avisa la elegida.
   */
  function montar(f, caja, { subtotal = () => 0, alCambiar = () => {} } = {}) {
    const dep = f.elements.departamento, prov = f.elements.provincia;
    const lista = f.querySelector(".js-distrito-lista"), texto = f.querySelector(".js-distrito-texto");
    let elegidas = [], turno = 0, preferida = null;   // preferida: la que tocó la persona; sobrevive a cada nueva cotización

    function distritos() {
      const d = ubigeo.distritos[dep.value + "|" + prov.value];
      lista.hidden = lista.disabled = !d; texto.hidden = texto.disabled = !!d;
      if (d) lista.innerHTML = opciones(d, lista.value, "Elige el distrito");
      else if (prov.value && !texto.value) texto.placeholder = "Por ejemplo: " + prov.value;
    }
    function elegida() { const r = f.querySelector("input[name=envio]:checked"); return elegidas.find(o => o.clave === r?.value) || null; }
    function pintar(msg) {
      if (msg) { caja.innerHTML = `<p class="muted envio-aviso">${esc(msg)}</p>`; alCambiar(null); return; }
      const previa = elegidas.some(o => o.clave === preferida) ? preferida : null;
      caja.innerHTML = elegidas.map((o, i) => `<label class="envio-op">
          <input type="radio" name="envio" value="${esc(o.clave)}" required${o.clave === previa || (!previa && i === 0) ? " checked" : ""}>
          <span class="envio-op__cuerpo"><span class="envio-op__titulo">${esc(o.etiqueta)}</span>
            <span class="envio-op__fecha">Llega ${esc(rango(o.desde, o.hasta))}</span>
            <small>${esc(o.detalle)}</small></span>
          <b class="envio-op__precio">${Number(o.costo) ? usd(o.costo) : "Gratis"}</b></label>`).join("");
      alCambiar(elegida());
    }
    async function cotizar() {
      if (!dep.value || !prov.value) { elegidas = []; pintar("Elige departamento y provincia para ver quién te lo lleva, cuánto cuesta y cuándo llega."); return; }
      const t = ++turno;
      if (!caja.querySelector("input")) caja.innerHTML = '<p class="muted envio-aviso">Calculando opciones de envío…</p>';
      caja.setAttribute("aria-busy", "true");
      try {
        const r = await fetch(`/api/tienda/envio?${new URLSearchParams({ departamento: dep.value, provincia: prov.value, subtotal: subtotal() })}`);
        const d = await r.json(); if (!r.ok) throw new Error(d.error || "No se pudo cotizar el envío");
        if (t !== turno) return;
        elegidas = d.opciones.filter(o => o.clave !== "RECOJO");
        pintar(elegidas.length ? "" : "No hay envío disponible a ese destino.");
      } catch (e) { if (t === turno) pintar(e.message); }
      finally { if (t === turno) caja.removeAttribute("aria-busy"); }
    }
    dep.addEventListener("change", () => { prov.innerHTML = opciones(ubigeo.departamentos[dep.value] || [], "", "Elige la provincia"); texto.value = ""; distritos(); cotizar(); });
    prov.addEventListener("change", () => { texto.value = ""; distritos(); cotizar(); });
    caja.addEventListener("change", () => { preferida = elegida()?.clave || null; alCambiar(elegida()); });

    const listo = cargarUbigeo().then(() => {
      dep.innerHTML = opciones(Object.keys(ubigeo.departamentos), dep.value, "Elige el departamento");
      prov.innerHTML = opciones(ubigeo.departamentos[dep.value] || [], prov.value, "Elige la provincia");
      distritos(); cotizar();
    }).catch(e => pintar(e.message));

    return {
      listo, cotizar, elegida,
      /** Coloca un destino (por ejemplo, Lima / Lima / Miraflores) y vuelve a cotizar. */
      async fijar(d, p, dist) {
        await listo;
        if (!ubigeo.departamentos[d]) return;
        dep.value = d; prov.innerHTML = opciones(ubigeo.departamentos[d], p, "Elige la provincia"); distritos();
        if (dist) { if (!lista.disabled) lista.value = dist; else texto.value = dist; }
        await cotizar();
      },
    };
  }

  /** Recojo en tienda: dirección, horario y desde cuándo está listo (lo calcula el servidor). */
  async function recojo() {
    const r = await fetch("/api/tienda/envio"); const d = await r.json();
    return d.opciones?.find(o => o.clave === "RECOJO") || null;
  }

  // =========================================================
  //  Línea de estado
  // =========================================================
  /** Momento de cada paso a partir del historial (los mensajes los escribe el STATE). */
  function momentos(p, eventos) {
    const busca = re => eventos.find(e => re.test(e.mensaje))?.creado || "";
    return [p.creado, busca(/aprobado|confirmado/i), busca(/Estado: PREPARANDO/), busca(/Estado: (ENVIADO|LISTO_RECOJO)/), busca(/Estado: ENTREGADO/)];
  }
  const INDICE = { PENDIENTE: 0, POR_VERIFICAR: 1, CONFIRMADO: 1, PREPARANDO: 2, ENVIADO: 3, LISTO_RECOJO: 3, ENTREGADO: 4 };

  function linea(p, eventos = []) {
    const recojo = p.entrega === "RECOJO", contra = p.pago === "CONTRA_ENTREGA" || p.pago === "COBRADO_PRUEBA";
    const cancelado = p.estado === "CANCELADO";
    const cuando = momentos(p, eventos);
    const pasos = [
      ["Pedido recibido", p.numero || ""],
      p.estado === "POR_VERIFICAR" ? ["Verificando pago", "Revisamos tu Yape o Plin"] : [contra ? "Confirmado" : "Pagado", contra ? "Pagas al recibir" : ""],
      ["Preparando", "Revisión y empaque"],
      recojo ? ["Listo para recoger", "Av. Arequipa 2450, Lince"] : ["Enviado", p.seguimiento ? `${p.transportista} · guía ${p.seguimiento}` : envioTexto(p)],
      [recojo ? "Recogido" : "Entregado", ""],
    ];
    // Un pedido cancelado se queda en el paso donde estaba (solo se cancela antes del pago).
    const actual = cancelado ? 0 : INDICE[p.estado] ?? 0;
    const estimado = p.entrega_hasta && p.estado !== "ENTREGADO" && !cancelado ? `Estimado: ${rango(p.entrega_desde, p.entrega_hasta)}` : "";
    return `<ol class="estado-linea${cancelado ? " is-cancelada" : ""}" aria-label="Estado del pedido">${pasos.map(([titulo, sub], i) => {
      const clase = cancelado ? (i === 0 ? "is-hecho" : "") : i < actual || p.estado === "ENTREGADO" ? "is-hecho" : i === actual ? "is-actual" : "";
      const fecha = (i <= actual || p.estado === "ENTREGADO") && !cancelado ? momento(cuando[i]) : i === 0 ? momento(cuando[0]) : i === 4 ? estimado : "";
      return `<li class="${clase}"${i === actual && !cancelado ? ' aria-current="step"' : ""}><span class="estado-linea__punto" aria-hidden="true">${clase === "is-hecho" ? "✓" : i + 1}</span>
        <span class="estado-linea__titulo">${esc(titulo)}</span>${sub ? `<small>${esc(sub)}</small>` : ""}${fecha ? `<small class="estado-linea__fecha">${esc(fecha)}</small>` : ""}</li>`;
    }).join("")}${cancelado ? '<li class="is-cancelado"><span class="estado-linea__punto" aria-hidden="true">✕</span><span class="estado-linea__titulo">Cancelado</span><small>Unidades devueltas al stock</small></li>' : ""}</ol>`;
  }

  /** Línea corta para las listas: "Olva Courier a domicilio · llega entre el … y el …". */
  function resumen(p) {
    const fin = p.estado === "ENTREGADO" ? "entregado" : p.estado === "CANCELADO" ? "" : p.entrega_desde ? (p.entrega === "RECOJO" ? "listo " : "llega ") + rango(p.entrega_desde, p.entrega_hasta) : "";
    return [envioTexto(p), fin].filter(Boolean).join(" · ");
  }

  /** Bloque de comprobante: número emitido o aviso de que se emite al pagar. */
  function comprobante(p, url) {
    // Sin SUNAT: comprobante de compra interno (los pedidos antiguos conservan su boleta o factura de prueba).
    const factura = p.comprobante === "FACTURA", nombre = !p.comprobante_numero || p.comprobante_numero.startsWith("CP-") ? "Comprobante de compra" : factura ? "Factura (prueba)" : "Boleta (prueba)";
    return `<div class="comprobante-box"><span class="eyebrow">${nombre}</span>
      ${p.comprobante_numero ? `<strong>${esc(p.comprobante_numero)}</strong>` : `<strong>Se emite al confirmar el pago</strong>`}
      <small>${factura ? `RUC ${esc(p.ruc)} · ${esc(p.razon_social)}` : `A nombre de ${esc(p.nombre)}${p.dni ? " · DNI " + esc(p.dni) : ""}`}</small>
      <a class="btn btn--ghost no-print" href="${esc(url)}" target="_blank" rel="noopener">${p.comprobante_numero ? "Ver e imprimir" : "Ver nota de pedido"}</a></div>`;
  }

  window.Entrega = { montar, recojo, dia, rango, envioTexto };
  window.Seguimiento = { linea, resumen, comprobante, momento };
})();
