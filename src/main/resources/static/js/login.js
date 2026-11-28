/* ===== Login y registro: hablan con el backend Java (Singletons UserRepository / SessionManager) ===== */
(() => {
  "use strict";
  const $ = s => document.querySelector(s);
  const $$ = s => [...document.querySelectorAll(s)];

  // Foto real de laptop con la pantalla y el rótulo reemplazados: la portada no promociona a ningún fabricante.
  $("#loginLaptop").innerHTML = `<img src="img/laptop-portada.png" alt="Laptop gaming con fondo de ondas doradas" width="696" height="489" fetchpriority="high"><span>COMPARA SIN PREFERENCIAS <b>TÚ ELIGES CON DATOS.</b></span>`;

  // =========================================================
  //  REGLAS DE VALIDACIÓN
  //  Son exactamente las mismas que aplica el servidor en
  //  com.gamelab.validation.AuthValidation. El navegador las repite solo
  //  para avisar al instante; la comprobación que manda es la del servidor,
  //  porque cualquiera puede saltarse el JavaScript.
  // =========================================================
  const REGLAS = {
    usuario:  { min: 3,  max: 20, patron: /^[a-z0-9_.]{3,20}$/ },
    dni:      { min: 8,  max: 8,  patron: /^[0-9]{8}$/ },
    nombre:   { min: 2,  max: 40, patron: /^[\p{L}\p{M}]+(?: [\p{L}\p{M}]+)*$/u },
    clave:    { min: 8,  max: 64, patron: /^[!-~]{8,64}$/ },
    claveLogin:{ min: 1, max: 64, patron: /^[!-~]{1,64}$/ },
  };

  const errUsuario = v =>
    !v                          ? "Escribe tu usuario." :
    v.length < REGLAS.usuario.min ? `Faltan caracteres: mínimo ${REGLAS.usuario.min} (llevas ${v.length}).` :
    v.length > REGLAS.usuario.max ? `Máximo ${REGLAS.usuario.max} caracteres.` :
    /\s/.test(v)                ? "El usuario no puede llevar espacios." :
    !REGLAS.usuario.patron.test(v) ? "Solo minúsculas, números, punto (.) o guion bajo (_)." : "";

  /** DNI peruano: exactamente 8 números. Misma regla que el servidor (AuthHandler). */
  const errDni = v =>
    !v                     ? "Escribe tu DNI." :
    /\D/.test(v)           ? "El DNI solo lleva números (sin letras, puntos ni espacios)." :
    v.length < 8           ? `Faltan dígitos: el DNI tiene 8 (llevas ${v.length}).` :
    v.length > 8           ? "El DNI tiene exactamente 8 dígitos." : "";

  const errNombre = v =>
    !v                         ? "Escribe tu nombre." :
    v.length < REGLAS.nombre.min ? `Faltan letras: mínimo ${REGLAS.nombre.min} (llevas ${v.length}).` :
    v.length > REGLAS.nombre.max ? `Máximo ${REGLAS.nombre.max} caracteres.` :
    /\d/.test(v)               ? "El nombre no puede llevar números." :
    !REGLAS.nombre.patron.test(v) ? "El nombre solo admite letras y un espacio entre nombres." : "";

  const errClaveLogin = v =>
    !v            ? "Escribe tu contraseña." :
    /\s/.test(v)  ? "La contraseña no puede llevar espacios." :
    !REGLAS.claveLogin.patron.test(v) ? "Solo caracteres ASCII visibles (sin acentos ni ñ)." : "";

  /** Correo de la cuenta: misma regla que ClienteRepository.correoValido en el servidor. */
  const errCorreo = v =>
    !v                 ? "Escribe tu correo: ahí te llegará el código si tu cuenta se bloquea." :
    v.length > 150     ? "Máximo 150 caracteres." :
    !/^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}$/.test(v)
                       ? "Escribe un correo válido. Ej.: tunombre@gmail.com" : "";

  /** Requisitos de una contraseña NUEVA, uno a uno para poder marcarlos en pantalla. */
  const requisitosClave = v => ({
    largo:      v.length >= REGLAS.clave.min && v.length <= REGLAS.clave.max,
    minus:      /[a-z]/.test(v),
    mayus:      /[A-Z]/.test(v),
    numero:     /[0-9]/.test(v),
    simbolo:    /[^A-Za-z0-9]/.test(v) && /^[!-~]*$/.test(v),
    sinespacio: v.length > 0 && /^[!-~]*$/.test(v),
  });

  const errClaveNueva = v => {
    if (!v) return "Escribe una contraseña.";
    if (/\s/.test(v)) return "La contraseña no puede llevar espacios.";
    if (!/^[!-~]*$/.test(v)) return "Solo caracteres ASCII visibles (sin acentos ni ñ).";
    if (v.length < REGLAS.clave.min) return `Faltan caracteres: mínimo ${REGLAS.clave.min} (llevas ${v.length}).`;
    if (v.length > REGLAS.clave.max) return `Máximo ${REGLAS.clave.max} caracteres.`;
    const r = requisitosClave(v);
    if (!r.minus)   return "Falta una letra minúscula.";
    if (!r.mayus)   return "Falta una letra MAYÚSCULA.";
    if (!r.numero)  return "Falta un número.";
    if (!r.simbolo) return "Falta un símbolo (!, @, #, $…).";
    return "";
  };

  // =========================================================
  //  Utilidades de interfaz
  // =========================================================
  const showError = (el, form, msg) => {
    el.textContent = msg; el.hidden = false;
    form.classList.remove("shake"); void form.offsetWidth; form.classList.add("shake");
  };
  const hideError = el => { if (el) el.hidden = true; };

  /** Pinta (o limpia) el error de UN campo concreto. Devuelve true si es válido. */
  function marcar(input, cajaError, mensaje, mostrar = true) {
    const valido = !mensaje;
    input.setAttribute("aria-invalid", String(!valido));
    input.parentElement.classList.toggle("is-invalid", !valido && mostrar);
    input.parentElement.classList.toggle("is-valid", valido && input.value.length > 0);
    if (cajaError) {
      cajaError.textContent = mensaje || "";
      cajaError.hidden = valido || !mostrar;
    }
    return valido;
  }

  /** Contador «12/20» bajo la etiqueta. */
  function contador(input, salida, max) {
    if (!salida) return;
    salida.textContent = `${input.value.length}/${max}`;
    salida.classList.toggle("campo__cuenta--tope", input.value.length >= max);
  }

  /**
   * Impide teclear espacios y los quita al pegar.
   * El usuario pidió expresamente que no se puedan poner espacios.
   */
  function sinEspacios(input) {
    // Al pulsar la barra espaciadora no se inserta nada (e.data es " ").
    // Si en cambio se PEGA un texto que lleva espacios, se deja entrar y se
    // limpia justo después: cancelar el pegado entero perdería lo que el
    // usuario quería escribir.
    input.addEventListener("beforeinput", e => {
      if (typeof e.data === "string" && e.data.length > 0 && e.data.trim() === "") {
        e.preventDefault();
      }
    });
    // Red de seguridad: si algún espacio se cuela (autocompletar del navegador,
    // pegado desde el menú contextual), se limpia y se respeta la posición del cursor.
    input.addEventListener("input", () => {
      if (!/\s/.test(input.value)) return;
      const pos = input.selectionStart ?? input.value.length;
      const antesDelCursor = input.value.slice(0, pos).replace(/\s+/g, "").length;
      input.value = input.value.replace(/\s+/g, "");
      input.setSelectionRange(antesDelCursor, antesDelCursor);
    });
  }

  /**
   * El nombre solo admite letras y un espacio entre nombres: cualquier número,
   * símbolo o emoji se descarta en cuanto se escribe o se pega.
   */
  function soloLetras(input) {
    input.addEventListener("beforeinput", e => {
      // La barra espaciadora solo vale si ya hay una letra antes y no hay otro espacio.
      if (e.data === " " && (input.value.length === 0 || input.value.endsWith(" "))) {
        e.preventDefault();
      }
    });
    input.addEventListener("input", () => {
      const limpio = input.value
        .replace(/[^\p{L}\p{M} ]/gu, "")   // fuera números, símbolos y emojis
        .replace(/^\s+/, "")                // sin espacio al principio
        .replace(/ {2,}/g, " ")              // nunca dos espacios seguidos
        .slice(0, REGLAS.nombre.max);
      if (limpio === input.value) return;
      const pos = Math.max(0, input.selectionStart - (input.value.length - limpio.length));
      input.value = limpio;
      input.setSelectionRange(pos, pos);
    });
  }

  /** El usuario siempre en minúsculas y sin caracteres prohibidos. */
  function soloUsuario(input) {
    input.addEventListener("input", () => {
      const limpio = input.value.toLowerCase().replace(/[^a-z0-9_.]/g, "").slice(0, REGLAS.usuario.max);
      if (limpio !== input.value) {
        const pos = input.selectionStart - (input.value.length - limpio.length);
        input.value = limpio;
        input.setSelectionRange(Math.max(0, pos), Math.max(0, pos));
      }
    });
  }

  /** Aviso de Bloq Mayús, como en cualquier login real. */
  function avisoMayusculas(input, aviso) {
    if (!aviso) return;
    const comprobar = e => {
      if (typeof e.getModifierState !== "function") return;
      aviso.hidden = !e.getModifierState("CapsLock");
    };
    input.addEventListener("keyup", comprobar);
    input.addEventListener("keydown", comprobar);
    input.addEventListener("blur", () => { aviso.hidden = true; });
  }

  async function post(url, data) {
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams(data),
    });
    const json = await res.json().catch(() => ({}));
    return { ok: res.ok && json.ok, estado: res.status, json };
  }

  // Cada página de acceso exige su rol (data-access en <body>): el servidor
  // rechaza la cuenta si entra por la puerta equivocada.
  const ACCESO = {
    admin:    { api: "/api/login/admin",    inicio: "/#/panel" },
    vendedor: { api: "/api/login/vendedor", inicio: "/vendedor.html" },
  }[document.body.dataset.access] || { api: "/api/login", inicio: "/" };

  // =========================================================
  //  Pestañas
  // =========================================================
  function goTo(tab) {
    $$(".tab").forEach(t => t.classList.toggle("active", t.dataset.tab === tab));
    $$(".form-panel").forEach(p => { p.hidden = p.dataset.panel !== tab; });
    const primero = $(tab === "login" ? "#usuario" : tab === "desbloqueo" ? "#codigo" : "#regDni");
    setTimeout(() => primero.focus(), 50);
  }
  $$(".tab").forEach(t => t.addEventListener("click", () => goTo(t.dataset.tab)));
  $$("[data-goto]").forEach(a => a.addEventListener("click", e => { e.preventDefault(); goTo(a.dataset.goto); }));
  if (location.hash === "#registro" && !document.body.dataset.access) goTo("registro");

  $$("[data-eye]").forEach(b => b.addEventListener("click", () => {
    const i = $("#" + b.dataset.eye);
    const visible = i.type === "text";
    i.type = visible ? "password" : "text";
    b.setAttribute("aria-label", visible ? "Mostrar contraseña" : "Ocultar contraseña");
    b.classList.toggle("is-on", !visible);
    i.focus();
  }));

  try {
    const t = localStorage.getItem("gamelab.theme"); if (t) document.documentElement.dataset.theme = t;
  } catch {}

  // =========================================================
  //  INICIAR SESIÓN
  // =========================================================
  const formLogin = $("#formLogin"), errLogin = $("#error"), btnEntrar = $("#btnEntrar");
  const usuario = $("#usuario"), password = $("#password");
  // El DNI es el acceso principal. Las cuentas antiguas sin DNI pueden entrar con su usuario.
  let modo = "dni";
  const reglaActual = () => modo === "dni" ? REGLAS.dni : REGLAS.usuario;
  const errIdentificador = v => modo === "dni" ? errDni(v) : errUsuario(v);

  /** Mientras se escribe: en modo DNI solo entran números (máx. 8); en modo usuario, minúsculas. */
  usuario.addEventListener("input", () => {
    const limpio = modo === "dni"
      ? usuario.value.replace(/\D/g, "").slice(0, 8)
      : usuario.value.toLowerCase().replace(/[^a-z0-9_.]/g, "").slice(0, REGLAS.usuario.max);
    if (limpio !== usuario.value) usuario.value = limpio;
  });
  sinEspacios(usuario);

  function cambiarModo(nuevo) {
    modo = nuevo;
    const dni = modo === "dni";
    $("#etqIdentificador").textContent = dni ? "DNI" : "Usuario";
    usuario.name = dni ? "dni" : "usuario";
    usuario.inputMode = dni ? "numeric" : "text";
    usuario.maxLength = dni ? 8 : 20;
    usuario.pattern = dni ? "[0-9]{8}" : "[a-z0-9_.]{3,20}";
    usuario.placeholder = dni ? "8 dígitos" : "tu_usuario";
    $("#ayudaIdentificador").textContent = dni
      ? "Tu DNI: exactamente 8 números, sin letras, puntos ni espacios."
      : "Solo para cuentas creadas antes del acceso con DNI. Regístralo luego en tu ficha.";
    $("#cambiarModo").textContent = dni ? "¿Cuenta antigua sin DNI? Entra con tu usuario" : "Volver a entrar con DNI";
    usuario.value = "";
    usuario.dataset.tocado = "";
    hideError(errLogin);
    validarLogin(false);
    usuario.focus();
  }
  $("#cambiarModo").addEventListener("click", () => cambiarModo(modo === "dni" ? "usuario" : "dni"));
  sinEspacios(password);
  avisoMayusculas(password, $("#avisoMayus"));

  function validarLogin(mostrar = true) {
    contador(usuario, $("#cntUsuario"), reglaActual().max);
    contador(password, $("#cntPassword"), REGLAS.claveLogin.max);
    const a = marcar(usuario, $("#errUsuario"), errIdentificador(usuario.value), mostrar && usuario.dataset.tocado === "1");
    const b = marcar(password, $("#errPassword"), errClaveLogin(password.value), mostrar && password.dataset.tocado === "1");
    btnEntrar.disabled = !(a && b);
    return a && b;
  }

  [usuario, password].forEach(i => {
    i.addEventListener("input", () => { hideError(errLogin); validarLogin(); });
    // Un campo vacío no se marca en rojo solo por pasar por él: el aviso de «obligatorio» sale al pulsar Entrar.
    i.addEventListener("blur", () => { if (i.value) i.dataset.tocado = "1"; validarLogin(); });
  });

  $("#olvide").addEventListener("click", e => {
    e.preventDefault();
    showError(errLogin, formLogin, "Contacta al administrador para restablecer tu contraseña.");
  });


  const olvidarUsuario = $("#olvidarUsuario");
  try {
    const u = localStorage.getItem("gamelab.user");
    if (u && !/^[0-9]{8}$/.test(u)) cambiarModo("usuario");   // recordado de antes del acceso con DNI
    if (u && olvidarUsuario) {
      usuario.value = u;
      $("#recordar").checked = true;
      olvidarUsuario.hidden = false;
      password.focus();
    }
  } catch {}

  if (olvidarUsuario) {
    olvidarUsuario.addEventListener("click", () => {
      try { localStorage.removeItem("gamelab.user"); } catch {}
      usuario.value = "";
      password.value = "";
      $("#recordar").checked = false;
      olvidarUsuario.hidden = true;
      hideError(errLogin);
      validarLogin();
      usuario.focus();
    });
  }

  formLogin.addEventListener("submit", async e => {
    e.preventDefault();
    hideError(errLogin);
    formLogin.querySelector(".login__ok")?.remove();
    usuario.dataset.tocado = password.dataset.tocado = "1";
    if (!validarLogin()) {
      const primero = usuario.parentElement.classList.contains("is-invalid") ? usuario : password;
      primero.focus();
      showError(errLogin, formLogin, "Revisa los campos marcados.");
      return;
    }

    btnEntrar.classList.add("is-loading");
    btnEntrar.disabled = true;
    try {
      const { ok, estado, json } = await post(ACCESO.api, {
        [modo]: usuario.value.trim(),
        password: password.value,
      });
      if (!ok) {
        if (json.bloqueada) {
          mostrarDesbloqueo(usuario.value.trim(), json.error);
          return;
        }
        showError(errLogin, formLogin, json.error || "No se pudo iniciar sesión.");
        password.select();
        return;
      }
      try {
        $("#recordar").checked
          ? localStorage.setItem("gamelab.user", usuario.value.trim())
          : localStorage.removeItem("gamelab.user");
      } catch {}
      try { sessionStorage.removeItem("gamelab.avisos.mostrado"); } catch {}
      location.href = ACCESO.inicio;
    } catch {
      showError(errLogin, formLogin, "No se pudo conectar. Comprueba tu conexión e inténtalo nuevamente.");
    } finally {
      btnEntrar.classList.remove("is-loading");
      validarLogin();
    }
  });

  // =========================================================
  //  CUENTA BLOQUEADA → CÓDIGO DEL CORREO
  //  El servidor (ControlDeIntentos) bloquea tras 4 fallos seguidos (con DNI o usuario) y envía un
  //  código de 6 dígitos. Aquí solo se pide ese código; el bloqueo real
  //  vive en MySQL, así que recargar la página no lo quita.
  // =========================================================
  const formDes = $("#formDesbloqueo"), errDes = $("#errorDesbloqueo"), okDes = $("#okDesbloqueo");
  const codigo = $("#codigo"), btnDes = $("#btnDesbloquear"), reenviar = $("#reenviarCodigo");
  let usuarioBloqueado = "", relojReenvio;

  function mostrarDesbloqueo(u, mensaje) {
    usuarioBloqueado = u;
    try { sessionStorage.setItem("gamelab.bloqueo", u); } catch {}
    $("#desbloqueoUsuario").textContent = u;
    hideError(errLogin);
    hideError(errDes);
    okDes.hidden = !mensaje;
    okDes.textContent = mensaje || "";
    codigo.value = "";
    btnDes.disabled = true;
    goTo("desbloqueo");
    esperarReenvio(60);
  }

  /** "Enviar otro código" se activa tras la misma espera que exige el servidor. */
  function esperarReenvio(segundos) {
    clearInterval(relojReenvio);
    let quedan = segundos;
    const tick = () => {
      reenviar.disabled = quedan > 0;
      reenviar.textContent = quedan > 0 ? `Enviar otro código (${quedan} s)` : "Enviar otro código";
      if (quedan-- <= 0) clearInterval(relojReenvio);
    };
    tick();
    relojReenvio = setInterval(tick, 1000);
  }

  codigo.addEventListener("input", () => {
    codigo.value = codigo.value.replace(/\D/g, "").slice(0, 6);
    hideError(errDes);
    btnDes.disabled = codigo.value.length !== 6;
  });

  formDes.addEventListener("submit", async e => {
    e.preventDefault();
    if (codigo.value.length !== 6) return;
    hideError(errDes);
    okDes.hidden = true;
    btnDes.classList.add("is-loading");
    btnDes.disabled = true;
    try {
      const { ok, json } = await post("/api/login/desbloquear", { cuenta: usuarioBloqueado, codigo: codigo.value });
      if (!ok) {
        showError(errDes, formDes, json.error || "No se pudo comprobar el código.");
        codigo.select();
        return;
      }
      try { sessionStorage.removeItem("gamelab.bloqueo"); } catch {}
      goTo("login");
      usuario.value = usuarioBloqueado;
      password.value = "";
      validarLogin(false);
      errLogin.hidden = true;
      const aviso = document.createElement("p");
      aviso.className = "login__ok";
      aviso.setAttribute("role", "status");
      aviso.textContent = json.mensaje;
      formLogin.querySelector(".login__ok")?.remove();
      errLogin.before(aviso);
      setTimeout(() => password.focus(), 60);
    } catch {
      showError(errDes, formDes, "No se pudo conectar. Comprueba tu conexión e inténtalo nuevamente.");
    } finally {
      btnDes.classList.remove("is-loading");
      btnDes.disabled = codigo.value.length !== 6;
    }
  });

  reenviar.addEventListener("click", async () => {
    hideError(errDes);
    okDes.hidden = true;
    reenviar.disabled = true;
    try {
      const { ok, json } = await post("/api/login/codigo", { cuenta: usuarioBloqueado });
      if (ok) {
        okDes.textContent = json.mensaje;
        okDes.hidden = false;
        codigo.value = "";
        btnDes.disabled = true;
        esperarReenvio(60);
      } else {
        showError(errDes, formDes, json.error || "No se pudo enviar el código.");
        esperarReenvio(json.espera || 5);
      }
    } catch {
      showError(errDes, formDes, "No se pudo conectar. Comprueba tu conexión e inténtalo nuevamente.");
      reenviar.disabled = false;
    }
  });

  $("#volverLogin").addEventListener("click", () => {
    clearInterval(relojReenvio);
    goTo("login");
  });

  // Si la página se recarga con una cuenta bloqueada a medias, se vuelve a la pantalla del código.
  try {
    const pendiente = sessionStorage.getItem("gamelab.bloqueo");
    if (pendiente) mostrarDesbloqueo(pendiente, "");
  } catch {}

  // =========================================================
  //  CREAR CUENTA
  // =========================================================
  const formReg = $("#formRegistro"), errReg = $("#errorReg"), btnReg = $("#btnRegistrar");
  const regNombre = $("#regNombre"), regUsuario = $("#regUsuario"), regCorreo = $("#regCorreo");
  const regDni = $("#regDni"), btnVerificar = $("#btnVerificarDni"), cajaVerificacion = $("#verificacionDni");
  /** DNI que el servidor ya verificó (RENIEC o SIMULACIÓN). Si se cambia el número, hay que verificar de nuevo. */
  let dniVerificado = "";
  const regPass = $("#regPassword"), regPass2 = $("#regPassword2"), acepto = $("#acepto");

  soloUsuario(regUsuario);
  sinEspacios(regUsuario);
  sinEspacios(regCorreo);
  sinEspacios(regPass);
  sinEspacios(regPass2);

  sinEspacios(regDni);

  regDni.addEventListener("input", () => {
    const limpio = regDni.value.replace(/\D/g, "").slice(0, 8);
    if (limpio !== regDni.value) regDni.value = limpio;
    if (regDni.value !== dniVerificado) {
      dniVerificado = "";
      regNombre.value = "";
      cajaVerificacion.hidden = true;
    }
    btnVerificar.disabled = !!errDni(regDni.value);
  });

  /** Verificación de identidad: el servidor elige RENIEC o la SIMULACIÓN rotulada (Strategy VerificadorDni). */
  btnVerificar.addEventListener("click", async () => {
    regDni.dataset.tocado = "1";
    if (errDni(regDni.value)) { validarRegistro(); return; }
    btnVerificar.disabled = true;
    btnVerificar.classList.add("is-loading");
    btnVerificar.textContent = "Verificando…";
    cajaVerificacion.hidden = true;
    try {
      const { ok, json } = await post("/api/register/dni", { dni: regDni.value });
      if (!ok) {
        dniVerificado = "";
        regNombre.value = "";
        marcar(regDni, $("#errRegDni"), json.error || "No se pudo verificar el DNI.");
        return;
      }
      dniVerificado = json.document_number;
      regNombre.value = [json.nombres, json.apellidos].filter(Boolean).join(" ");
      cajaVerificacion.className = "verificacion " + (json.simulada ? "verificacion--simulada" : "verificacion--ok");
      cajaVerificacion.innerHTML = json.simulada
        ? "<strong>SIMULACIÓN — verificación de prueba.</strong> Los datos son ficticios; no se consultó RENIEC."
        : "✓ Identidad verificada con <strong>RENIEC (Decolecta)</strong>.";
      cajaVerificacion.hidden = false;
    } catch {
      marcar(regDni, $("#errRegDni"), "No se pudo conectar. Inténtalo nuevamente.");
    } finally {
      btnVerificar.classList.remove("is-loading");
      btnVerificar.textContent = "Verificar";
      btnVerificar.disabled = !!errDni(regDni.value);
      validarRegistro();
    }
  });

  /** Marca en verde cada requisito cumplido de la contraseña. */
  function pintarRequisitos(v) {
    const r = requisitosClave(v);
    $$("#requisitos li").forEach(li => {
      const cumple = r[li.dataset.req];
      li.classList.toggle("ok", cumple);
      li.querySelector("span").textContent = cumple ? "✓" : "○";
    });
    const cumplidos = Object.values(r).filter(Boolean).length;
    const barra = $("#strengthBar");
    barra.dataset.level = v.length === 0 ? 0 : cumplidos <= 3 ? 1 : cumplidos <= 5 ? 2 : 3;
  }

  function validarRegistro(mostrar = true) {
    contador(regDni, $("#cntRegDni"), REGLAS.dni.max);
    contador(regUsuario, $("#cntRegUsuario"), REGLAS.usuario.max);
    contador(regCorreo, $("#cntRegCorreo"), 150);
    contador(regPass, $("#cntRegPassword"), REGLAS.clave.max);
    pintarRequisitos(regPass.value);

    const eDni = errDni(regDni.value) || (dniVerificado !== regDni.value ? "Pulsa «Verificar» para comprobar tu DNI." : "");
    const eUsuario = errUsuario(regUsuario.value.trim());
    const eCorreo = errCorreo(regCorreo.value.trim());
    const ePass = errClaveNueva(regPass.value);
    const ePass2 = !regPass2.value ? "Repite la contraseña."
                 : regPass2.value !== regPass.value ? "Las contraseñas no coinciden." : "";

    const a = marcar(regDni, $("#errRegDni"), eDni, mostrar && regDni.dataset.tocado === "1");
    const b = marcar(regUsuario, $("#errRegUsuario"), eUsuario, mostrar && regUsuario.dataset.tocado === "1");
    const c = marcar(regPass, $("#errRegPassword"), ePass, mostrar && regPass.dataset.tocado === "1");
    const d = marcar(regPass2, $("#errRegPassword2"), ePass2, mostrar && regPass2.dataset.tocado === "1");
    const m = marcar(regCorreo, $("#errRegCorreo"), eCorreo, mostrar && regCorreo.dataset.tocado === "1");

    btnReg.disabled = !(a && b && c && d && m && acepto.checked);
    return a && b && c && d && m && acepto.checked;
  }

  [regDni, regUsuario, regCorreo, regPass, regPass2].forEach(i => {
    i.addEventListener("input", () => { hideError(errReg); validarRegistro(); });
    i.addEventListener("blur", () => { i.dataset.tocado = "1"; validarRegistro(); });
  });
  acepto.addEventListener("change", () => { hideError(errReg); validarRegistro(); });

  formReg.addEventListener("submit", async e => {
    e.preventDefault();
    hideError(errReg);
    [regDni, regUsuario, regCorreo, regPass, regPass2].forEach(i => { i.dataset.tocado = "1"; });
    if (!validarRegistro()) {
      if (!acepto.checked) showError(errReg, formReg, "Debes aceptar los términos de uso.");
      else {
        showError(errReg, formReg, "Revisa los campos marcados.");
        $(".form-panel[data-panel=registro] .is-invalid input")?.focus();
      }
      return;
    }

    btnReg.classList.add("is-loading");
    btnReg.disabled = true;
    try {
      const { ok, json } = await post("/api/register", {
        dni: regDni.value,
        usuario: regUsuario.value.trim(),
        correo: regCorreo.value.trim(),
        password: regPass.value,
        password2: regPass2.value,
        acepto: "true",
      });
      if (!ok) {
        showError(errReg, formReg, json.error || "No se pudo crear la cuenta.");
        // Si el servidor dice que el usuario ya existe, se marca ese campo.
        if (/DNI/.test(json.error || "")) { marcar(regDni, $("#errRegDni"), json.error); regDni.focus(); }
        else if (/ya existe/i.test(json.error || "")) {
          marcar(regUsuario, $("#errRegUsuario"), "Ese usuario ya está registrado. Elige otro.");
          regUsuario.focus();
        }
        return;
      }
      errReg.className = "login__ok";
      errReg.textContent = `¡Bienvenido, ${json.usuario.nombre}! Entrando…`;
      errReg.hidden = false;
      try { localStorage.setItem("gamelab.user", regDni.value); } catch {}
      try { sessionStorage.removeItem("gamelab.avisos.mostrado"); } catch {}
      setTimeout(() => { location.href = ACCESO.inicio; }, 700);
    } catch {
      showError(errReg, formReg, "No se pudo conectar. Comprueba tu conexión e inténtalo nuevamente.");
    } finally {
      btnReg.classList.remove("is-loading");
      validarRegistro();
    }
  });

  // Estado inicial de los dos formularios (botones deshabilitados, contadores a cero)
  validarLogin(false);
  validarRegistro(false);
})();
