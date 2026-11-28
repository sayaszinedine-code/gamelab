/* ============================================================
   GameLab · Campañas de descuento del administrador (#/campanas)
   GET  /api/tienda/campanas                 → campañas, reglas, marcas y categorías
   POST /api/tienda/campanas                 → crear o editar (fechas, pausa)
   POST /api/tienda/campanas/eliminar        → borrar campaña
   POST /api/tienda/campanas/regla           → agregar o cambiar un descuento
   POST /api/tienda/campanas/regla/quitar    → quitar un descuento
   El precio final lo calcula el servidor (DECORATOR en tienda/Campanas.java).
   ============================================================ */
window.CampanasAdmin = (() => {
  "use strict";
  const $ = s => document.querySelector(s);
  const esc = v => String(v ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const fecha = iso => new Intl.DateTimeFormat("es-PE", { weekday: "short", day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }).format(new Date(iso));
  const ESTADOS = { ACTIVA: "Activa ahora", PROGRAMADA: "Programada", FINALIZADA: "Finalizada", PAUSADA: "En pausa" };
  const ALCANCES = { TODO: "Toda la tienda", CATEGORIA: "Categoría", MARCA: "Marca", LAPTOP: "Una laptop" };

  let datos = null, laptops = [], ocupado = false;

  async function api(ruta, cuerpo) {
    const r = await fetch("/api/tienda/" + ruta, cuerpo ? { method: "POST", body: new URLSearchParams(cuerpo) } : {});
    const d = await r.json().catch(() => ({}));
    if (!r.ok || d.ok === false) throw new Error(d.error || "No se pudo completar la operación");
    return d;
  }
  const estado = t => { $("#campEstado").textContent = t; };
  async function accion(fn, ok) {
    if (ocupado) return;
    ocupado = true; estado("Guardando…");
    try { await fn(); await cargar(); estado(ok); }
    catch (e) { estado(e.message); }
    finally { ocupado = false; }
  }

  async function cargar() {
    datos = await api("campanas");
    if (!laptops.length) {
      laptops = (await api("catalogo")).items;
      $("#campLaptops").innerHTML = laptops.map(l => `<option value="${esc(l.id)}">${esc(l.marca + " " + l.modelo)}</option>`).join("");
    }
    pintar();
  }

  const nombreLaptop = id => { const l = laptops.find(x => x.id === id); return l ? l.marca + " " + l.modelo : id; };
  function aplicaA(r) {
    if (r.alcance === "TODO") return "Todas las laptops";
    if (r.alcance === "CATEGORIA") return (datos.categorias.find(c => c.clave === r.valor) || { nombre: r.valor }).nombre;
    if (r.alcance === "LAPTOP") return nombreLaptop(r.valor);
    return r.valor;
  }

  function opcionesValor(alcance) {
    if (alcance === "MARCA") return `<select name="valor" required>${datos.marcas.map(m => `<option>${esc(m)}</option>`).join("")}</select>`;
    if (alcance === "CATEGORIA") return `<select name="valor" required>${datos.categorias.map(c => `<option value="${esc(c.clave)}">${esc(c.nombre)}</option>`).join("")}</select>`;
    if (alcance === "LAPTOP") return `<input name="valor" list="campLaptops" required placeholder="Escribe el modelo y elige de la lista">`;
    return `<input name="valor" value="" disabled placeholder="Todas las laptops">`;
  }

  function tarjeta(c) {
    const reglas = c.reglas.length ? `<table class="camp__reglas"><thead><tr><th>Aplica a</th><th>Descuento</th><th>Unidades en oferta</th><th><span class="sr-only">Quitar</span></th></tr></thead><tbody>${c.reglas.map(r => `
      <tr><td><small class="muted">${esc(ALCANCES[r.alcance])}</small><br>${esc(aplicaA(r))}</td><td><b>−${r.porcentaje} %</b></td>
      <td>${r.limite === null ? "Sin límite" + (r.vendidas ? ` · ${r.vendidas} ${r.vendidas === 1 ? "vendida" : "vendidas"}` : "") : `${r.vendidas} de ${r.limite} ${r.vendidas === 1 ? "vendida" : "vendidas"}`}</td>
      <td><button class="btn btn--ghost btn--sm" data-quitar-regla="${r.id}" aria-label="Quitar descuento de ${esc(aplicaA(r))}">Quitar</button></td></tr>`).join("")}</tbody></table>`
      : '<p class="muted">Todavía no tiene descuentos. Agrega el primero abajo.</p>';
    return `<article class="shop-panel camp__item camp__item--${c.estado.toLowerCase()}" data-campana="${c.id}">
      <header class="camp__cabecera">
        <div><span class="camp__estado">${esc(ESTADOS[c.estado] || c.estado)}</span><h2>${esc(c.nombre)}</h2>
        <p class="muted">${esc(fecha(c.inicio))} → ${esc(fecha(c.fin))} (hora de Lima)</p></div>
        <div class="shop-actions">
          ${c.estado === "PROGRAMADA" ? `<button class="btn btn--primary btn--sm" data-activar="${c.id}">Activar ahora</button>` : ""}
          ${c.estado === "ACTIVA" ? `<button class="btn btn--ghost btn--sm" data-terminar="${c.id}">Terminar ahora</button>` : ""}
          <button class="btn btn--ghost btn--sm" data-pausa="${c.id}">${c.habilitada ? "Pausar" : "Reanudar"}</button>
          <button class="btn btn--ghost btn--sm" data-editar-campana="${c.id}">Editar fechas</button>
          <button class="btn btn--ghost btn--sm" data-eliminar-campana="${c.id}">Eliminar</button>
        </div>
      </header>
      ${reglas}
      <form class="camp__regla" data-regla="${c.id}">
        <h3>Agregar descuento</h3>
        <label>Aplica a<select name="alcance">${Object.entries(ALCANCES).map(([k, v]) => `<option value="${k}"${k === "CATEGORIA" ? " selected" : ""}>${v}</option>`).join("")}</select></label>
        <label class="camp__valor">¿Cuál?${opcionesValor("CATEGORIA")}</label>
        <label>Descuento %<input name="porcentaje" type="number" min="1" max="70" required value="20"></label>
        <label>Unidades en oferta<input name="limite" type="number" min="1" max="10000" placeholder="Sin límite"></label>
        <button class="btn btn--primary" type="submit">Agregar</button>
      </form>
      <p class="muted camp__ayuda">Si a una laptop le tocan varios descuentos, vale el más específico (laptop, luego marca, luego categoría, luego toda la tienda). Cuando se acaban las unidades en oferta, vuelve al siguiente descuento o al precio de lista.</p>
    </article>`;
  }

  function pintar() {
    $("#campLista").innerHTML = datos.campanas.length ? datos.campanas.map(tarjeta).join("")
      : '<div class="shop-panel"><h2>No hay campañas</h2><p class="muted">Crea la de Black Friday con «Nueva campaña».</p></div>';
  }

  // ---------- formulario de la campaña ----------
  const aLocal = iso => iso.slice(0, 16);   // "2026-11-27T00:00:00" → valor de datetime-local
  function abrirFormulario(c) {
    const f = $("#campForm");
    f.hidden = false;
    $("#campFormTitulo").textContent = c ? "Editar " + c.nombre : "Nueva campaña";
    f.elements.id.value = c ? c.id : "";
    f.elements.nombre.value = c ? c.nombre : "Black Friday " + new Date().getFullYear();
    f.elements.inicio.value = c ? aLocal(c.inicio) : new Date().getFullYear() + "-11-27T00:00";
    f.elements.fin.value = c ? aLocal(c.fin) : new Date().getFullYear() + "-11-29T23:59";
    f.elements.habilitada.checked = c ? c.habilitada : true;
    f.elements.nombre.focus();
  }
  const campana = id => datos.campanas.find(c => String(c.id) === String(id));
  const guardar = (c, cambios) => api("campanas", { id: c.id, nombre: c.nombre, inicio: c.inicio, fin: c.fin, habilitada: c.habilitada, ...cambios });

  document.addEventListener("submit", e => {
    if (e.target.id === "campForm") {
      e.preventDefault();
      const f = e.target;
      accion(async () => {
        await api("campanas", { id: f.elements.id.value, nombre: f.elements.nombre.value, inicio: f.elements.inicio.value, fin: f.elements.fin.value, habilitada: f.elements.habilitada.checked });
        f.hidden = true;
      }, "Campaña guardada.");
    } else if (e.target.matches("[data-regla]")) {
      e.preventDefault();
      const f = e.target, d = Object.fromEntries(new FormData(f));
      if (d.alcance === "LAPTOP" && !laptops.some(l => l.id === d.valor)) { estado("Elige la laptop de la lista que aparece al escribir."); return; }
      accion(() => api("campanas/regla", { campana: f.dataset.regla, ...d }), "Descuento agregado.");
    }
  });

  document.addEventListener("change", e => {
    const sel = e.target.closest(".camp__regla select[name=alcance]");
    if (sel) sel.closest("form").querySelector(".camp__valor").innerHTML = "¿Cuál?" + opcionesValor(sel.value);
  });

  document.addEventListener("click", e => {
    const t = e.target.closest("#campNueva,#campCancelar,[data-activar],[data-terminar],[data-pausa],[data-editar-campana],[data-eliminar-campana],[data-quitar-regla]");
    if (!t) return;
    if (t.id === "campNueva") abrirFormulario(null);
    else if (t.id === "campCancelar") $("#campForm").hidden = true;
    else if (t.dataset.activar) accion(() => guardar(campana(t.dataset.activar), { inicio: datos.ahora, habilitada: true }), "Campaña activada: los precios de oferta ya se ven en la tienda.");
    else if (t.dataset.terminar) { if (confirm("¿Terminar la campaña ahora? Los precios vuelven a los de lista.")) accion(() => guardar(campana(t.dataset.terminar), { fin: datos.ahora }), "Campaña terminada."); }
    else if (t.dataset.pausa) { const c = campana(t.dataset.pausa); accion(() => guardar(c, { habilitada: !c.habilitada }), c.habilitada ? "Campaña en pausa." : "Campaña reanudada."); }
    else if (t.dataset.editarCampana) abrirFormulario(campana(t.dataset.editarCampana));
    else if (t.dataset.eliminarCampana) { if (confirm("¿Eliminar esta campaña y sus descuentos? Los pedidos ya hechos conservan su precio.")) accion(() => api("campanas/eliminar", { id: t.dataset.eliminarCampana }), "Campaña eliminada."); }
    else if (t.dataset.quitarRegla) accion(() => api("campanas/regla/quitar", { id: t.dataset.quitarRegla }), "Descuento quitado.");
  });

  return {
    async mostrar() {
      estado("");
      try { await cargar(); } catch (e) { $("#campLista").innerHTML = `<div class="shop-panel"><p>${esc(e.message)}</p></div>`; }
    }
  };
})();
