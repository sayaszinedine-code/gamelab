/* ===== Chat de la mascota (solo cliente) =====
   Al tocar la mascota se abre esta ventanita. Cada mensaje va a POST /api/chat, donde la
   cadena de AsistenteGameLab (PATRÓN CHAIN OF RESPONSIBILITY) decide qué eslabón responde:
   Saludo → SeguirPedido → Recomendar → PagosChat → EnvioChat → Navegar → PorDefecto.

   La mascota entra al estado «Conversando» (PATRÓN STATE, en mascota.js) mientras el chat
   está abierto; al cerrarlo vuelve al ánimo que marquen sus datos.
   La conversación se guarda en sessionStorage (gamelab.chat.<usuario>), no en MySQL.
   Las respuestas de la IA (eslabón ConsultaIA, intención «ia») llevan la etiqueta «IA · Groq» o «IA · DeepSeek».
   ↺ borra la conversación aquí y en el servidor (POST /api/chat/olvidar). */
(() => {
  "use strict";
  if (window.GameLabChat) return;
  const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const dolares = n => new Intl.NumberFormat("es-PE", { style: "currency", currency: "USD", maximumFractionDigits: 0 }).format(Number(n) || 0);
  // Solo se aceptan rutas internas de la tienda (#/…): nada que venga del servidor puede llevar fuera.
  const rutaSegura = h => /^#\/[\w\/-]*$/.test(String(h || "")) ? h : "#/inicio";
  const MAX_GUARDADOS = 40;
  const INICIALES = ["Laptop gaming hasta $1500", "¿Cómo puedo pagar?", "¿Cuánto cuesta el envío a Cusco?", "¿Dónde está mi pedido?"];

  class GameLabChat {
    constructor(mascota) {
      this.m = mascota;
      this.clave = "gamelab.chat." + mascota.usuario;
      this.mensajes = this.leer();
      this.enviando = false;
      this.montar();
    }

    leer() { try { const v = JSON.parse(sessionStorage.getItem(this.clave) || "[]"); return Array.isArray(v) ? v.slice(-MAX_GUARDADOS) : []; } catch { return []; } }
    guardar() { try { sessionStorage.setItem(this.clave, JSON.stringify(this.mensajes.slice(-MAX_GUARDADOS))); } catch { /* modo privado */ } }

    get abierto() { return !this.el.hidden; }

    montar() {
      const el = this.el = document.createElement("section");
      el.className = "gl-chat";
      el.hidden = true;
      el.setAttribute("role", "dialog");
      el.setAttribute("aria-label", "Chat con el asistente de GameLab");
      el.innerHTML = `
        <header class="gl-chat__cab">
          <span class="gl-chat__avatar" aria-hidden="true"><svg viewBox="0 0 120 120"></svg></span>
          <div><b class="gl-chat__nombre"></b><small>Asistente de GameLab · responde al instante</small></div>
          <button type="button" class="gl-chat__limpiar" title="Empezar de nuevo" aria-label="Borrar la conversación">↺</button>
          <button type="button" class="gl-chat__x" aria-label="Cerrar el chat">×</button>
        </header>
        <div class="gl-chat__log" role="log" aria-live="polite"></div>
        <div class="gl-chat__chips" aria-label="Preguntas sugeridas"></div>
        <form class="gl-chat__form" autocomplete="off">
          <label class="sr-only" for="glChatTexto">Escribe tu pregunta</label>
          <input id="glChatTexto" name="mensaje" maxlength="300" placeholder="Pregúntame por laptops, pagos, envíos…" required>
          <button type="submit" aria-label="Enviar">➤</button>
        </form>`;
      this.m.el.append(el);
      this.log = el.querySelector(".gl-chat__log");
      this.chips = el.querySelector(".gl-chat__chips");
      this.input = el.querySelector("input");
      this.pintarAvatar();

      el.querySelector(".gl-chat__x").addEventListener("click", () => this.m.terminarChat());
      el.querySelector(".gl-chat__limpiar").addEventListener("click", () => {
        this.mensajes = []; this.guardar(); this.pintarTodo(); this.input.focus();
        fetch("/api/chat/olvidar", { method: "POST" }).catch(() => {});   // la IA también olvida
      });
      el.querySelector("form").addEventListener("submit", e => { e.preventDefault(); this.enviar(this.input.value); });
      el.addEventListener("keydown", e => { if (e.key === "Escape") { e.stopPropagation(); this.m.terminarChat(); this.m.el.querySelector(".gl-mascota__figura").focus(); } });
      this.chips.addEventListener("click", e => { const b = e.target.closest("button[data-texto]"); if (b) this.enviar(b.dataset.texto); });
      // «Compararlas»: deja esas laptops elegidas en el comparador antes de ir (app.js expone GameLabComparar).
      this.log.addEventListener("click", e => { const a = e.target.closest("a[data-comparar]"); if (a && window.GameLabComparar) window.GameLabComparar(a.dataset.comparar.split(",")); });
      // En pantallas chicas el chat ocupa casi todo: al ir a una sección se cierra para que se vea.
      this.log.addEventListener("click", e => { if (e.target.closest("a[href^='#/']") && innerWidth <= 600) this.m.terminarChat(); });
      this.pintarTodo();
    }

    pintarAvatar() {
      this.el.querySelector(".gl-chat__avatar svg").innerHTML = this.m.personaje.svg;
      this.el.querySelector(".gl-chat__nombre").textContent = this.m.personaje.nombre;
    }

    abrir() {
      this.pintarAvatar();
      if (!this.mensajes.length) this.agregar({ de: "bot", texto: `¡Hola${this.m.nombreUsuario ? ", " + this.m.nombreUsuario : ""}! Soy ${this.m.personaje.nombre}. Pregúntame lo que quieras de la tienda: te recomiendo laptops por presupuesto o uso, te explico pagos y envíos o te digo cómo va tu pedido.`, sugerencias: INICIALES });
      this.el.hidden = false;
      this.m.el.classList.add("is-chateando");
      this.bajar();
      setTimeout(() => this.input.focus(), 30);
    }
    cerrar() { this.el.hidden = true; this.m.el.classList.remove("is-chateando"); }

    agregar(msg) { this.mensajes.push(msg); this.guardar(); this.pintarTodo(); }

    async enviar(texto) {
      texto = String(texto || "").trim().slice(0, 300);
      if (!texto || this.enviando) return;
      this.enviando = true;
      this.input.value = "";
      this.agregar({ de: "yo", texto });
      this.log.insertAdjacentHTML("beforeend", '<div class="gl-chat__msg gl-chat__msg--bot gl-chat__escribiendo" aria-label="Escribiendo"><span></span><span></span><span></span></div>');
      this.bajar();
      const pausa = new Promise(r => setTimeout(r, 450));   // un respiro para que se lea como conversación
      let respuesta;
      try {
        const r = await fetch("/api/chat", { method: "POST", body: new URLSearchParams({ mensaje: texto }) });
        if (r.status === 401) { location.href = "/login.html"; return; }
        respuesta = await r.json();
        if (!r.ok) throw new Error(respuesta.error);
      } catch (e) {
        respuesta = { intencion: "error", texto: e?.message || "No pude conectarme. Revisa tu conexión e inténtalo otra vez.", enlaces: [], sugerencias: [], laptops: [] };
      }
      await pausa;
      this.enviando = false;
      this.agregar({ de: "bot", texto: respuesta.texto, enlaces: respuesta.enlaces, laptops: respuesta.laptops, sugerencias: respuesta.sugerencias, intencion: respuesta.intencion, fuente: respuesta.fuente });
      this.m.alResponderChat?.(respuesta.intencion);
      this.input.focus();
    }

    pintarTodo() {
      this.log.innerHTML = this.mensajes.map(m => this.burbuja(m)).join("");
      const ultimo = [...this.mensajes].reverse().find(m => m.de === "bot");
      const sug = ultimo?.sugerencias?.length ? ultimo.sugerencias : (this.mensajes.length ? [] : INICIALES);
      this.chips.innerHTML = sug.map(s => `<button type="button" data-texto="${esc(s)}">${esc(s)}</button>`).join("");
      this.chips.hidden = !sug.length;
      this.bajar();
    }

    burbuja(m) {
      if (m.de === "yo") return `<div class="gl-chat__msg gl-chat__msg--yo">${esc(m.texto)}</div>`;
      const fotos = window.LAPTOP_PHOTOS || {};
      const laptops = (m.laptops || []).map(l => {
        const foto = fotos[l.id];
        return `<a class="gl-chat__laptop" href="${esc(rutaSegura("#/laptop/" + encodeURIComponent(l.id)))}">
          ${foto ? `<img src="${esc(foto.src)}" alt="" loading="lazy">` : '<span class="gl-chat__sinfoto" aria-hidden="true">◇</span>'}
          <span><b>${esc(l.nombre)}</b><small>${[l.gpu, l.ram ? l.ram + " GB RAM" : "", Number(l.peso) > 0 ? l.peso + " kg" : ""].filter(Boolean).map(esc).join(" · ")}</small></span>
          <strong>${dolares(l.precio)}</strong></a>`;
      }).join("");
      // Los enlaces a fichas ya salen como tarjeta: no se repiten como botón.
      const enlaces = (m.enlaces || []).filter(e => !(m.laptops?.length && /^#\/laptop\//.test(e.href)))
        .map(e => `<a class="gl-chat__ir" href="${esc(rutaSegura(e.href))}"${e.href === "#/comparar" && m.laptops?.length > 1 ? ` data-comparar="${esc(m.laptops.map(l => l.id).join(","))}"` : ""}>${esc(e.texto)} →</a>`).join("");
      const ia = m.intencion === "ia" ? `<span class="gl-chat__ia" title="Respuesta generada con IA${m.fuente ? " (" + esc(m.fuente) + ")" : ""}. Revisa precios y stock en la ficha.">IA${m.fuente ? " · " + esc(m.fuente) : ""}</span>` : "";
      return `<div class="gl-chat__msg gl-chat__msg--bot${m.intencion === "error" ? " is-error" : ""}${ia ? " is-ia" : ""}">${ia}<p>${esc(m.texto)}</p>${laptops ? `<div class="gl-chat__laptops">${laptops}</div>` : ""}${enlaces ? `<div class="gl-chat__enlaces">${enlaces}</div>` : ""}</div>`;
    }

    bajar() { requestAnimationFrame(() => { this.log.scrollTop = this.log.scrollHeight; }); }
  }

  window.GameLabChat = GameLabChat;
})();
