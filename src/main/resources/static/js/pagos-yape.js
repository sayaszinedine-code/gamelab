/* ============================================================
   GameLab · Cobro real con Yape y Plin (verificación manual)
   - Administrador (#/cobros): sube su QR, nombre, número y tipo de cambio, y verifica pagos.
   - Vendedor (#/verificar): verifica pagos.
   - Cliente: tienda.js usa PagosYape.config() y PagosYape.comprimir() en el checkout.
   API en server/YapeHandler.java. Yape no tiene API para cuentas personales: el dueño
   revisa el pago en su app y aquí pulsa Aprobar o Rechazar.
   ============================================================ */
window.PagosYape = (() => {
  "use strict";
  const esc = v => String(v ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const usd = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "USD" }).format(Number(n) || 0);
  const pen = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(Number(n) || 0);
  /** Monto en soles que debe aparecer en el Yape: total en USD × tipo de cambio, redondeado al céntimo hacia arriba. */
  const soles = (totalUsd, tc) => Math.ceil(Number(totalUsd) * Number(tc || 3.75) * 100 - 1e-6) / 100;
  const hace = s => { const t = new Date(String(s).replace(" ", "T")); const min = Math.round((Date.now() - t) / 60000); return isNaN(min) ? s : min < 1 ? "hace un momento" : min < 60 ? `hace ${min} min` : min < 1440 ? `hace ${Math.round(min / 60)} h` : t.toLocaleDateString("es-PE", { day: "numeric", month: "short" }); };
  const MOTIVOS = ["No llegó el pago al Yape", "El monto no coincide", "El número de operación no coincide"];

  async function api(ruta, cuerpo) {
    const r = await fetch("/api/yape" + ruta, cuerpo ? { method: "POST", body: new URLSearchParams(cuerpo) } : {});
    if (r.status === 401) { location.href = "/login.html"; throw new Error("Inicia sesión nuevamente"); }
    const d = await r.json().catch(() => ({}));
    if (!r.ok || d.ok === false) throw new Error(d.error || "No se pudo completar la operación");
    return d;
  }
  let cfg = null;
  async function config(nuevo) { if (!cfg || nuevo) cfg = await api(""); return cfg; }
  const qrUrl = c => "/api/yape/qr?v=" + encodeURIComponent(c.version || "1");

  /** Reduce una foto (captura del voucher) a JPEG de 1400 px como máximo para que suba rápido. */
  function comprimir(archivo, max = 1400, calidad = 0.82) {
    return new Promise((ok, mal) => {
      if (!archivo || !/^image\/(png|jpeg|webp)$/.test(archivo.type)) { mal(new Error("Sube una imagen PNG, JPG o WebP")); return; }
      const url = URL.createObjectURL(archivo), img = new Image();
      img.onload = () => {
        const k = Math.min(1, max / Math.max(img.width, img.height)), c = document.createElement("canvas");
        c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
        const g = c.getContext("2d"); g.fillStyle = "#fff"; g.fillRect(0, 0, c.width, c.height); g.drawImage(img, 0, 0, c.width, c.height);
        URL.revokeObjectURL(url); ok(c.toDataURL("image/jpeg", calidad));
      };
      img.onerror = () => { URL.revokeObjectURL(url); mal(new Error("No se pudo leer la imagen")); };
      img.src = url;
    });
  }
  /** El QR se guarda en PNG (nítido); solo se achica si es muy grande. */
  function leerQr(archivo) {
    return new Promise((ok, mal) => {
      if (!archivo || !/^image\/(png|jpeg|webp)$/.test(archivo.type)) { mal(new Error("Sube una imagen PNG, JPG o WebP")); return; }
      if (archivo.size <= 900_000) { const fr = new FileReader(); fr.onload = () => ok(fr.result); fr.onerror = () => mal(new Error("No se pudo leer la imagen")); fr.readAsDataURL(archivo); return; }
      comprimir(archivo, 1200, 0.92).then(ok, mal);
    });
  }

  // =========================================================
  //  Contador (insignia en el menú del admin y del vendedor)
  // =========================================================
  let reloj = null;
  async function contador() {
    try {
      const { pendientes } = await api("/contador");
      document.querySelectorAll("[data-yape-contador]").forEach(b => { b.textContent = pendientes; b.hidden = !pendientes; });
      document.dispatchEvent(new CustomEvent("gamelab:yape", { detail: { pendientes } }));
    } catch { /* sin conexión: se reintenta en el próximo ciclo */ }
  }
  function vigilar() { contador(); clearInterval(reloj); reloj = setInterval(contador, 45000); }

  // =========================================================
  //  Lista de pagos por verificar
  // =========================================================
  function tarjeta(p, tc) {
    const monto = soles(p.total, tc), app = p.app === "PLIN" ? "Plin" : "Yape";
    return `<article class="yv-item" data-pedido="${esc(p.id)}">
      <div class="yv-item__cab"><span class="yv-app yv-app--${esc(p.app.toLowerCase())}">${app}</span><b>Pedido ${esc(p.numero)}</b><small>${esc(hace(p.creado))}</small></div>
      <div class="yv-item__cuerpo">
        <div class="yv-monto"><small>Debe llegarte</small><strong>${esc(pen(monto))}</strong><span>${esc(usd(p.total))} × ${esc(tc)}</span></div>
        <dl class="yv-datos">
          <div><dt>Operación</dt><dd><b class="yv-mono">${esc(p.operacion)}</b> <button type="button" class="yv-copiar" data-yv-copiar="${esc(p.operacion)}">Copiar</button></dd></div>
          <div><dt>Cliente</dt><dd>${esc(p.nombre)}${p.dni ? ` · DNI ${esc(p.dni)}` : ""}</dd></div>
          <div><dt>Celular</dt><dd>${esc(p.telefono)}</dd></div>
        </dl>
        ${p.captura === "1" ? `<a class="yv-captura" href="/api/yape/captura?id=${encodeURIComponent(p.pago_id)}" target="_blank" rel="noopener" title="Abrir la captura"><img src="/api/yape/captura?id=${encodeURIComponent(p.pago_id)}" alt="Captura del pago de ${esc(p.nombre)}" loading="lazy"></a>` : '<div class="yv-captura yv-captura--vacia">Sin captura</div>'}
      </div>
      <p class="yv-ayuda">Abre tu ${app === "Plin" ? "Yape (los pagos de Plin también llegan ahí)" : "Yape"} → <b>Movimientos</b> y busca ${esc(pen(monto))} con la operación ${esc(p.operacion)}.</p>
      <div class="yv-acciones"><button type="button" class="btn btn--primary" data-yv-aprobar="${esc(p.id)}">✓ Sí llegó, aprobar</button><button type="button" class="btn btn--ghost" data-yv-rechazar="${esc(p.id)}">No llegó</button></div>
      <form class="yv-rechazo" data-yv-motivo="${esc(p.id)}" hidden>
        <p>¿Por qué lo rechazas? El cliente lo verá y podrá enviar otra operación.</p>
        <div class="yv-chips">${MOTIVOS.map(m => `<button type="button" data-yv-chip="${esc(m)}">${esc(m)}</button>`).join("")}</div>
        <label>Motivo<input name="motivo" required minlength="4" maxlength="160" placeholder="Escribe o elige un motivo"></label>
        <div class="yv-acciones"><button class="btn btn--primary" type="submit">Rechazar pago</button><button type="button" class="btn btn--ghost" data-yv-cancelar>Cancelar</button></div>
      </form>
    </article>`;
  }
  async function lista(caja) {
    caja.innerHTML = '<div class="shop-loading"><span class="shop-loading__dot" aria-hidden="true"></span>Cargando pagos…</div>';
    const [d, c] = await Promise.all([api("/pendientes"), config(true)]);
    caja.dataset.yvLista = "1";
    caja.innerHTML = d.items.length
      ? `<div class="yv-lista">${d.items.map(p => tarjeta(p, c.tipoCambio)).join("")}</div>`
      : `<div class="yv-vacio"><span aria-hidden="true">✓</span><h3>Todo al día</h3><p>No hay pagos por verificar. Cuando un cliente pague con Yape o Plin aparecerá aquí y en el contador del menú.</p>${c.activo ? "" : '<p class="yv-aviso">El cobro con Yape está apagado: los clientes ven la simulación hasta que subas tu QR.</p>'}</div>`;
    contador();
  }
  async function decidir(caja, id, decision, motivo, aviso) {
    const item = caja.querySelector(`[data-pedido="${CSS.escape(id)}"]`);
    item?.querySelectorAll("button").forEach(b => { b.disabled = true; });
    try {
      await api("/verificar", { id, decision, motivo: motivo || "" });
      aviso(decision === "aprobar" ? "Pago aprobado. El pedido quedó confirmado y avisamos al cliente." : "Pago rechazado. El cliente verá el motivo y podrá reintentar.");
      await lista(caja);
    } catch (e) { aviso(e.message); item?.querySelectorAll("button").forEach(b => { b.disabled = false; }); }
  }
  /** Conecta los botones de una lista (se llama una vez por contenedor). */
  function conectar(caja, aviso = () => {}) {
    caja.addEventListener("click", e => {
      const b = e.target.closest("button"); if (!b) return;
      if (b.dataset.yvCopiar) { navigator.clipboard?.writeText(b.dataset.yvCopiar).then(() => aviso("Copiado: " + b.dataset.yvCopiar)); return; }
      if (b.dataset.yvAprobar) { decidir(caja, b.dataset.yvAprobar, "aprobar", "", aviso); return; }
      if (b.dataset.yvRechazar) { const f = caja.querySelector(`[data-yv-motivo="${CSS.escape(b.dataset.yvRechazar)}"]`); f.hidden = false; f.elements.motivo.focus(); return; }
      if (b.dataset.yvChip) { const f = b.closest("form"); f.elements.motivo.value = b.dataset.yvChip; return; }
      if (b.hasAttribute("data-yv-cancelar")) { b.closest("form").hidden = true; }
    });
    caja.addEventListener("submit", e => {
      const f = e.target.closest("[data-yv-motivo]"); if (!f) return;
      e.preventDefault(); decidir(caja, f.dataset.yvMotivo, "rechazar", f.elements.motivo.value, aviso);
    });
  }

  // =========================================================
  //  Ajustes del administrador
  // =========================================================
  let qrNuevo = "";
  async function ajustes(caja, aviso = () => {}) {
    const c = await config(true);
    qrNuevo = "";
    caja.innerHTML = `<form class="shop-panel yv-ajustes" id="yvAjustes">
      <div class="yv-ajustes__cab"><h2>Tu Yape</h2><span class="yv-estado ${c.activo ? "is-on" : ""}">${c.activo ? "● Cobro real activo" : "○ Apagado (simulación)"}</span></div>
      <p class="muted">Los clientes verán este QR y pagarán a tu número. El dinero llega directo a tu Yape; tú solo confirmas aquí.</p>
      <label class="yv-qr" for="yvQrArchivo"><span class="yv-qr__img">${c.activo ? `<img src="${esc(qrUrl(c))}" alt="Tu QR de Yape">` : '<span>Sube tu QR</span>'}</span>
        <span class="yv-qr__txt"><b>${c.activo ? "Cambiar imagen del QR" : "Subir imagen del QR"}</b><small>En Yape: Menú → Mi QR → Compartir. Sube la imagen tal cual: GameLab recorta solo el código.</small></span></label>
      <input id="yvQrArchivo" type="file" accept="image/png,image/jpeg,image/webp" hidden>
      <label>Nombre que aparece en tu Yape<input name="titular" required minlength="3" maxlength="60" value="${esc(c.titular)}" placeholder="Por ejemplo: Joandry M."></label>
      <div class="pago-fila"><label>Número de Yape (opcional)<input name="numero" inputmode="numeric" pattern="9[0-9]{8}" maxlength="9" value="${esc(c.numero)}" placeholder="9 dígitos"></label>
      <label>Tipo de cambio (S/ por US$)<input name="tipoCambio" inputmode="decimal" required pattern="[0-9][.,][0-9]{1,3}" value="${esc(c.tipoCambio || "3.75")}"></label></div>
      <p class="yv-nota">Los precios están en dólares y Yape cobra en soles: el cliente paga el total × este tipo de cambio.</p>
      <div class="yv-acciones"><button class="btn btn--primary" type="submit">${c.activo ? "Guardar cambios" : "Activar cobro con Yape"}</button>${c.activo ? '<button class="btn btn--ghost" type="button" data-yv-apagar>Apagar</button>' : ""}</div>
    </form>`;
    const f = caja.querySelector("form");
    f.elements.numero.addEventListener("input", e => { e.target.value = e.target.value.replace(/[^0-9]/g, ""); });
    caja.querySelector("#yvQrArchivo").addEventListener("change", async e => {
      try { qrNuevo = await leerQr(e.target.files[0]); caja.querySelector(".yv-qr__img").innerHTML = `<img src="${qrNuevo}" alt="Vista previa del QR">`; aviso("QR listo. Pulsa guardar para activarlo."); }
      catch (err) { aviso(err.message); }
    });
    f.addEventListener("submit", async e => {
      e.preventDefault();
      const datos = { titular: f.elements.titular.value, numero: f.elements.numero.value, tipoCambio: f.elements.tipoCambio.value };
      if (qrNuevo) datos.qr = qrNuevo;
      try { await api("/ajustes", datos); aviso("Listo: tus clientes ya pueden pagar con tu Yape."); await ajustes(caja, aviso); }
      catch (err) { aviso(err.message); }
    });
    caja.querySelector("[data-yv-apagar]")?.addEventListener("click", async () => {
      if (!confirm("¿Apagar el cobro real con Yape? Los clientes volverán a ver la simulación y tendrás que subir tu QR otra vez para activarlo.")) return;
      try { await api("/ajustes", { desactivar: "1" }); aviso("Cobro con Yape apagado."); await ajustes(caja, aviso); } catch (err) { aviso(err.message); }
    });
  }

  /** Estado de Mercado Pago (tarjetas). El token vive en config/pagos.properties, nunca en la página. */
  async function estadoMercadoPago(caja) {
    let estado = "SIN_CONFIGURAR";
    try { estado = (await api("/mercadopago")).mercadoPago; } catch { /* se muestra como sin configurar */ }
    const txt = { PRODUCCION: ["● Cobrando de verdad", "is-on", "Los pagos con tarjeta llegan a tu cuenta de Mercado Pago y el pedido se confirma solo."],
      PRUEBA: ["◐ Modo de prueba", "is-prueba", "Con las credenciales de prueba nadie paga de verdad: sirve para la exposición. Cambia al Access Token de producción para cobrar."],
      SIN_CONFIGURAR: ["○ Sin conectar", "", "Los clientes ven un pago de tarjeta simulado hasta que conectes tu cuenta."] }[estado];
    caja.insertAdjacentHTML("beforeend", `<section class="shop-panel yv-ajustes yv-mp"><div class="yv-ajustes__cab"><h2>Tarjeta · Mercado Pago</h2><span class="yv-estado ${txt[1]}">${txt[0]}</span></div>
      <p class="muted">${txt[2]}</p>
      <ol class="yv-pasos"><li>Crea tu cuenta en <b>mercadopago.com.pe</b> (gratis).</li><li>Entra a <b>Tus integraciones</b> → crea una aplicación «Checkout Pro».</li><li>Copia el <b>Access Token</b> (de prueba o de producción).</li><li>Pégalo en <code>config/pagos.properties</code> como <code>mercadopago.accessToken=…</code> y reinicia GameLab.</li></ol>
      <p class="yv-nota">Para cobrar de verdad, la tienda debe estar publicada en internet con HTTPS. Mercado Pago cobra una comisión por venta.</p></section>`);
  }

  /** Vista #/cobros del administrador: lista + ajustes. */
  let conectado = false;
  async function mostrarAdmin() {
    const aviso = t => { const s = document.querySelector("#yapeEstado"); if (s) s.textContent = t; };
    const caja = document.querySelector("#yapeLista");
    if (!conectado) { conectar(caja, aviso); conectado = true; }
    await Promise.all([lista(caja), ajustes(document.querySelector("#yapeAjustes"), aviso)]);
    await estadoMercadoPago(document.querySelector("#yapeAjustes"));
  }

  return { config, qrUrl, soles, pen, comprimir, lista, conectar, ajustes, mostrarAdmin, vigilar, contador };
})();
