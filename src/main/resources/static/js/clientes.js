(async () => {
  'use strict';
  const form = document.getElementById('clienteForm');
  const estado = document.getElementById('clienteEstado');
  const listaEstado = document.getElementById('clienteListaEstado');
  const buscar = document.getElementById('clienteBuscar');
  const filas = document.getElementById('clienteFilas');
  const campos = ['dni','nombres','apellidos','correo','telefono','direccion'];
  let clientes = [], editando = null, ocupado = false;
  function validarCampo(campo) {
    const input = form.elements[campo];
    const mensaje = window.ClienteValidation.error(campo, input.value);
    input.setCustomValidity(mensaje);
    input.setAttribute('aria-invalid', String(Boolean(mensaje)));
    document.getElementById('clienteError-' + campo).textContent = mensaje;
    return !mensaje;
  }
  function limpiarErrores() {
    campos.forEach(campo => {
      const input = form.elements[campo];
      input.setCustomValidity(''); input.removeAttribute('aria-invalid');
      document.getElementById('clienteError-' + campo).textContent = '';
    });
  }
  for (const campo of campos) {
    const input = form.elements[campo];
    if (['correo', 'dni', 'telefono'].includes(campo)) {
      // Impide insertar espacios con teclado físico o virtual.
      // El evento input de abajo también limpia pegados y autocompletado.
      input.addEventListener('keydown', event => {
        if (event.key === ' ') event.preventDefault();
      });
      input.addEventListener('beforeinput', event => {
        if (event.data && /^\s+$/.test(event.data) && event.cancelable) {
          event.preventDefault();
        }
      });
    }
    input.addEventListener('blur', () => validarCampo(campo));
    input.addEventListener('input', () => {
      // Correo sin espacios; documentos y teléfono solo admiten dígitos.
      const original = input.value;
      const limpio = ['dni','telefono'].includes(campo) ? original.replace(/[^0-9]/g, '') : campo === 'correo' ? original.replace(/\s/g, '') : original;
      if (limpio !== original) {
        const posicion = input.selectionStart;
        input.value = limpio;
        if (posicion !== null && input.type !== 'email') {
          const cursor = original.slice(0, posicion).replace(campo === 'correo' ? /\s/g : /[^0-9]/g, '').length;
          input.setSelectionRange(cursor, cursor);
        }
      }
      validarCampo(campo);
    });
  }
  function bloquear(valor) {
    ocupado = valor;
    form.querySelectorAll('input,button').forEach(el => { el.disabled = valor; });
    filas.querySelectorAll('button').forEach(el => { el.disabled = valor; });
  }
  async function pedir(url, opciones) {
    const res = await fetch(url, opciones);
    if (res.status === 401) { location.replace('/admin-login.html'); throw new Error('La sesión ha vencido.'); }
    const json = await res.json();
    if (!res.ok || json.ok === false) throw new Error(json.error || 'No se pudo completar la solicitud.');
    return json;
  }
  function nuevo() {
    editando = null; form.reset(); limpiarErrores();
    document.getElementById('clienteTitulo').textContent = 'Nuevo cliente';
  }
  function pintar() {
    filas.replaceChildren();
    const q = buscar.value.trim().toLocaleLowerCase('es');
    const visibles = clientes.filter(c => `${c.dni} ${c.nombres} ${c.apellidos}`.toLocaleLowerCase('es').includes(q));
    listaEstado.textContent = `${visibles.length} de ${clientes.length} clientes`;
    for (const c of visibles) {
      const tr = document.createElement('tr');
      for (const texto of [`${c.nombres} ${c.apellidos}\nDNI: ${c.dni}${c.usuario ? "\nCuenta: " + c.usuario : ""}`, `${c.correo}\n${c.telefono}`]) {
        const td = document.createElement('td'); td.textContent = texto; td.style.whiteSpace = 'pre-line'; td.style.padding = '14px 8px'; tr.append(td);
      }
      const acciones = document.createElement('td');
      if (c.latitud && c.longitud && Number.isFinite(Number(c.latitud)) && Number.isFinite(Number(c.longitud))) {
        const mapa=document.createElement('a'); mapa.textContent='Ver ubicación'; mapa.className='btn btn--ghost btn--sm'; mapa.target='_blank'; mapa.rel='noopener noreferrer';
        mapa.href=`https://www.openstreetmap.org/?mlat=${encodeURIComponent(c.latitud)}&mlon=${encodeURIComponent(c.longitud)}#map=18/${encodeURIComponent(c.latitud)}/${encodeURIComponent(c.longitud)}`;
        acciones.append(mapa);
      }
      for (const [titulo, fn] of [['Editar', () => {
        editando = c.id; limpiarErrores(); campos.forEach(k => { form.elements[k].value = c[k]; validarCampo(k); });
        document.getElementById('clienteTitulo').textContent = 'Editar cliente';
        estado.textContent = 'Modifica los datos y guarda los cambios.'; form.elements.dni.focus();
      }], ['Eliminar', async () => {
        if (!confirm(`¿Eliminar a ${c.nombres} ${c.apellidos} (DNI ${c.dni})? Si tiene una cuenta GameLab vinculada, también se eliminarán su acceso, preferencias, carrito, pedidos y datos relacionados. Esta acción no se puede deshacer.`)) return;
        bloquear(true);
        try {
          await pedir('/api/clientes/' + c.id, {method: 'DELETE'});
          if (editando === c.id) nuevo();
          estado.textContent = c.usuario ? 'Cliente, cuenta y datos relacionados eliminados.' : 'Cliente eliminado.'; await cargar();
        } catch (error) { estado.textContent = error.message; }
        finally { bloquear(false); }
      }]]) {
        const btn = document.createElement('button'); btn.type = 'button'; btn.textContent = titulo; btn.className = 'btn btn--ghost btn--sm'; btn.disabled = ocupado;
        btn.addEventListener('click', fn); acciones.append(btn);
      }
      tr.append(acciones); filas.append(tr);
    }
  }
  async function cargar() {
    try { clientes = (await pedir('/api/clientes')).items; pintar(); }
    catch (error) { listaEstado.textContent = error.message + ' Pulsa Actualizar lista para reintentar.'; }
  }
  form.addEventListener('submit', async event => {
    event.preventDefault(); if (ocupado) return;
    ['nombres','apellidos','direccion'].forEach(k => { form.elements[k].value = form.elements[k].value.trim(); });
    const invalidos = campos.filter(k => !validarCampo(k));
    if (invalidos.length) { estado.textContent = 'Revisa los campos marcados antes de guardar.'; form.elements[invalidos[0]].focus(); return; }
    const body = new URLSearchParams(new FormData(form));
    bloquear(true);
    try {
      await pedir('/api/clientes' + (editando ? '/' + editando : ''), {method: editando ? 'PUT' : 'POST', headers: {'Content-Type':'application/x-www-form-urlencoded'}, body});
      nuevo(); estado.textContent = 'Cliente guardado correctamente.'; await cargar();
    } catch (error) { estado.textContent = error.message; }
    finally { bloquear(false); }
  });
  document.getElementById('clienteNuevo').addEventListener('click', () => { nuevo(); estado.textContent = ''; });
  document.getElementById('clienteRecargar').addEventListener('click', cargar);
  buscar.addEventListener('input', pintar);
  document.getElementById('clienteDniConsultar').addEventListener('click', async () => {
    const dni = form.elements.dni.value;
    if (!validarCampo('dni')) { estado.textContent = 'Escribe un DNI de 8 dígitos.'; form.elements.dni.focus(); return; }
    bloquear(true); estado.textContent = 'Consultando DNI…';
    try {
      const datos = await pedir('/api/clientes/dni', {method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({dni})});
      const nombres = datos.first_name ?? datos.nombres;
      const paterno = datos.first_last_name ?? datos.apellidoPaterno;
      const materno = datos.second_last_name ?? datos.apellidoMaterno;
      const numero = datos.document_number ?? datos.numeroDocumento;
      if (numero && numero !== dni) throw new Error('La respuesta no corresponde al DNI consultado.');
      if (typeof nombres !== 'string' || typeof paterno !== 'string' || (materno != null && typeof materno !== 'string') || !nombres.trim() || !paterno.trim()) throw new Error('El proveedor no devolvió nombres válidos para este DNI.');
      form.elements.nombres.value = nombres.trim();
      form.elements.apellidos.value = `${paterno} ${materno || ''}`.trim();
      validarCampo('nombres'); validarCampo('apellidos');
      estado.textContent = (datos.simulada ? 'SIMULACIÓN — verificación de prueba: datos ficticios. ' : 'Verificado con RENIEC. ') + 'Revisa el contacto y pulsa Guardar cliente.';
    } catch (error) { estado.textContent = error.message; }
    finally { bloquear(false); }
  });
  async function cargarEnvios() {
    const salida = document.getElementById('enviosEstado');
    try {
      const r = await pedir('/api/clientes/envios');
      const nombres = {PENDIENTE:'Pendientes',PROCESANDO:'En proceso',ACEPTADO_PROVEEDOR:'Aceptados por el proveedor (entrega no confirmada)',ERROR:'Rechazados',REVISAR:'Requieren revisión',CANCELADO:'Cancelados'};
      salida.textContent = `Envío ${r.activo ? 'activado' : 'desactivado'}. Correo: ${r.correoConfigurado ? 'configurado' : 'sin configurar'}. SMS: ${r.smsConfigurado ? 'configurado' : 'sin configurar'}. WhatsApp: ${r.whatsappConfigurado ? 'configurado' : 'sin configurar'}. ` + Object.entries(r.estados).map(([k,v]) => `${nombres[k] || k}: ${v}`).join(' · ');
    } catch(e) { salida.textContent = e.message; }
  }
  document.getElementById('enviosActualizar').addEventListener('click', cargarEnvios);
  bloquear(true);
  try {
    const me = await pedir('/api/me');
    if (me.usuario.rol !== 'ADMIN') return;
    await cargar(); await cargarEnvios(); bloquear(false);
  } catch (error) { estado.textContent = error.message; }
})();
