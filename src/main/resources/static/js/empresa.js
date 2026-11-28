(async () => {
  'use strict';
  const form = document.getElementById('empresaForm');
  const estado = document.getElementById('empresaEstado');
  const key = 'gamelab.empresa.v1';
  let editando=null, empresas=[], fichaAnterior=null;
  const campos = ['nombre', 'razon', 'ruc', 'actividad', 'descripcion', 'publico', 'modalidad', 'mision', 'vision', 'correo', 'telefono', 'ciudad', 'direccion'];
  const leer = () => {
    const datos = Object.fromEntries(campos.map(k => [k, form.elements[k].value.trim()]));
    datos.servicios = [...form.querySelectorAll('[name="servicios"]:checked')].map(el => el.value);
    return datos;
  };
  function pintar() {
    const datos = leer();
    document.getElementById('empresaNombre').textContent = datos.nombre || 'Tu empresa';
    document.getElementById('empresaActividad').textContent = datos.actividad || 'Actividad comercial';
    document.getElementById('empresaDescripcion').textContent = datos.descripcion || 'Completa el formulario para ver aquí la presentación de tu negocio.';
    const resumen = document.getElementById('empresaResumen');
    resumen.replaceChildren();
    for (const [campo, titulo] of Object.entries({razon: 'Razón social', ruc: 'RUC', publico: 'Público objetivo', modalidad: 'Atención', mision: 'Misión', vision: 'Visión', correo: 'Correo', telefono: 'Teléfono', ciudad: 'Ciudad', direccion: 'Dirección'})) {
      if (!datos[campo]) continue;
      const dt = document.createElement('dt'); dt.textContent = titulo;
      const dd = document.createElement('dd'); dd.textContent = datos[campo];
      resumen.append(dt, dd);
    }
    const servicios = document.getElementById('empresaServicios');
    servicios.replaceChildren();
    for (const texto of datos.servicios.length ? datos.servicios : ['Selecciona los servicios de tu empresa.']) {
      const li = document.createElement('li'); li.textContent = texto; servicios.append(li);
    }
  }
  function completar(datos) {
    for (const campo of campos) form.elements[campo].value = typeof datos[campo] === 'string' ? datos[campo] : '';
    form.querySelectorAll('[name="servicios"]').forEach(el => { el.checked = Array.isArray(datos.servicios) && datos.servicios.includes(el.value); });
    pintar();
  }
  const rucEstado = document.getElementById('empresaRucEstado');
  form.elements.ruc.addEventListener('input', () => {
    form.elements.ruc.value = form.elements.ruc.value.replace(/[^0-9]/g, '');
    rucEstado.textContent = 'Consulta razón social y domicilio fiscal con Decolecta / SUNAT.';
  });
  document.getElementById('empresaConsultarRuc').addEventListener('click', async () => {
    if (!puedeEditar) return;
    const ruc = form.elements.ruc.value;
    if (!/^[0-9]{11}$/.test(ruc)) { rucEstado.textContent = 'Escribe un RUC de exactamente 11 dígitos.'; form.elements.ruc.focus(); return; }
    bloquear(true); rucEstado.textContent = 'Consultando RUC…';
    try {
      const res = await fetch('/api/empresa/ruc', {method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({ruc})});
      const datos = await res.json();
      if (!res.ok) throw new Error(datos.error || 'No se pudo consultar el RUC.');
      const texto = campo => typeof datos[campo] === 'string' ? datos[campo].trim() : '';
      if (texto('numero_documento') !== ruc || !texto('razon_social')) throw new Error('La respuesta no contiene una razón social válida para ese RUC.');
      const razon=texto('razon_social'), direccion=texto('direccion') || texto('dirección'), ciudad=texto('provincia') || texto('distrito') || texto('departamento');
      if (razon.length>150 || direccion.length>200 || ciudad.length>100) throw new Error('Los datos recibidos superan el tamaño de la ficha. Complétalos manualmente.');
      form.elements.razon.value=razon;
      form.elements.direccion.value=direccion==='-' ? '' : direccion;
      form.elements.ciudad.value=ciudad==='-' ? '' : ciudad;
      // El nombre comercial y el contacto no se deducen de la razón social.
      pintar();
      rucEstado.textContent=`RUC consultado. Estado: ${texto('estado') || 'no informado'}. Condición: ${texto('condicion') || 'no informada'}.`;
      estado.textContent='Razón social y domicilio fiscal completados. Revisa los datos y pulsa Guardar empresa; todavía no se han guardado.';
    } catch(error) { rucEstado.textContent=error.message; }
    finally { bloquear(!puedeEditar); }
  });
  form.addEventListener('input', () => { pintar(); estado.textContent = 'Tienes cambios sin guardar.'; });
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const datos = leer();
    completar(datos);
    if (!form.reportValidity()) return;
    try {
      bloquear(true);
      estado.textContent = 'Guardando empresa…';
      const respuesta = await pedir({method: editando ? 'PUT' : 'POST', headers: {'Content-Type': 'application/x-www-form-urlencoded'}, body: new URLSearchParams({...datos, servicios: datos.servicios.join('|')})}, editando ? '/api/empresa/'+editando : '/api/empresa');
      editando=respuesta.empresa.id; completar(respuesta.empresa);
      document.getElementById("empresaFormTitulo").textContent="Editar empresa";
      await cargarLista();
      try { localStorage.removeItem(key); } catch { /* La base de datos ya confirmó el guardado. */ }
      estado.textContent = 'Empresa guardada correctamente.';
    } catch (error) { estado.textContent = error.message; }
    finally { bloquear(!puedeEditar); }
  });
  document.getElementById('empresaEjemplo').addEventListener('click', () => {
    nueva();
    completar({nombre: 'GameLab', actividad: 'Venta y comparación de laptops', descripcion: 'Empresa dedicada a la venta y comparación de laptops. Ayudamos a elegir equipos según su procesador, tarjeta gráfica, memoria y presupuesto.', publico: 'Gamers y creadores de contenido', modalidad: 'Tienda física y virtual', mision: 'Ayudar a cada cliente a encontrar la laptop adecuada con información clara y asesoría personalizada.', vision: 'Ser una tienda de referencia en laptops y tecnología para nuestra comunidad.', correo: 'contacto@gamelab.example', telefono: '000000000', ciudad: 'Lima', servicios: ['Comparación de laptops', 'Venta de laptops', 'Asesoría de compra']});
    estado.textContent = 'Ejemplo ficticio cargado, todavía sin guardar. Sustituye el contacto por los datos reales.';
  });
  let puedeEditar = false;
  function bloquear(valor) {
    form.querySelectorAll('input, select, textarea, button').forEach(el => { el.disabled = valor; });
    for(const id of ['empresaNueva','empresaRecargar','empresaAnterior'])document.getElementById(id).disabled=valor;
    document.querySelectorAll('#empresaFilas button').forEach(el=>{el.disabled=valor;});
  }
  async function pedir(opciones, url='/api/empresa') {
    const respuesta = await fetch(url, opciones);
    if (respuesta.status === 401) { location.replace('/login.html'); throw new Error('Debes iniciar sesión de nuevo.'); }
    const datos = await respuesta.json();
    if (!respuesta.ok || !datos.ok) throw new Error(datos.error || 'No se pudo acceder a la empresa.');
    return datos;
  }
  const reintentar = document.createElement('button');
  reintentar.type = 'button'; reintentar.className = 'btn btn--ghost';
  reintentar.textContent = 'Reintentar carga'; reintentar.hidden = true;
  estado.after(reintentar);
  function pintarLista() {
    const q=document.getElementById('empresaBuscar').value.trim().toLocaleLowerCase('es');
    const visibles=empresas.filter(e=>`${e.nombre} ${e.razon} ${e.ruc}`.toLocaleLowerCase('es').includes(q));
    const filas=document.getElementById('empresaFilas');filas.replaceChildren();
    document.getElementById('empresaListaEstado').textContent=`${visibles.length} de ${empresas.length} empresas registradas`;
    for(const empresa of visibles){
      const tr=document.createElement('tr');for(const valor of [empresa.nombre+' · '+empresa.razon,empresa.ruc,empresa.ciudad]){const td=document.createElement('td');td.textContent=valor;tr.append(td);}
      const td=document.createElement('td'),btn=document.createElement('button');btn.type='button';btn.className='btn btn--ghost btn--sm';btn.textContent='Editar';
      btn.addEventListener('click',()=>{if(!puedeEditar || form.elements.nombre.disabled)return;editando=empresa.id;completar(empresa);document.getElementById('empresaFormTitulo').textContent='Editar empresa';rucEstado.textContent='Puedes consultar el RUC para actualizar los datos fiscales.';estado.textContent='Editando '+empresa.nombre+'. Los cambios aún no se guardaron.';form.scrollIntoView({block:'start'});form.elements.nombre.focus();});
      td.append(btn);tr.append(td);filas.append(tr);
    }
  }
  function nueva(){if(!puedeEditar || form.elements.nombre.disabled)return;editando=null;form.reset();pintar();document.getElementById('empresaFormTitulo').textContent='Registrar empresa';rucEstado.textContent='Consulta razón social y domicilio fiscal con Decolecta / SUNAT.';estado.textContent='Nueva ficha. Las empresas anteriores permanecerán guardadas.';form.elements.nombre.focus();}
  async function cargarLista(){
    const r=await pedir();empresas=r.items;fichaAnterior=r.fichaAnterior;puedeEditar=r.puedeEditar===true;
    document.getElementById('empresaAnterior').hidden=!fichaAnterior;pintarLista();
  }
  async function cargar(){bloquear(true);reintentar.hidden=true;try{await cargarLista();estado.textContent='Registro de empresas cargado. Selecciona Editar o registra una nueva empresa.';}catch(error){estado.textContent=error.message;reintentar.hidden=false;}finally{bloquear(!puedeEditar);}}
  document.getElementById('empresaBuscar').addEventListener('input',pintarLista);
  document.getElementById('empresaNueva').addEventListener('click',nueva);
  document.getElementById('empresaRecargar').addEventListener('click',cargar);
  document.getElementById('empresaAnterior').addEventListener('click',()=>{if(!puedeEditar || form.elements.nombre.disabled)return;nueva();completar(fichaAnterior);estado.textContent='Ficha anterior recuperada como borrador. Revisa el RUC y guarda para registrarla como empresa asociada.';});
  reintentar.addEventListener('click', cargar);
  pintar();
  try {
    const respuesta = await fetch("/api/me");
    const datos = await respuesta.json();
    if (respuesta.ok && datos.usuario.rol === "ADMIN") await cargar();
    else bloquear(true);
  } catch { bloquear(true); }
})();
