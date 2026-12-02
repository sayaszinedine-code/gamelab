(async () => {
  'use strict';
  const dialog = document.getElementById('avisosDialog');
  const form = document.getElementById('avisosForm');
  const abrir = document.getElementById('abrirAvisos');
  const cerrar = document.getElementById('avisosCerrar');
  const estado = document.getElementById('avisosEstado');
  let usuario = '', ocupado = false, focoAnterior;
  const campos = ['dni','nombres','apellidos','direccion','correo','telefono'];
  const errores = {dni:'avDniError',nombres:'avNombresError',apellidos:'avApellidosError',direccion:'avDireccionError',correo:'avCorreoError',telefono:'avTelefonoError'};
  const checks = ['porCorreo', 'porTelefono', 'novedades', 'ofertas'];
  function bloquear(valor) { ocupado = valor; form.querySelectorAll('input,select,button').forEach(el => { el.disabled = valor; }); }
  async function pedir(opciones) {
    const res = await fetch('/api/preferencias', opciones);
    if (res.status === 401) { location.replace('/login.html'); throw new Error('Inicia sesión de nuevo.'); }
    const datos = await res.json();
    if (!res.ok) throw new Error(datos.error || 'No se pudo completar la solicitud.');
    return datos;
  }
  function cerrarDialogo() { if (ocupado) return; dialog.close(); (focoAnterior?.isConnected && focoAnterior !== document.body ? focoAnterior : abrir).focus(); }
  let confirmacionTimer;
  function confirmarGuardado() {
    let mensaje = document.getElementById('avisosConfirmacion');
    if (!mensaje) {
      mensaje = document.createElement('div'); mensaje.id = 'avisosConfirmacion';
      mensaje.className = 'toast toast--ok'; mensaje.setAttribute('role', 'status');
      document.body.appendChild(mensaje);
    }
    mensaje.textContent = 'Tus datos y preferencias se guardaron correctamente.';
    mensaje.hidden = false;
    clearTimeout(confirmacionTimer);
    confirmacionTimer = setTimeout(() => { mensaje.hidden = true; }, 3500);
  }
  function validar() {
    if (window.DireccionMapa.pendiente) { estado.textContent = "Espera a que termine la búsqueda de la dirección antes de guardar."; return false; }
    if (!form.elements.aceptaTerminos.checked) {
      document.getElementById('avisosTerminosError').textContent = 'Debes aceptar los términos y condiciones antes de guardar.';
      form.elements.aceptaTerminos.focus(); return false;
    }
    let primero;
    for (const nombre of campos) {
      const campo=form.elements[nombre];
      const error=window.ClienteValidation.error(nombre,campo.value);
      campo.setAttribute('aria-invalid',String(Boolean(error)));campo.setCustomValidity(error);
      document.getElementById(errores[nombre]).textContent=error;
      if(error && !primero)primero=campo;
    }
    if(primero){primero.focus();return false;}
    if ((form.elements.porCorreo.checked || form.elements.porTelefono.checked) && !form.elements.novedades.checked && !form.elements.ofertas.checked) {
      estado.textContent = 'Selecciona nuevas laptops, ofertas o ambas opciones.'; return false;
    }
    return true;
  }
  const CLAVE_POSPUESTO = 'gamelab.avisos.pospuesto.';
  let dniCuenta = '';
  async function mostrar(precargados) {
    focoAnterior = document.activeElement;
    dialog.showModal(); bloquear(true); estado.textContent = 'Cargando tus preferencias…';
    try {
      const datos = precargados?.ok ? precargados : await pedir(); form.reset();
      document.getElementById('avisosTerminosError').textContent = '';
      document.getElementById('avisosTerminosDetalle').open = false;
      const p = datos.preferencias;
      window.DireccionMapa.cargar(datos.cliente);
      campos.forEach(c => { form.elements[c].value = datos.cliente?.[c] ?? p?.[c] ?? ''; });
      // El correo con el que se registró la cuenta sirve de punto de partida.
      if (!form.elements.correo.value) form.elements.correo.value = datos.correoCuenta || '';
      checks.forEach(c => { form.elements[c].checked = p?.[c] === true; });
      form.elements.canalTelefono.value = p?.canalTelefono || 'sms';
      document.getElementById('avCorreoError').textContent = ''; document.getElementById('avTelefonoError').textContent = '';
      for (const c of campos) { document.getElementById(errores[c]).textContent = ''; form.elements[c].setCustomValidity(''); form.elements[c].removeAttribute('aria-invalid'); }
      estado.textContent = '';
      document.getElementById('avisosDisponibilidad').textContent = datos.envioActivo ? 'Los avisos se enviarán solo por los canales que autorices y que estén disponibles.' : 'Los avisos aún no están disponibles. Puedes guardar tus preferencias desde ahora.';
      // La cuenta ya tiene su DNI verificado: no se lo volvemos a pedir.
      if (!form.elements.dni.value && dniCuenta) form.elements.dni.value = dniCuenta;
      bloquear(false);
      (campos.map(c => form.elements[c]).find(el => !el.value) || form.elements.dni).focus();
      // Se abrió: no vuelve a aparecer solo en 30 días (antes salía en cada inicio de sesión).
      try { localStorage.setItem(CLAVE_POSPUESTO + usuario, String(Date.now())); } catch {}
    } catch (e) { estado.textContent = e.message + ' Cierra y abre Mis avisos para reintentar.'; ocupado = false; cerrar.disabled = false; }
  }
  for (const campo of ['correo','telefono','dni']) {
    const el = form.elements[campo];
    el.addEventListener('keydown', e => { if (e.key === ' ') e.preventDefault(); });
    el.addEventListener('input', () => { el.value = el.value.replace(campo === 'correo' ? /\s/g : /[^0-9]/g, ''); });
  }
  form.elements.aceptaTerminos.addEventListener('change', () => { document.getElementById('avisosTerminosError').textContent = ''; });
  form.addEventListener('submit', async e => {
    e.preventDefault(); if (ocupado || !validar()) return;
    const body = new URLSearchParams({canalTelefono:form.elements.canalTelefono.value, aceptaTerminos:String(form.elements.aceptaTerminos.checked), versionTerminos:'2'});
    campos.forEach(c => body.set(c,form.elements[c].value));
    ['latitud','longitud'].forEach(c => body.set(c,form.elements[c].value));
    checks.forEach(c => body.set(c,String(form.elements[c].checked)));
    bloquear(true);
    try {
      await pedir({method:'PUT',headers:{'Content-Type':'application/x-www-form-urlencoded'},body});
      bloquear(false);
      cerrarDialogo();
      confirmarGuardado();
    } catch (error) { estado.textContent = error.message; estado.scrollIntoView({block:'nearest'}); }
    finally { bloquear(false); }
  });
  document.getElementById('avisosConsultarDni').addEventListener('click', async () => {
    const dni=form.elements.dni.value;
    const error=window.ClienteValidation.error('dni',dni);
    document.getElementById('avDniError').textContent=error;
    if(error){form.elements.dni.focus();return;}
    bloquear(true);estado.textContent='Consultando DNI…';
    try {
      const res=await fetch('/api/preferencias/dni',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({dni})});
      const datos=await res.json();if(!res.ok)throw new Error(datos.error || 'No se pudo consultar el DNI.');
      const nombres=datos.first_name ?? datos.nombres, paterno=datos.first_last_name ?? datos.apellidoPaterno, materno=datos.second_last_name ?? datos.apellidoMaterno;
      const numero=datos.document_number ?? datos.numeroDocumento;
      if(numero && numero!==dni)throw new Error('La respuesta no corresponde al DNI consultado.');
      if(typeof nombres!=='string' || typeof paterno!=='string' || (materno!=null && typeof materno!=='string') || !nombres.trim() || !paterno.trim())throw new Error('El proveedor no devolvió nombres válidos.');
      form.elements.nombres.value=nombres.trim();form.elements.apellidos.value=`${paterno} ${materno || ''}`.trim();
      for(const c of ['dni','nombres','apellidos']) {form.elements[c].setCustomValidity('');form.elements[c].removeAttribute('aria-invalid');document.getElementById(errores[c]).textContent='';}
      estado.textContent=(datos.simulada?'SIMULACIÓN — verificación de prueba: datos ficticios. ':'Verificado con RENIEC. ')+'Completa tu contacto y pulsa Guardar mis datos.';
    }catch(e){estado.textContent=e.message;}finally{bloquear(false);}
  });
  abrir.addEventListener('click',mostrar); cerrar.addEventListener('click',cerrarDialogo);
  dialog.addEventListener('cancel', e => { if (ocupado) e.preventDefault(); });
  try {
    const res = await fetch('/api/me'); const me = await res.json();
    if (!res.ok || me.usuario.rol !== 'USER') return;
    usuario = me.usuario.usuario; dniCuenta = me.usuario.dni || ''; abrir.hidden = false;
    let visto = false; try { visto = Date.now() - Number(localStorage.getItem(CLAVE_POSPUESTO + usuario) || 0) < 30 * 864e5; } catch {}
    if (!visto) {
      const datos = await pedir();
      // Solo se abre sola si el cliente aún no llenó nada. El registro ya crea la ficha,
      // pero sin teléfono: eso cuenta como «sin llenar».
      // Quien ya la llenó la cambia desde el botón «Mis avisos».
      if (!datos.preferencias && (!datos.cliente || !datos.cliente.telefono)) await mostrar(datos);
    }
  } catch { /* Mis avisos vuelve a cargar las preferencias al abrirse. */ }
})();
