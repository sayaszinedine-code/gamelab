(() => {
  const form=document.getElementById('avisosForm'), details=document.getElementById('direccionMapaDetalle'), estado=document.getElementById('mapaEstado');
  let map, marker, temporizador, solicitud, revision=0, pendiente=false;
  const direccion=form.elements.direccion;
  function cancelar(){pendiente=false;clearTimeout(temporizador);solicitud?.abort();revision++;}
  direccion.addEventListener('input',cancelar);
  document.getElementById('avisosDialog').addEventListener('close',cancelar);
  const lat=()=>form.elements.latitud, lng=()=>form.elements.longitud;
  const ocupado=()=>form.elements.dni.disabled;
  function punto() { return lat().value!=='' && lng().value!=='' && Number.isFinite(Number(lat().value)) && Number.isFinite(Number(lng().value)) ? [Number(lat().value),Number(lng().value)] : null; }
  function pintar() {
    const p=punto(); estado.textContent=p ? `Ubicación seleccionada: ${p[0].toFixed(6)}, ${p[1].toFixed(6)}. Guarda tus datos para conservarla.` : 'Sin ubicación seleccionada.';
    if(!map)return;
    if(marker) { marker.remove(); marker=null; }
    if(p) {
      marker=L.marker(p,{draggable:true,icon:L.divIcon({className:'mapa-pin',html:'<span></span>',iconSize:[26,36],iconAnchor:[13,36]}),alt:'Ubicación seleccionada',title:'Ubicación seleccionada: arrastra para ajustar'}).addTo(map);
      marker.on('dragend',()=>{ if(ocupado()){pintar();return;} const pos=marker.getLatLng(); elegir(pos); });
    }
  }
  async function buscarDireccion(turno,anterior) {
    solicitud=new AbortController();
    try {
      const res=await fetch('/api/preferencias/direccion',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({latitud:lat().value,longitud:lng().value}),signal:solicitud.signal});
      const datos=await res.json();
      if(turno!==revision || ocupado() || !document.getElementById('avisosDialog').open)return;
      if(!res.ok)throw new Error(datos.error || 'No se encontró la dirección.');
      const a=datos.address || {};
      const calle=a.road || a.pedestrian || a.residential || a.footway || '';
      const partes=[calle ? [calle,a.house_number].filter(Boolean).join(' ') : '',a.suburb || a.neighbourhood,a.city || a.town || a.village || a.county,a.state];
      const texto=[...new Set(partes.filter(v=>typeof v==='string' && v.trim()))].join(', ') || datos.display_name;
      if(typeof texto!=='string' || !texto.trim())throw new Error('No se encontró una dirección para ese punto. Escríbela manualmente.');
      if(direccion.value!==anterior)return;
      direccion.value=texto.slice(0,200); direccion.setCustomValidity(''); direccion.removeAttribute('aria-invalid');
      document.getElementById('avDireccionError').textContent='';
      estado.textContent='Dirección completada. Revisa la calle y añade el número o referencias antes de guardar.';
    }catch(error){if(error.name!=='AbortError' && turno===revision)estado.textContent=error.message+' Se conserva la dirección escrita.';}
    finally { if(turno===revision)pendiente=false; }
  }
  function elegir(pos) {
    if(ocupado())return;cancelar();lat().value=pos.lat.toFixed(6);lng().value=pos.lng.toFixed(6);pintar();
    pendiente=true;estado.textContent='Buscando la dirección del punto seleccionado…';
    const turno=revision, anterior=direccion.value;
    temporizador=setTimeout(()=>buscarDireccion(turno,anterior),1200);
  }
  details.addEventListener('toggle',()=>{
    if(!details.open)return;
    if(!window.L){estado.textContent='No se pudo cargar el mapa. Puedes escribir tu dirección y guardar sin ubicación.';return;}
    if(!map) {
      map=L.map('direccionMapa',{scrollWheelZoom:false}).setView(punto() || [-12.0464,-77.0428],punto()?17:12);
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'}).addTo(map).on('tileerror',()=>{estado.textContent='No se pudo cargar parte del mapa. Revisa tu conexión; puedes escribir la dirección manualmente.';});
      map.on('click',e=>elegir(e.latlng));
    }
    map.invalidateSize(); pintar();
  });
  document.getElementById('mapaCentro').addEventListener('click',()=>{if(map)elegir(map.getCenter());});
  document.getElementById('mapaQuitar').addEventListener('click',()=>{if(ocupado())return;cancelar();lat().value='';lng().value='';pintar();});
  window.DireccionMapa={get pendiente(){return pendiente;},cargar(cliente){cancelar();lat().value=cliente?.latitud || '';lng().value=cliente?.longitud || '';details.open=false;pintar();if(map)map.setView(punto() || [-12.0464,-77.0428],punto()?17:12);}};
})();
