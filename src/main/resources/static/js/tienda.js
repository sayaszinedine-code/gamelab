(() => {
 'use strict';
 const $=s=>document.querySelector(s),esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
 const money=n=>new Intl.NumberFormat('es-PE',{style:'currency',currency:'USD'}).format(Number(n));
 let admin=false,yape=null,usuario='',products=[],cart=[],cartListo=false,undoCart='',undoStock='',busy=false,checkoutKey=null,routeVersion=0;
 const status=s=>{$('#shopStatus').textContent=s;};
 // Black Friday: el servidor ya manda precio de oferta y precio_lista; aquí solo se muestra el tachado.
 const enOferta=p=>Number(p.descuento)>0&&Number(p.precio_lista)>Number(p.precio);
 const precioUnidad=p=>enOferta(p)?`<s class="bf-tachado">${money(p.precio_lista)}</s>${money(p.precio)}`:money(p.precio);
 const ahorroCarrito=()=>cart.reduce((s,p)=>s+(enOferta(p)?(Number(p.precio_lista)-Number(p.precio))*Number(p.cantidad):0),0);
 const foto=id=>window.LAPTOP_PHOTOS?.[id]?.src||'';
 const fotoHtml=(id,alt,clase='ck-foto')=>`<span class="${clase}">${foto(id)?`<img src="${esc(foto(id))}" alt="${esc(alt)}" loading="lazy">`:'<svg viewBox="0 0 240 160" aria-hidden="true"><rect x="40" y="20" width="160" height="104" rx="6"/><path d="M40 124 20 142H220L200 124"/></svg>'}</span>`;
 async function api(path,data){const r=await fetch('/api/tienda/'+path,data?{method:'POST',body:new URLSearchParams(data)}:{});if(r.status===401){location.href='/login.html';throw Error('Inicia sesión nuevamente');}const d=await r.json();if(!r.ok)throw Error(d.error||'No se pudo completar la operación');return d;}
 async function action(fn){if(busy)return;busy=true;status('Procesando…');try{await fn();}catch(e){status(e.message);}finally{busy=false;}}
 function productCard(p){const photo=window.LAPTOP_PHOTOS?.[p.id];return `<article class="shop-product"><div class="shop-product__media">${photo?`<img src="${esc(photo.src)}" alt="${esc(p.modelo)}" loading="lazy">`:'<svg class="shop-product__placeholder" viewBox="0 0 240 160" aria-hidden="true"><rect x="40" y="20" width="160" height="104" rx="6"/><path d="M40 124 20 142H220L200 124M80 62l28 28 48-48"/></svg><span class="shop-product__no-photo">Imagen no disponible</span>'}</div><span class="eyebrow">${esc(p.marca)}</span><h2>${esc(p.modelo)}</h2>${photo?.note?`<small class="muted">${esc(photo.note)}</small>`:""}<strong class="shop-price">${precioUnidad(p)}</strong>${enOferta(p)?`<span class="bf-linea">Black Friday −${esc(p.descuento)} %</span>`:''}<span>${Number(p.stock)>0?esc(p.stock)+' unidades de prueba disponibles':'Agotado'}</span><div class="shop-actions"><a href="#/laptop/${encodeURIComponent(p.id)}">Ver características</a></div>${admin?`<form class="stock-form" data-stock="${esc(p.id)}"><label>Stock de prueba<input name="stock" type="number" min="0" max="10000" value="${esc(p.stock)}" required></label><button class="btn btn--ghost" type="submit">Guardar</button></form>`:''}</article>`;}
 function renderProducts(){const q=$('#shopSearch').value.toLowerCase().trim();let lista=products.filter(p=>(p.marca+' '+p.modelo).toLowerCase().includes(q));const selected=new URLSearchParams(location.search).get('producto');if(selected)lista.sort((a,b)=>Number(b.id===selected)-Number(a.id===selected));$('#shopProducts').innerHTML=lista.map(productCard).join('')||'<p>No hay equipos con esa búsqueda.</p>';}
 async function refreshCart(){const d=await api('carrito');cart=d.items;cartListo=true;undoCart=d.deshacer||'';$('#badgeCarrito').textContent=unidades();}
 const unidades=()=>cart.reduce((a,p)=>a+Number(p.cantidad),0);
 const subtotalCarrito=()=>cart.reduce((s,p)=>s+Number(p.precio)*Number(p.cantidad),0);

 // =========================================================
 //  Pasos de la compra: Carrito → Envío → Pago → Confirmación
 //  (#/carrito, #/carrito/envio, #/carrito/pago y #/pedido/<id>/listo)
 // =========================================================
 let paso='carrito';
 const PASOS=[['carrito','Carrito','#/carrito'],['envio','Envío','#/carrito/envio'],['pago','Pago','#/carrito/pago'],['listo','Confirmación','']];
 function pasosHtml(actual){const i=PASOS.findIndex(p=>p[0]===actual);return `<ol>${PASOS.map(([clave,titulo,href],j)=>{const hecho=j<i||actual==='listo',link=hecho&&href&&actual!=='listo';const cuerpo=`<span class="ck-pasos__n">${hecho?'✓':j+1}</span><span class="ck-pasos__t">${titulo}</span>`;return `<li class="${hecho?'is-hecho':j===i?'is-actual':''}"${j===i?' aria-current="step"':''}>${link?`<a href="${href}">${cuerpo}</a>`:cuerpo}</li>`;}).join('')}</ol>`;}

 // El costo del envío lo cotiza el servidor (STRATEGY); aquí solo se suma para mostrarlo.
 let envioElegido=null,recojoInfo=null,entregaForm=null,cuponMsg='';
 const opcionEnvio=()=>$('#checkout').elements.entrega.value==='RECOJO'?recojoInfo:envioElegido;
 const metodoActual=()=>$('#checkout').elements.metodo.value;
 const yapeReal=()=>!!yape?.activo;
 const esBilletera=m=>m==='YAPE'||m==='PLIN';
 const textoPagar=total=>esBilletera(metodoActual())?'Ya pagué, enviar operación':'Pagar con tarjeta · '+money(total);
 const SELLOS='<ul class="ck-sellos"><li><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 4 6v6c0 4.5 3.4 8.3 8 9 4.6-.7 8-4.5 8-9V6z"/><path d="m8.5 12 2.5 2.5 4.5-5"/></svg><span><b>Compra protegida</b>Solo guardamos el método y los últimos dígitos</span></li><li><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h11v9H3zM14 10h4l3 3v3h-7"/><circle cx="7" cy="17.5" r="1.8"/><circle cx="17" cy="17.5" r="1.8"/></svg><span><b>Envío a todo el Perú</b>Olva, Shalom y delivery en Lima</span></li><li><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 3h9l3 3v15H6z"/><path d="M9 9h6M9 13h6M9 17h3"/></svg><span><b>Comprobante de compra</b>Lo descargas e imprimes al pagar</span></li><li><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 10h16v10H4zM3 6h18l-1 4H4z"/><path d="M10 20v-5h4v5"/></svg><span><b>Recojo gratis</b>Tienda en Lince, Lima</span></li></ul>';
 function totals(){
  const subtotal=subtotalCarrito(),ahorro=ahorroCarrito(),op=paso==='carrito'?null:opcionEnvio(),shipping=op?Number(op.costo):0,total=subtotal+shipping,igv=total-total/1.18;
  const envio=paso==='carrito'?'<span class="muted">Se calcula en el envío</span>':op?(shipping?money(shipping):'<b class="ck-gratis">Gratis</b>'):'<span class="muted">Elige una opción</span>';
  const items=paso==='carrito'?'':`<ul class="ck-mini">${cart.map(p=>`<li>${fotoHtml(p.id,p.modelo,'ck-mini__foto')}<span class="ck-mini__nombre">${esc(p.modelo)}<small>Cant. ${esc(p.cantidad)}</small></span><b>${money(Number(p.precio)*Number(p.cantidad))}</b></li>`).join('')}</ul><a class="ck-editar" href="#/carrito">Editar carrito</a>`;
  const cta=paso==='carrito'?'<a class="btn btn--primary ck-cta" href="#/carrito/envio">Continuar compra</a>':paso==='envio'?'<button type="button" class="btn btn--primary ck-cta" data-ck-ir="pago">Continuar al pago</button>':`<button type="submit" form="checkout" class="btn btn--primary ck-cta" data-ck-pagar>${esc(textoPagar(total))}</button>`;
  const cupon=paso==='pago'?'':`<form class="ck-cupon" data-cupon><label for="ckCupon">¿Tienes un cupón?</label><div><input id="ckCupon" name="cupon" maxlength="20" placeholder="Código" autocomplete="off"><button class="btn btn--ghost" type="submit">Aplicar</button></div>${cuponMsg?`<small role="status">${esc(cuponMsg)}</small>`:''}</form>`;
  $('#ckResumen').innerHTML=`<div class="shop-panel ck-resumen__caja"><h2>Resumen de compra</h2>${items}
   <dl class="ck-montos"><div><dt>Productos (${unidades()})</dt><dd>${money(subtotal+ahorro)}</dd></div>${ahorro?`<div class="ck-montos__ahorro"><dt>Descuento Black Friday</dt><dd>−${money(ahorro)}</dd></div>`:''}<div><dt>Envío${op?`<small>${esc(op.etiqueta)}</small>`:''}</dt><dd>${envio}</dd></div></dl>
   <div class="ck-total"><span>Total</span><strong>${money(total)}</strong></div>
   <p class="ck-igv">Precio final en dólares (USD)</p>
   ${op&&op.desde?`<p class="ck-llega"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h11v9H3zM14 10h4l3 3v3h-7"/><circle cx="7" cy="17.5" r="1.8"/><circle cx="17" cy="17.5" r="1.8"/></svg>${op.clave==='RECOJO'?'Listo para recoger':'Llega'} ${esc(Entrega.rango(op.desde,op.hasta))}</p>`:''}
   ${cta}${cupon}</div>${SELLOS}`;
  document.querySelectorAll('.ck-pie [data-ck-pagar]').forEach(b=>{b.textContent=textoPagar(total);});
  document.querySelectorAll('.js-billetera-monto').forEach(m=>{m.textContent=yapeReal()?PagosYape.pen(PagosYape.soles(total,yape.tipoCambio)):money(total);});
 }
 // COMMAND + MEMENTO: el servidor dice qué se desharía; la página solo muestra el botón.
 const undoBar=(texto,accion,extra='')=>texto||extra?`<div class="shop-undo__bar">${texto?`<span>Último cambio: ${esc(texto)}</span><button class="btn btn--ghost" data-undo="${accion}">Deshacer</button>`:''}${extra}</div>`:'';
 function renderStockUndo(){const b=$('#stockUndo');b.innerHTML=undoBar(undoStock,'stock');b.hidden=!undoStock;}
 function itemHtml(p){
  const max=Math.max(1,Math.min(10,Number(p.stock))),n=Number(p.cantidad),pocos=Number(p.stock)<=5;
  return `<article class="ck-item"><a class="ck-item__foto" href="#/laptop/${encodeURIComponent(p.id)}" aria-label="Ver ${esc(p.modelo)}">${fotoHtml(p.id,p.modelo)}</a>
   <div class="ck-item__info">${enOferta(p)?`<span class="bf-linea">${esc(p.campana||'Black Friday')} −${esc(p.descuento)} %</span>`:''}<h3><a href="#/laptop/${encodeURIComponent(p.id)}">${esc(p.modelo)}</a></h3>
    <p class="ck-item__vende">Vendido y enviado por <b>GameLab</b></p>
    <p class="ck-item__stock${pocos?' is-pocos':''}">${pocos?`¡Solo quedan ${esc(p.stock)}!`:`${esc(p.stock)} disponibles`}</p>
    ${!enOferta(p)&&p.oferta_restantes!==''&&p.oferta_restantes!==undefined&&Number(p.oferta_restantes)<n?`<p class="bf-quedan">Solo quedan ${esc(p.oferta_restantes)} unidades al precio de Black Friday: baja la cantidad para conservar el descuento.</p>`:''}
    <div class="ck-item__acciones"><div class="ck-cant" role="group" aria-label="Cantidad de ${esc(p.modelo)}"><button type="button" data-cant="-1" aria-label="Una unidad menos"${n<=1?' disabled':''}>−</button><input aria-label="Cantidad de ${esc(p.modelo)}" data-quantity="${esc(p.id)}" type="number" min="1" max="${max}" value="${esc(n)}"><button type="button" data-cant="1" aria-label="Una unidad más"${n>=max?' disabled':''}>+</button></div><button class="ck-quitar" data-remove="${esc(p.id)}">Quitar</button></div></div>
   <div class="ck-item__precio"><strong>${money(Number(p.precio)*n)}</strong><small>${precioUnidad(p)} c/u</small>${enOferta(p)?`<span class="bf-ahorro">Ahorras ${money((Number(p.precio_lista)-Number(p.precio))*n)}</span>`:''}</div></article>`;
 }
 function renderCart(){
  const vacio=!cart.length,sec=$('#carrito');
  if(vacio&&paso!=='carrito'){location.hash='#/carrito';return;}
  sec.classList.toggle('is-vacio',vacio);
  sec.querySelector('.ck-pasos').innerHTML=pasosHtml(paso);sec.querySelector('.ck-pasos').hidden=vacio;
  $('#ckLayout').hidden=vacio;
  const titulos={carrito:[vacio?'Tu selección':`Tu selección · ${unidades()} ${unidades()===1?'producto':'productos'}`,'Carrito de compras','#/catalogo','← Seguir comprando'],envio:['Paso 2 de 4','Datos de entrega','#/carrito','← Volver al carrito'],pago:['Paso 3 de 4','Pago','#/carrito/envio','← Volver a envío']}[paso];
  $('#ckEyebrow').textContent=titulos[0];$('#ckTitulo').innerHTML=titulos[1];$('#ckVolver').href=titulos[2];$('#ckVolver').textContent=titulos[3];
  $('#shopCart').hidden=paso!=='carrito';$('#checkout').hidden=admin||paso==='carrito';
  document.querySelectorAll('#checkout .ck-paso').forEach(d=>{d.hidden=d.dataset.paso!==paso;});
  if(!vacio)$('#shopCart').innerHTML=`<section class="shop-panel ck-lista"><header class="ck-lista__cab"><h2>Productos</h2><button class="ck-quitar" data-empty-cart>Vaciar carrito</button></header>${undoBar(undoCart,'carrito')}${cart.map(itemHtml).join('')}</section><p class="ck-aviso-envio"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h11v9H3zM14 10h4l3 3v3h-7"/><circle cx="7" cy="17.5" r="1.8"/><circle cx="17" cy="17.5" r="1.8"/></svg><span><b>Envío a los 25 departamentos.</b> Delivery GameLab en Lima y Callao, Olva Courier a domicilio y Shalom en agencia. Recojo gratis en Lince.</span></p>`;
  entregaForm?.cotizar();totals();
  if(paso==='pago')mostrarMetodo();
  pintarExtra(vacio);
 }

 // ---- Recomendados y vistos recientemente (las fotos son las mismas del catálogo) ----
 let catalogoTienda=null;
 const claveVistos=()=>'gamelab.vistos.'+(usuario||'invitado');
 function vistos(){try{return JSON.parse(localStorage.getItem(claveVistos())||'[]');}catch{return [];}}
 function recordarVisto(){const m=location.hash.match(/^#\/laptop\/(.+)$/);if(!m||admin)return;const id=decodeURIComponent(m[1]);try{localStorage.setItem(claveVistos(),JSON.stringify([id,...vistos().filter(x=>x!==id)].slice(0,12)));}catch{/* sin almacenamiento: no se recuerda */}}
 function recoCard(p,visto){return `<article class="ck-reco__card">${visto?'<span class="ck-reco__visto">Visto hace poco</span>':''}<a class="ck-reco__foto" href="#/laptop/${encodeURIComponent(p.id)}">${fotoHtml(p.id,p.modelo)}</a><span class="eyebrow">${esc(p.marca)}</span><h3><a href="#/laptop/${encodeURIComponent(p.id)}">${esc(p.modelo)}</a></h3><p class="ck-reco__precio">${precioUnidad(p)}</p>${enOferta(p)?`<span class="bf-linea">Black Friday −${esc(p.descuento)} %</span>`:'<span class="ck-reco__envio">Envío a todo el Perú</span>'}<button class="btn btn--ghost" data-ck-add="${esc(p.id)}">Agregar al carrito</button></article>`;}
 async function pintarExtra(vacio){
  const caja=$('#ckExtra');
  if(paso!=='carrito'||admin){caja.innerHTML='';return;}
  const mascota=window.GameLabMascota?.PERSONAJES;let elegida='bit';try{elegida=localStorage.getItem('gamelab.mascota.'+usuario)||'bit';}catch{/* bit */}
  const arte=mascota?`<svg class="ck-vacio__mascota" viewBox="0 0 120 120" aria-hidden="true">${(mascota[elegida]||mascota.bit).svg}</svg>`:'';
  const cabeza=vacio?`<section class="shop-panel ck-vacio"><div class="ck-vacio__arte"><svg class="ck-vacio__carro" viewBox="0 0 200 150" aria-hidden="true"><path d="M14 22h26l20 80h100l18-56H50"/><circle cx="72" cy="124" r="11"/><circle cx="146" cy="124" r="11"/><path class="ck-vacio__brillo" d="M96 66h44M102 82h32"/></svg>${arte}</div>
   <div class="ck-vacio__texto"><p class="eyebrow">Carrito</p><h2>Tu carrito está vacío</h2><p>Explora más de 750 laptops con fotos reales, compáralas lado a lado y agrégalas aquí cuando encuentres la tuya. Te la enviamos a todo el Perú.</p>
   <div class="ck-vacio__acciones"><a class="btn btn--primary" href="#/catalogo">Explorar laptops</a><a class="btn btn--ghost" href="#/comparar">Comparar modelos</a><a class="ck-seguir" href="#/pedidos">Ver mis pedidos →</a></div>${undoBar(undoCart,'carrito')}</div>${SELLOS}</section>`:'';
  caja.innerHTML=cabeza+'<section class="ck-reco" aria-busy="true"><div class="shop-loading"><span class="shop-loading__dot" aria-hidden="true"></span>Buscando laptops para ti…</div></section>';
  try{catalogoTienda??=(await api('catalogo')).items;}catch{caja.querySelector('.ck-reco').remove();return;}
  if(paso!=='carrito'||!caja.querySelector('.ck-reco'))return;
  const enCarrito=new Set(cart.map(p=>p.id)),ok=p=>foto(p.id)&&Number(p.stock)>0&&!enCarrito.has(p.id);
  const vis=vistos().map(id=>catalogoTienda.find(p=>p.id===id)).filter(p=>p&&ok(p));
  const resto=catalogoTienda.filter(p=>ok(p)&&!vis.includes(p)).sort((a,b)=>(Number(b.descuento)||0)-(Number(a.descuento)||0)||Number(b.stock)-Number(a.stock));
  // Una marca por vez para que no salgan seis laptops del mismo fabricante.
  const porMarca={};for(const p of resto)(porMarca[p.marca]??=[]).push(p);const mezcla=[];for(let i=0;mezcla.length<6&&Object.values(porMarca).some(l=>l[i]);i++)for(const l of Object.values(porMarca))if(l[i]&&mezcla.length<6)mezcla.push(l[i]);
  const lista=[...vis,...mezcla].slice(0,6);if(lista.length<4){caja.querySelector('.ck-reco').remove();return;}
  const titulo=vis.length>=4?'Vistos recientemente':vis.length?'Vistos y recomendados para ti':vacio?'Recomendados para ti':'También te puede interesar';
  caja.querySelector('.ck-reco').outerHTML=`<section class="ck-reco"><header class="ck-reco__cab"><h2>${titulo}</h2><a href="#/catalogo">Ver todo el catálogo →</a></header><div class="ck-reco__grid">${lista.map(p=>recoCard(p,vis.includes(p))).join('')}</div></section>`;
 }

 const stateName=s=>s.replaceAll('_',' ').toLowerCase();
 // Solo admin: quién registró el pedido (columna tienda_pedidos.vendedor; vacía = compra web del cliente).
 const vendidoPor=p=>`<p class="shop-vendedor">${p.vendedor?'Vendido por <strong>'+esc(p.vendedor)+'</strong> en mostrador':'Compra en la tienda web'}</p>`;
 // Los pedidos anteriores guardan las claves *_PRUEBA.
 const metodoNombres={TARJETA:'Tarjeta',QR:'Tarjeta (Mercado Pago)',YAPE:'Yape',PLIN:'Plin',TRANSFERENCIA:'Transferencia bancaria',EFECTIVO:'Efectivo',TARJETA_PRUEBA:'Tarjeta',YAPE_PRUEBA:'Yape',TRANSFERENCIA_PRUEBA:'Transferencia bancaria'};
 const pagoNombres={PENDIENTE:'Pendiente',POR_VERIFICAR:'Por verificar',APROBADO:'Aprobado',RECHAZADO:'Rechazado',APROBADO_PRUEBA:'Aprobado (prueba)',CONTRA_ENTREGA:'Se paga al recibir',COBRADO_PRUEBA:'Cobrado al entregar (prueba)',CANCELADO:'Cancelado'};
 const metodoTexto=p=>[metodoNombres[p.metodo]||stateName(p.metodo),p.metodo_detalle].filter(Boolean).join(' · ');
 const numeroDe=p=>p.numero||p.id.slice(0,8).toUpperCase();
 const estadoDe=p=>({PENDIENTE:'Pendiente de pago',POR_VERIFICAR:'Verificando pago',CONFIRMADO:p.pago==='CONTRA_ENTREGA'?'Confirmado':'Pagado',PREPARANDO:'Preparando',ENVIADO:'Enviado',LISTO_RECOJO:'Listo para recoger',ENTREGADO:p.entrega==='RECOJO'?'Recogido':'Entregado',CANCELADO:'Cancelado'})[p.estado]||stateName(p.estado);
 async function renderOrders(version=routeVersion){const d=await api('pedidos');if(version!==routeVersion)return;$('#shopOrders').innerHTML=d.items.length?d.items.map(p=>`<article class="shop-row"><div><span class="shop-badge">${esc(estadoDe(p))}</span><h2>Pedido ${esc(numeroDe(p))}</h2><p>${esc(p.creado)}${admin?' · '+esc(p.nombre)+(p.dni?' · DNI '+esc(p.dni):''):''}</p>${admin?vendidoPor(p):''}<p>${money(p.total)} · ${esc(metodoNombres[p.metodo]||stateName(p.metodo))} · ${esc(pagoNombres[p.pago]||stateName(p.pago))}</p><p class="pedido-envio">${esc(Seguimiento.resumen(p))}${p.seguimiento?' · guía '+esc(p.seguimiento):''}</p></div><a class="btn btn--ghost" href="#/pedido/${encodeURIComponent(p.id)}">${p.estado==='PENDIENTE'&&!admin?'Completar pago':p.estado==='POR_VERIFICAR'&&!admin?'Ver estado del pago':'Ver seguimiento'}</a></article>`).join(''):'<div class="shop-empty"><span class="shop-empty__icon" aria-hidden="true">◇</span><h2>Tu próxima laptop empieza aquí.</h2><p>Tus pedidos y el seguimiento de cada entrega aparecerán en este espacio.</p><a class="btn btn--primary" href="'+(admin?'#/inventario':'#/catalogo')+'">'+(admin?'Ver inventario':'Explorar laptops')+'</a></div>';}

 // =========================================================
 //  Detalle del pedido: pago pendiente, confirmación o seguimiento
 // =========================================================
 const comprobanteUrl=p=>'/api/tienda/comprobante?id='+encodeURIComponent(p.id);
 const unidadesDe=lineas=>lineas.reduce((a,l)=>a+Number(l.cantidad),0);
 const lineasHtml=(lineas,p)=>`<ul class="ck-lineas">${lineas.map(l=>`<li>${fotoHtml(l.id,l.modelo,'ck-lineas__foto')}<span class="ck-lineas__nombre">${esc(l.modelo)}${enOferta(l)?` <span class="bf-linea">${esc(p.campana||'Black Friday')} −${esc(l.descuento)} %</span>`:''}<small>${esc(l.cantidad)} × ${precioUnidad(l)}</small></span><b>${money(Number(l.precio)*Number(l.cantidad))}</b></li>`).join('')}</ul>`;
 const totalesHtml=p=>`<dl class="ck-montos">${Number(p.ahorro)>0?`<div class="ck-montos__ahorro"><dt>Ahorro ${esc(p.campana)}</dt><dd>−${money(p.ahorro)}</dd></div>`:''}<div><dt>Subtotal</dt><dd>${money(p.subtotal)}</dd></div><div><dt>Envío<small>${esc(Entrega.envioTexto(p))}</small></dt><dd>${Number(p.envio)?money(p.envio):'<b class="ck-gratis">Gratis</b>'}</dd></div></dl><div class="ck-total"><span>Total</span><strong>${money(p.total)}</strong></div><p class="ck-igv">Precio final en dólares (USD)${['APROBADO_PRUEBA','PENDIENTE'].includes(p.pago)&&p.metodo!=='YAPE'&&p.metodo!=='PLIN'?' · Pago de prueba':''}</p>`;
 const resumenPedido=(p,lineas,extra='')=>`<div class="shop-panel ck-resumen__caja"><h2>Tu pedido <span class="ck-mono">${esc(numeroDe(p))}</span></h2>${lineasHtml(lineas,p)}${totalesHtml(p)}${extra}</div>`;
 const llegada=p=>p.estado==='ENTREGADO'?(p.entrega==='RECOJO'?'Recogido':'Entregado'):p.entrega_desde?Entrega.rango(p.entrega_desde,p.entrega_hasta):'';
 const entregaTexto=p=>p.entrega==='RECOJO'?'Av. Arequipa 2450, Lince, Lima<span class="solo-prueba"> (dirección de prueba)</span> · lun. a sáb. de 10:00 a 20:00. Trae tu DNI.':esc(p.direccion)+'<br>'+esc(p.ciudad);

 function pagoAcciones(p,d){const esQr=p.metodo==='QR';return `<form id="payOrder" data-id="${esc(p.id)}"${d.acciones.contraEntrega?' data-contra-entrega="1"':''}>${d.acciones.pagar&&!admin&&d.acciones.contraEntrega?'<input type="hidden" name="resultado" value="aprobar"><p class="muted">Confirma el pedido para que lo preparemos. Pagarás en efectivo al recibirlo.</p>':''}${d.acciones.pagar&&!admin&&esQr?`<div id="qrPago" class="qr-pago" data-id="${esc(p.id)}" data-total="${esc(p.total)}" aria-live="polite"><p class="muted">Preparando el código QR…</p></div>`:''}${d.acciones.pagar&&!admin&&!d.acciones.contraEntrega&&!esQr?`<p class="muted">Método elegido: <b>${esc(metodoTexto(p))}</b>.</p><label>Resultado de la simulación<select name="resultado"><option value="aprobar">Pago aprobado</option><option value="rechazar">Pago rechazado</option></select></label>`:''}<div class="shop-actions">${d.acciones.pagar&&!admin&&!esQr?`<button class="btn btn--primary" type="submit" name="accion" value="pagar">${d.acciones.contraEntrega?'Confirmar pedido':'Reintentar pago'}</button>`:''}${d.acciones.cancelar?'<button class="btn btn--ghost" type="submit" name="accion" value="cancelar" formnovalidate>Cancelar pedido</button>':''}</div></form>`;}

 function pintarPagoPendiente(p,d){
  const rechazado=d.eventos.some(e=>/rechaz/i.test(e.mensaje))&&!(d.yapeReal&&esBilletera(p.metodo));
  $('#orderDetail').innerHTML=`<nav class="ck-pasos" aria-label="Pasos de la compra">${pasosHtml('pago')}</nav>
  <div class="ck-cabecera"><div><p class="eyebrow">Paso 3 de 4 · Pedido ${esc(numeroDe(p))}</p><h1>Completa tu pago</h1></div><a class="ck-seguir" href="#/pedidos">← Mis pedidos</a></div>
  <div class="ck-layout"><div class="ck-main">${rechazado&&p.metodo!=='QR'?'<div class="ck-alerta" role="alert"><b>El pago fue rechazado.</b> No se cobró nada. Puedes reintentarlo o cancelar el pedido y elegir otro método.</div>':''}
   ${d.yapeReal&&esBilletera(p.metodo)?yapeReintento(p,d):`<section class="shop-panel ck-bloque"><header class="ck-bloque__cab"><span class="ck-num ck-num--candado" aria-hidden="true"><svg viewBox="0 0 24 24"><rect x="5" y="10" width="14" height="10" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></svg></span><div><h2>${p.metodo==='QR'?'Termina tu pago con tarjeta':esc(metodoNombres[p.metodo]||stateName(p.metodo))}</h2><p class="muted">Reservamos tus unidades mientras el pedido esté pendiente de pago.</p></div></header>${pagoAcciones(p,d)}</section>`}
  </div><aside class="ck-resumen">${resumenPedido(p,d.lineas)}${SELLOS}</aside></div>`;
  if(p.metodo==='QR'&&d.acciones.pagar)generarQr(p.id,routeVersion,p.total);
 }


 // =========================================================
 //  Yape y Plin reales: el dinero llega al Yape de GameLab y el personal lo verifica (js/pagos-yape.js)
 // =========================================================
 const segmentoApp=(nombre,elegida)=>`<div class="ck-segmento ck-segmento--billetera" role="radiogroup" aria-label="App con la que pagas"><label><input type="radio" name="${nombre}" value="YAPE"${elegida!=='PLIN'?' checked':''}><span>Yape</span></label><label><input type="radio" name="${nombre}" value="PLIN"${elegida==='PLIN'?' checked':''}><span>Plin</span></label></div>`;
 function yapeCaja(totalUsd){return `<div class="ck-yape"><div class="ck-yape__qr"><img src="${esc(PagosYape.qrUrl(yape))}" alt="QR de Yape de ${esc(yape.titular)}"><span class="ck-yape__sello">Pago real</span></div>
  <div class="ck-yape__datos"><p class="ck-yape__monto"><small>Paga exactamente</small><b class="js-billetera-monto">${totalUsd!=null?esc(PagosYape.pen(PagosYape.soles(totalUsd,yape.tipoCambio))):''}</b></p>
   <p class="ck-yape__a">a <b>${esc(yape.titular)}</b>${yape.numero?` · <span class="ck-mono">${esc(yape.numero.replace(/(\d{3})(\d{3})(\d{3})/,'$1 $2 $3'))}</span> <button type="button" class="ck-copiar" data-copiar="${esc(yape.numero)}">Copiar número</button>`:''}</p>
   <ol class="ck-instrucciones"><li>Abre <b>Yape</b> o <b>Plin</b> y escanea el QR${yape.numero?' (o paga al número)':''}.</li><li>Paga el monto exacto en soles.</li><li>Copia el <b>número de operación</b> de tu comprobante y escríbelo abajo.</li></ol></div></div>`;}
 const camposYape=(conCaptura=true)=>`<label>Número de operación<input name="billeteraOperacion" inputmode="numeric" required pattern="[0-9]{6,12}" maxlength="12" autocomplete="off" placeholder="Aparece en tu comprobante de Yape o Plin"></label>${conCaptura?'<label class="ck-archivo">Captura del pago <small>(opcional, ayuda a confirmarlo más rápido)</small><input id="yapeCaptura" type="file" accept="image/png,image/jpeg,image/webp"></label>':''}`;
 // Producción: la tarjeta solo se ofrece con Mercado Pago real (sin él, el QR lo aprobaría el propio cliente).
 const tarjetaReal=()=>!!yape&&(yape.simulados||yape.tarjeta==='PRODUCCION');
 function pintarTarjeta(){
  const radio=checkout.querySelector('[name=metodoElegido][value=QR]');if(!radio||tarjetaReal())return;
  radio.disabled=true;radio.checked=false;radio.closest('.ck-metodo')?.classList.add('is-apagado');
  const aviso=$('#mpAviso');if(aviso){aviso.hidden=false;aviso.textContent=yapeReal()?'El pago con tarjeta aún no está disponible. Por ahora paga con Yape o Plin.':'Por ahora no hay pagos en línea disponibles. Escríbenos por Soporte para coordinar tu compra.';}
  const yapeRadio=checkout.querySelector('[name=metodoElegido][value=YAPE]');
  if(yapeReal()&&yapeRadio){yapeRadio.checked=true;checkout.elements.metodo.value=checkout.elements.billetera?.value||'YAPE';}
 }
 function pintarBilleteraReal(){
  const panel=$('#panel-BILLETERA');if(!panel)return;
  pintarTarjeta();
  if(!yapeReal()){panel.innerHTML='<p class="muted">Yape no está disponible por ahora. Puedes pagar con tarjeta.</p>';$('#metodoYape')?.classList.add('is-apagado');return;}
  panel.innerHTML=`${segmentoApp('billetera',checkout.elements.metodo.value)}${yapeCaja()}<fieldset class="pago-campos ck-campos" data-metodo="YAPE PLIN" hidden disabled><legend class="sr-only">Datos del pago</legend>${camposYape()}</fieldset>`;
  checkout.elements.billeteraOperacion.addEventListener('input',e=>{e.target.value=e.target.value.replace(/[^0-9]/g,'');});
  // Tarjeta: si Mercado Pago aún no tiene credenciales, se avisa que es un cobro de prueba.
  const aviso=$('#mpAviso');if(aviso&&tarjetaReal()){aviso.hidden=yape.tarjeta==='PRODUCCION';aviso.textContent=yape.tarjeta==='PRUEBA'?'Mercado Pago está en modo de prueba: usa una tarjeta de prueba, no se cobra dinero real.':'Mercado Pago aún no está conectado: el pago con tarjeta es una simulación.';}
  mostrarMetodo();totals();
 }
 async function subirCaptura(id,input){
  const archivo=input instanceof File?input:input?.files?.[0];if(!archivo)return true;
  try{const imagen=await PagosYape.comprimir(archivo);const r=await fetch('/api/yape/captura',{method:'POST',body:new URLSearchParams({id,imagen})});const d=await r.json().catch(()=>({}));if(!r.ok)throw Error(d.error||'No se pudo subir la captura');return true;}
  catch(e){status('Tu pago quedó registrado, pero la captura no se subió: '+e.message);return false;}
 }
 function yapeReintento(p,d){
  const ultimo=d.yape[0];
  return `${ultimo?.estado==='RECHAZADO'?`<div class="ck-alerta" role="alert"><b>No pudimos verificar tu pago.</b> Motivo: ${esc(ultimo.motivo)}. Revisa el número de operación (o paga si aún no lo hiciste) y envíalo otra vez.</div>`:''}
  <section class="shop-panel ck-bloque"><header class="ck-bloque__cab"><span class="ck-num ck-num--candado" aria-hidden="true"><svg viewBox="0 0 24 24"><rect x="5" y="10" width="14" height="10" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></svg></span><div><h2>Paga con Yape o Plin</h2><p class="muted">Tus unidades siguen reservadas mientras completas el pago.</p></div></header>
   <form id="yapeReintento" data-id="${esc(p.id)}" data-total="${esc(p.total)}">${segmentoApp('app',p.metodo)}${yapeCaja(p.total)}${camposYape()}
   <div class="ck-pie"><button class="btn btn--ghost" type="button" data-cancelar-pedido="${esc(p.id)}">Cancelar pedido</button><button class="btn btn--primary" type="submit">Enviar número de operación</button></div></form></section>`;
 }
 let verificaTimer=null;
 function pintarVerificando(p,d){
  const ultimo=d.yape[0]||{},app=ultimo.app==='PLIN'?'Plin':'Yape',monto=yapeReal()?PagosYape.pen(PagosYape.soles(p.total,yape.tipoCambio)):money(p.total);
  $('#orderDetail').innerHTML=`<nav class="ck-pasos" aria-label="Pasos de la compra">${pasosHtml('pago')}</nav>
  <div class="ck-cabecera"><div><p class="eyebrow">Pedido ${esc(numeroDe(p))}</p><h1>Estamos verificando tu pago</h1></div><a class="ck-seguir" href="#/pedidos">← Mis pedidos</a></div>
  <div class="ck-layout"><div class="ck-main">
   <section class="shop-panel ck-verificando"><div class="ck-verificando__icono" aria-hidden="true"><svg viewBox="0 0 48 48"><circle cx="24" cy="24" r="21"/><path d="M24 12v13l8 5"/></svg></div>
    <div><p class="eyebrow">Pago enviado</p><h2>Recibimos tu operación de ${esc(app)}</h2><p class="muted">GameLab revisa el pago en su app y confirma tu pedido. Suele tardar unos minutos en horario de tienda (lun. a sáb. de 10:00 a 20:00). Esta página se actualiza sola.</p>
    <dl class="ck-gracias__datos"><div><dt>App</dt><dd>${esc(app)}</dd></div><div><dt>Operación</dt><dd class="ck-mono">${esc(ultimo.operacion||'—')}</dd></div><div><dt>Monto</dt><dd>${esc(monto)}</dd></div><div><dt>Enviado</dt><dd>${esc(Seguimiento.momento(ultimo.creado))}</dd></div></dl>
    ${ultimo.captura==='1'?'<p class="ck-yape__ok">✓ Adjuntaste la captura del pago.</p>':`<form id="yapeCapturaTarde" data-id="${esc(p.id)}" class="ck-archivo-tarde"><label class="ck-archivo">¿Tienes la captura del pago? Súbela para confirmarlo más rápido<input id="yapeCapturaInput" type="file" accept="image/png,image/jpeg,image/webp"></label><button class="btn btn--ghost" type="submit">Subir captura</button></form>`}
    <p class="qr-pago__estado"><span class="shop-loading__dot" aria-hidden="true"></span>Esperando la confirmación…</p></div></section>
   <section class="shop-panel ck-siguiente"><h2>Así va tu pedido</h2>${Seguimiento.linea(p,d.eventos)}</section>
  </div><aside class="ck-resumen">${resumenPedido(p,d.lineas)}${SELLOS}</aside></div>`;
  esperarVerificacion(p.id,routeVersion);
 }
 function esperarVerificacion(id,version){
  clearTimeout(verificaTimer);
  verificaTimer=setTimeout(async()=>{
   if(version!==routeVersion)return;
   let d;try{d=await api('pedido?id='+encodeURIComponent(id));}catch{esperarVerificacion(id,version);return;}
   if(version!==routeVersion)return;
   if(d.pedido.estado==='POR_VERIFICAR'){esperarVerificacion(id,version);return;}
   if(d.pedido.estado==='CONFIRMADO'){location.hash='/pedido/'+encodeURIComponent(id)+'/listo';status('¡Pago confirmado! Tu pedido ya está en preparación.');return;}
   await route();if(d.pedido.estado==='PENDIENTE')status('No pudimos verificar tu pago. Revisa el motivo y vuelve a enviarlo.');
  },12000);
 }
 function pintarConfirmacion(p,d){
  const nombre=String(p.nombre||'').trim().split(/\s+/)[0],recojo=p.entrega==='RECOJO',contra=d.acciones.contraEntrega;
  $('#orderDetail').innerHTML=`<nav class="ck-pasos" aria-label="Pasos de la compra">${pasosHtml('listo')}</nav>
  <div class="ck-layout"><div class="ck-main">
   <section class="shop-panel ck-gracias"><div class="ck-gracias__check" aria-hidden="true"><svg viewBox="0 0 52 52"><circle cx="26" cy="26" r="24"/><path d="m15 27 7 7 15-16"/></svg></div>
    <div class="ck-gracias__texto"><p class="eyebrow">${p.estado==='CANCELADO'?'Pedido cancelado':contra?'Pedido confirmado':'Pago aprobado'}</p><h1>¡Gracias por tu compra${nombre?', '+esc(nombre):''}!</h1><p>Tu pedido <b class="ck-mono">${esc(numeroDe(p))}</b> ${contra?'está confirmado y pagarás en efectivo al '+(recojo?'recogerlo':'recibirlo'):'está pagado'}. Ya lo estamos preparando y puedes seguir cada paso desde <a href="#/pedidos">Mis pedidos</a>.</p>
    <dl class="ck-gracias__datos"><div><dt>Número de pedido</dt><dd class="ck-mono">${esc(numeroDe(p))}</dd></div><div><dt>Fecha</dt><dd>${esc(Seguimiento.momento(p.creado))}</dd></div><div><dt>${contra?'Por pagar':'Total pagado'}</dt><dd>${money(p.total)}</dd></div><div><dt>Método</dt><dd>${esc(metodoNombres[p.metodo]||stateName(p.metodo))}</dd></div></dl>
    <div class="shop-actions"><a class="btn btn--primary" href="#/pedido/${encodeURIComponent(p.id)}">Ver seguimiento</a><a class="btn btn--ghost" href="${esc(comprobanteUrl(p))}" target="_blank" rel="noopener">Ver comprobante</a><a class="ck-seguir" href="#/catalogo">Seguir comprando →</a></div></div></section>
   <div class="ck-confirma-grid"><section class="shop-panel ck-tarjeta-info"><span class="eyebrow">${recojo?'Recojo en tienda':'Entrega estimada'}</span><p class="ck-fecha-grande">${esc(llegada(p)||'Por confirmar')}</p><p><b>${esc(Entrega.envioTexto(p))}</b><br>${entregaTexto(p)}</p><p class="muted">Recibe: ${esc(p.nombre)} · ${esc(p.telefono)}</p></section>
    <section class="shop-panel ck-tarjeta-info"><span class="eyebrow">Pago y comprobante</span><p><b>${esc(metodoTexto(p))}</b><br><span class="muted">Estado: ${esc(pagoNombres[p.pago]||stateName(p.pago))}</span></p>${Seguimiento.comprobante(p,comprobanteUrl(p))}</section></div>
   <section class="shop-panel ck-siguiente"><h2>Próximos pasos</h2>${Seguimiento.linea(p,d.eventos)}</section>
  </div><aside class="ck-resumen">${resumenPedido(p,d.lineas)}</aside></div>`;
 }

 // Ruta tipo mapa: almacén → centro del courier → destino; el camión avanza con el estado.
 const AVANCE={PENDIENTE:0,CONFIRMADO:.04,PREPARANDO:.12,ENVIADO:.62,LISTO_RECOJO:1,ENTREGADO:1,CANCELADO:0};
 const corta=(s,n=24)=>{s=String(s||'');return s.length>n?s.slice(0,n-1)+'…':s;};
 function rutaHtml(p){
  const recojo=p.entrega==='RECOJO',f=AVANCE[p.estado]??0,cancelado=p.estado==='CANCELADO';
  const hub={LIMA:['Reparto GameLab','Lima Metropolitana'],OLVA:['Olva Courier','Centro de distribución'],SHALOM:['Shalom','Terminal de carga']}[p.envio_tipo]||['En ruta',''];
  const destino=recojo?['Tienda GameLab','Av. Arequipa 2450, Lince']:[p.distrito||'Tu dirección',[p.provincia,p.departamento].filter((v,i,a)=>v&&a.indexOf(v)===i).join(', ')];
  const camino=recojo?'M110 120 C 360 120, 560 70, 890 92':'M110 120 C 260 120, 330 58, 500 58 S 760 112, 890 112';
  const punto=(x,y,t,s,clase,ancla='middle')=>`<g class="sg-ruta__punto ${clase}"><circle cx="${x}" cy="${y}" r="9"/><circle cx="${x}" cy="${y}" r="3.5" class="sg-ruta__centro"/><text x="${x}" y="${y+28}" text-anchor="${ancla}" class="sg-ruta__t">${esc(corta(t))}</text>${s?`<text x="${x}" y="${y+43}" text-anchor="${ancla}" class="sg-ruta__s">${esc(corta(s,30))}</text>`:''}</g>`;
  return `<div class="sg-ruta${cancelado?' is-cancelada':''}"><svg viewBox="0 0 1000 175" role="img" aria-label="Ruta del pedido: ${esc(recojo?'almacén a tienda':'almacén, '+hub[0]+' y destino')}">
   <defs><pattern id="sgCuadros" width="24" height="24" patternUnits="userSpaceOnUse"><path d="M24 0H0v24" class="sg-ruta__grilla"/></pattern></defs>
   <rect width="1000" height="175" rx="14" fill="url(#sgCuadros)" class="sg-ruta__fondo"/>
   <path d="M-10 30 Q 200 10 360 40 T 700 22 T 1010 46" class="sg-ruta__calle"/><path d="M-10 160 Q 260 140 500 162 T 1010 146" class="sg-ruta__calle"/><path d="M310 -10 Q 340 80 290 190" class="sg-ruta__rio"/><path d="M720 -10 Q 680 90 750 190" class="sg-ruta__calle"/>
   <path d="${camino}" pathLength="100" class="sg-ruta__camino"/><path d="${camino}" pathLength="100" class="sg-ruta__hecho" stroke-dasharray="${(f*100).toFixed(1)} 100" data-avance="${f}"/>
   ${punto(110,120,'Almacén GameLab','Lince, Lima',f>0?'is-hecho':'')}${recojo?'':punto(500,58,hub[0],hub[1],f>=.5?'is-hecho':'')}${punto(890,recojo?92:112,destino[0],destino[1],f>=1?'is-hecho':'is-destino')}
   <g class="sg-ruta__camion" transform="translate(110 120)"><circle r="17"/><path d="M-9 -5h10v9h-10zM1 -2h4l3 3v3h-7" /><circle cx="-5" cy="5.5" r="2"/><circle cx="4.5" cy="5.5" r="2"/></g>
  </svg></div>`;
 }
 function ubicarCamion(){const h=document.querySelector('.sg-ruta__hecho'),c=document.querySelector('.sg-ruta__camion');if(!h||!c)return;try{const pt=h.getPointAtLength(h.getTotalLength()*Number(h.dataset.avance));c.setAttribute('transform',`translate(${pt.x.toFixed(1)} ${pt.y.toFixed(1)})`);}catch{/* sin geometría: el camión queda en el almacén */}}
 // Historial vertical: lo más reciente arriba; los mensajes "Estado: X" se leen mejor sin el código.
 const ESTADOS_TEXTO={CONFIRMADO:'Pedido confirmado',PREPARANDO:'Estamos preparando tu pedido',ENVIADO:'Tu pedido salió del almacén',LISTO_RECOJO:'Listo para recoger en tienda',ENTREGADO:'Pedido entregado',CANCELADO:'Pedido cancelado'};
 const mensajeBonito=m=>String(m).replace(/^Estado: ([A-Z_]+)\.?/,(x,e)=>(ESTADOS_TEXTO[e]||stateName(e))+'.');
 function historialHtml(p,eventos){
  const futuro=p.entrega_hasta&&!['ENTREGADO','CANCELADO'].includes(p.estado)?`<li class="is-futuro"><small>Estimado</small><b>${p.entrega==='RECOJO'?'Listo para recoger':'Llega'} ${esc(Entrega.rango(p.entrega_desde,p.entrega_hasta))}</b></li>`:'';
  return `<ol class="sg-historial">${futuro}${[...eventos].reverse().map((e,i)=>`<li class="${i===0?'is-ultimo':''}"><small>${esc(Seguimiento.momento(e.creado))}</small><span>${esc(mensajeBonito(e.mensaje))}</span></li>`).join('')}</ol>`;
 }
 function pintarSeguimiento(p,d){
  const next=d.acciones.siguiente,recojo=p.entrega==='RECOJO',cancelado=p.estado==='CANCELADO',entregado=p.estado==='ENTREGADO';
  const frase=cancelado?'Este pedido fue cancelado y las unidades volvieron al stock.':entregado?'¡Tu pedido llegó! Esperamos que disfrutes tu laptop.':({PENDIENTE:'Esperamos la confirmación de tu pago.',CONFIRMADO:'Recibimos tu pedido y pronto empezamos a prepararlo.',PREPARANDO:'Estamos revisando y empacando tu laptop.',ENVIADO:`Tu pedido va en camino con ${p.transportista||Entrega.envioTexto(p)}.`,LISTO_RECOJO:'Tu pedido te espera en la tienda. Trae tu DNI.'})[p.estado]||'';
  const guia=p.seguimiento?`<div class="sg-guia__codigo"><small>Código de seguimiento</small><b class="ck-mono">${esc(p.seguimiento)}</b><button type="button" class="ck-copiar" data-copiar="${esc(p.seguimiento)}">Copiar</button></div>`:`<div class="sg-guia__codigo"><small>Código de seguimiento</small><span class="muted">${recojo?'No aplica: recoges en tienda':cancelado?'—':'Se asigna al despachar'}</span></div>`;
  const courier=p.transportista||Entrega.envioTexto(p),siglas=courier.replace(/[^A-Za-zÁÉÍÓÚÑ ]/g,'').split(/\s+/).filter(Boolean).slice(0,2).map(w=>w[0]).join('').toUpperCase();
  $('#orderDetail').innerHTML=`<div class="sg-cabecera"><div><a class="ck-seguir sg-volver" href="#/pedidos">← ${admin?'Gestión de pedidos':'Mis pedidos'}</a><p class="eyebrow">Seguimiento del pedido</p><h1>Pedido <span class="ck-mono">${esc(numeroDe(p))}</span></h1><p class="muted">Realizado el ${esc(Seguimiento.momento(p.creado))} · ${unidadesDe(d.lineas)} ${unidadesDe(d.lineas)===1?'producto':'productos'} · ${money(p.total)}</p>${admin?vendidoPor(p):''}</div>
   <div class="sg-cabecera__acciones no-print"><span class="sg-estado sg-estado--${esc(p.estado.toLowerCase())}">${esc(estadoDe(p))}</span><a class="btn btn--ghost" href="${esc(comprobanteUrl(p))}" target="_blank" rel="noopener">${p.comprobante_numero?'Comprobante':'Nota de pedido'}</a><button class="btn btn--ghost" type="button" data-print>Imprimir</button></div></div>
  <div class="sg-layout"><div class="sg-main">
   <section class="shop-panel sg-hero"><div class="sg-hero__top"><div class="sg-hero__fecha"><small>${cancelado?'Estado':entregado?(recojo?'Recogido':'Entregado'):recojo?'Listo para recoger':'Llega'}</small><strong>${esc(cancelado?'Cancelado':entregado?Seguimiento.momento(d.eventos.find(e=>/ENTREGADO/.test(e.mensaje))?.creado||'')||'Entregado':llegada(p)||'Por confirmar')}</strong><p>${esc(frase)}</p></div>
    <div class="sg-guia"><span class="sg-guia__logo" aria-hidden="true">${esc(siglas||'GL')}</span><div><small>${recojo?'Entrega':'Transportista'}</small><b>${esc(courier)}</b></div>${guia}</div></div>
    ${rutaHtml(p)}<div class="sg-linea">${Seguimiento.linea(p,d.eventos)}</div></section>
   <section class="shop-panel sg-productos"><h2>Productos (${unidadesDe(d.lineas)})</h2>${lineasHtml(d.lineas,p)}<div class="sg-productos__pie"><div class="sg-dato"><span class="eyebrow">Pago</span><p><b>${esc(metodoTexto(p))}</b><br><span class="muted">Estado del pago: ${esc(pagoNombres[p.pago]||stateName(p.pago))}</span></p>${Seguimiento.comprobante(p,comprobanteUrl(p))}</div><div class="sg-productos__totales">${totalesHtml(p)}</div></div></section>
  </div><aside class="sg-lado">
   <section class="shop-panel"><h2>Historial</h2>${historialHtml(p,d.eventos)}${d.acciones.pagar||d.acciones.cancelar?`<div class="sg-acciones no-print"><h3>Pago y cancelación</h3>${pagoAcciones(p,d)}</div>`:''}${admin&&next?`<form id="advanceOrder" class="sg-acciones no-print" data-id="${esc(p.id)}"><input name="estado" type="hidden" value="${esc(next)}">${next==='ENVIADO'?`<label>Transportista<input name="transportista" minlength="2" maxlength="80" required value="${esc(d.acciones.transportista)}"></label><label>Número de guía<input name="seguimiento" minlength="3" maxlength="100" required value="${esc(d.acciones.guia)}"></label><p class="muted">Guía sugerida de prueba; reemplázala por la que entrega el courier.</p>`:''}<button class="btn btn--primary" type="submit">Marcar como ${esc(stateName(next))}</button></form>`:''}</section>
   ${d.yape.length?`<section class="shop-panel sg-dato"><span class="eyebrow">Pagos con Yape o Plin</span><ul class="sg-yape">${d.yape.map(y=>`<li><b>${y.app==='PLIN'?'Plin':'Yape'} · operación <span class="ck-mono">${esc(y.operacion)}</span></b><span class="sg-yape__estado sg-yape__estado--${esc(y.estado.toLowerCase())}">${esc({POR_VERIFICAR:'Por verificar',APROBADO:'Aprobado',RECHAZADO:'Rechazado'}[y.estado]||y.estado)}</span>${y.motivo?`<small>${esc(y.motivo)}</small>`:''}${y.captura==='1'?`<a href="/api/yape/captura?id=${encodeURIComponent(y.pago_id)}" target="_blank" rel="noopener">Ver captura</a>`:''}</li>`).join('')}</ul>${admin&&p.estado==='POR_VERIFICAR'?'<a class="btn btn--primary" href="#/cobros">Verificar en Cobros Yape</a>':''}</section>`:''}
   <section class="shop-panel sg-dato"><span class="eyebrow">${recojo?'Recojo en tienda':'Dirección de entrega'}</span><p>${entregaTexto(p)}</p><p class="muted">Recibe: ${esc(p.nombre)} · ${esc(p.telefono)}</p></section>
  </aside></div>`;
  ubicarCamion();
  if(p.metodo==='QR'&&d.acciones.pagar&&!admin)generarQr(p.id,routeVersion,p.total);
 }
 async function renderDetail(id,version,vista){const d=await api('pedido?id='+encodeURIComponent(id));if(d.yapeReal&&!yapeReal()&&!admin)yape=await PagosYape.config(true).catch(()=>yape);if(version!==routeVersion)return;const p=d.pedido;
  if(!admin&&p.estado==='POR_VERIFICAR')pintarVerificando(p,d);
  else if(!admin&&p.estado==='PENDIENTE'&&d.acciones.pagar)pintarPagoPendiente(p,d);
  else if(!admin&&vista==='listo')pintarConfirmacion(p,d);
  else pintarSeguimiento(p,d);
 }
 // ADAPTER: el servidor elige la pasarela (Mercado Pago o QR local); aquí solo se dibuja el enlace y se espera el resultado.
 let qrTimer=null,qrReloj=null;
 function dibujarQr(texto){const q=qrcode(0,'M');q.addData(texto);q.make();return q.createSvgTag({cellSize:5,margin:2,scalable:true,alt:'Código QR de pago'});}
 const soles=n=>new Intl.NumberFormat('es-PE',{style:'currency',currency:'PEN'}).format(Number(n));
 const mmss=ms=>{const s=Math.max(0,Math.ceil(ms/1000));return Math.floor(s/60)+':'+String(s%60).padStart(2,'0');};
 // Cuenta regresiva visual: al vencer se tapa el código y se ofrece otro (el servidor sigue esperando el pago).
 function relojQr(caja,minutos,alVencer){clearInterval(qrReloj);const fin=Date.now()+minutos*60e3,txt=caja.querySelector('[data-reloj]');const tic=()=>{if(!document.body.contains(caja)){clearInterval(qrReloj);return;}const resta=fin-Date.now();if(txt)txt.textContent=resta>0?'Vence en '+mmss(resta):'QR vencido';caja.classList.toggle('is-urgente',resta>0&&resta<60e3);if(resta<=0){clearInterval(qrReloj);alVencer();}};tic();qrReloj=setInterval(tic,1000);}
 async function generarQr(id,version,totalUsd){
  clearTimeout(qrTimer);const caja=$('#qrPago');if(!caja)return;
  try{
   const d=await api('pago-qr',{id});if(version!==routeVersion)return;
   caja.innerHTML=d.pasarela?`<div class="ck-mp"><div class="ck-mp__cab"><span class="ck-mp__logo" aria-hidden="true">MP</span><div><span class="eyebrow">${esc(d.proveedor)}</span><p class="qr-pago__monto">${esc(soles(d.monto))}</p><p class="muted">${esc(money(totalUsd||0))} al tipo de cambio de ${esc(d.tipoCambio)}.</p></div></div>
     <a class="btn btn--primary ck-mp__ir" href="${esc(d.enlace)}">Pagar con tarjeta en Mercado Pago</a>
     <p class="muted ck-mp__nota">Se abre la página segura de Mercado Pago. Al terminar vuelves aquí y tu pedido se confirma solo.</p>
     <details class="ck-mp__qr"><summary>¿Prefieres pagar desde tu celular? Escanea este código</summary><div class="qr-pago__lado"><div class="qr-pago__codigo">${dibujarQr(d.enlace)}<div class="qr-pago__vencido"><b>Enlace vencido</b><button class="btn btn--primary" type="button" data-qr-nuevo>Generar otro</button></div></div><p class="ck-cuenta-regresiva" data-reloj></p></div></details>
     <p class="qr-pago__estado"><span class="shop-loading__dot" aria-hidden="true"></span>Esperando la confirmación de Mercado Pago…</p></div>`
    :`<div class="qr-pago__lado"><div class="qr-pago__codigo">${dibujarQr(d.enlace)}<div class="qr-pago__vencido"><b>QR vencido</b><button class="btn btn--primary" type="button" data-qr-nuevo>Generar otro QR</button></div></div><p class="ck-cuenta-regresiva" data-reloj></p></div><div class="qr-pago__info"><span class="eyebrow">Pago de prueba</span><p class="qr-pago__monto">${esc(soles(d.monto))}</p><p class="muted">Mercado Pago aún no está conectado: este cobro es una simulación y no mueve dinero.</p><ol class="qr-pago__pasos"><li>Abre el enlace o escanea el código con tu celular (misma red Wi-Fi).</li><li>Aprueba o rechaza el pago de prueba en esa página.</li><li>Esta pantalla se actualiza sola cuando llega el resultado.</li></ol><p class="shop-actions"><a class="btn btn--ghost" href="${esc(d.enlace)}" target="_blank" rel="noopener">Abrir enlace de pago</a></p><p class="qr-pago__estado"><span class="shop-loading__dot" aria-hidden="true"></span>Esperando el pago…</p></div>`;
   caja.classList.toggle('qr-pago--mp',!!d.pasarela);caja.classList.remove('is-vencido');relojQr(caja,30,()=>caja.classList.add('is-vencido'));
   esperarPago(id,version);
  }catch(e){if(version===routeVersion)caja.innerHTML=`<p>${esc(e.message)}</p><button class="btn btn--ghost" type="button" data-qr-nuevo>Reintentar</button>`;}
 }
 function esperarPago(id,version){
  qrTimer=setTimeout(async()=>{
   if(version!==routeVersion||!$('#qrPago'))return;
   let d;try{d=await api('pago-qr?id='+encodeURIComponent(id));}catch{esperarPago(id,version);return;}
   if(version!==routeVersion)return;
   if(d.estado==='PENDIENTE'){esperarPago(id,version);return;}
   if(d.estado==='SIN_QR'){generarQr(id,version,$('#qrPago')?.dataset.total);return;}
   if(d.estado==='APROBADO'){location.hash='/pedido/'+encodeURIComponent(id)+'/listo';status('Pago con QR aprobado. Tu pedido está confirmado.');return;}
   await route();status(d.estado==='RECHAZADO'?'El pago con QR fue rechazado. Genera otro QR o cancela el pedido.':'El pedido ya no admite pagos.');
  },4000);
 }
 async function renderAlerts(version=routeVersion){const d=await api('alertas');if(version!==routeVersion)return;const f=$('#alertsForm');f.elements.minimo.value=d.config.minimo;for(const k of ['COMPRAS','PANEL','AUDITORIA'])f.elements[k].checked=d.config[k.toLowerCase()]==='1';$('#alertsList').innerHTML=`<div class="shop-panel"><h2>Avisos recibidos</h2>${d.items.length?`<table><thead><tr><th>Fecha</th><th>Destinatario</th><th>Aviso</th></tr></thead><tbody>${d.items.map(a=>`<tr><td>${esc(a.creado)}</td><td>${esc(a.destino)}</td><td>${esc(a.mensaje)}</td></tr>`).join('')}</tbody></table>`:'<p class="muted">Todavía no hay avisos.</p>'}</div>`;}
 function loading(target){$(target).innerHTML='<div class="shop-loading" role="status"><span class="shop-loading__dot" aria-hidden="true"></span>Cargando…</div>';}
 async function route(){
  const version=++routeVersion;
  const parts=location.hash.replace(/^#\/?/,'').split('/');
  const section=parts[0]; // app.js decide qué rutas puede abrir cada rol
  status('');clearInterval(qrReloj);clearTimeout(verificaTimer);
  document.querySelectorAll('.shop-main>section').forEach(s=>s.hidden=s.id!==section);
  const target={inventario:'#shopProducts',carrito:'#shopCart',pedidos:'#shopOrders',pedido:'#orderDetail',alertas:'#alertsList'}[section];
  if(section==='carrito'){paso=['envio','pago'].includes(parts[1])?parts[1]:'carrito';if(paso==='pago'&&!validarPaso('envio',false)){location.hash='#/carrito/envio';return;}}
  if(section!=='inventario'||!products.length)if(section!=='carrito'||!cartListo)loading(target);
  if(section==='carrito'&&!cartListo)$('#checkout').hidden=true;
  $(target).setAttribute('aria-busy','true');
  try{
   if(section==='inventario'){const d=await api('catalogo');if(version!==routeVersion)return;products=d.items;undoStock=d.deshacer||'';renderStockUndo();renderProducts();}
   if(section==='carrito'){await refreshCart();if(version!==routeVersion)return;renderCart();}
   if(section==='pedidos')await renderOrders(version);
   if(section==='alertas')await renderAlerts(version);
   if(section==='pedido')await renderDetail(parts[1]||'',version,parts[2]);
  }catch(e){if(version===routeVersion){$(target).innerHTML='<div class="shop-empty"><h2>No pudimos cargar esta sección</h2><p>Inténtalo nuevamente.</p><button class="btn btn--ghost" data-retry>Volver a cargar</button></div>';status(e.message);}}
  finally{if(version===routeVersion)$(target).removeAttribute('aria-busy');}
 }


 const checkout=$('#checkout'), dniStatus=$('#checkoutDniStatus');
 // Solo el paso visible se valida; si falta algo del envío, se vuelve a ese paso y se marca el campo.
 function validarPaso(nombre,avisar){const caja=checkout.querySelector(`.ck-paso[data-paso="${nombre}"]`);const malo=[...caja.querySelectorAll('input,select')].find(i=>!i.disabled&&!i.checkValidity());if(!malo)return true;if(avisar){if(paso!==nombre){location.hash='#/carrito/'+nombre;setTimeout(()=>malo.reportValidity(),60);}else malo.reportValidity();}return false;}
 let consultingDni=false;
 for(const campo of ['dni','telefono','correo']) checkout.elements[campo].addEventListener('input',e=>{
  e.target.value=e.target.value.replace(campo==='correo'?/\s/g:/[^0-9]/g,'');
  e.target.setCustomValidity('');
 });
 let cuentaDni='';
 async function cargarDatosCliente(){
  try{
   const r=await fetch('/api/preferencias');if(!r.ok)return;
   // Sin ficha de cliente se parte del DNI y el correo de la cuenta (ya verificados al registrarse).
   const d=await r.json(),c=d.cliente||(cuentaDni?{dni:cuentaDni,correo:d.correoCuenta}:null);if(!c)return;
   const valores={dni:c.dni,nombre:[c.nombres,c.apellidos].filter(Boolean).join(' '),correo:c.correo,telefono:c.telefono,direccion:c.direccion};
   for(const [campo,valor] of Object.entries(valores)) if(!checkout.elements[campo].value && valor)checkout.elements[campo].value=valor;
   dniStatus.textContent='Completamos los datos guardados en tu cuenta. Revisa quién recibirá tu pedido.';
  }catch{ /* Puedes completar los datos manualmente si la consulta falla. */ }
 }
 $('#checkoutDni').addEventListener('click',async()=>{
  if(consultingDni)return;
  const dni=checkout.elements.dni.value;
  if(!/^[0-9]{8}$/.test(dni)){dniStatus.textContent='Escribe un DNI de exactamente 8 dígitos.';checkout.elements.dni.focus();return;}
  consultingDni=true;$('#checkoutDni').disabled=true;dniStatus.textContent='Consultando DNI…';
  const nombreAnterior=checkout.elements.nombre.value;
  try{
   const r=await fetch('/api/preferencias/dni',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({dni})});
   const d=await r.json();if(!r.ok)throw Error(d.error||'No pudimos consultar el DNI. Puedes escribir el nombre manualmente.');
   if(checkout.elements.dni.value!==dni || checkout.elements.nombre.value!==nombreAnterior){dniStatus.textContent='Cambiaste los datos durante la consulta. Vuelve a consultar para completarlos.';return;}
   const numero=d.document_number??d.numeroDocumento,nombres=d.first_name??d.nombres,paterno=d.first_last_name??d.apellidoPaterno,materno=d.second_last_name??d.apellidoMaterno??'';
   if((numero && String(numero)!==dni)||typeof nombres!=='string'||!nombres.trim()||typeof paterno!=='string'||!paterno.trim()||typeof materno!=='string')throw Error('No se recibieron nombres válidos para este DNI. Puedes completarlos manualmente.');
   checkout.elements.nombre.value=[nombres,paterno,materno].map(v=>v.trim()).filter(Boolean).join(' ');
   dniStatus.textContent=(d.simulada?'SIMULACIÓN — verificación de prueba: datos ficticios. ':'Verificado con RENIEC. ')+'Revisa tu correo, teléfono y dirección antes de continuar.';
  }catch(e){dniStatus.textContent=e.message;}finally{consultingDni=false;$('#checkoutDni').disabled=false;}
 });
 $('#shopSearch').addEventListener('input',renderProducts);
 // Recojo: la dirección y las opciones de envío salen del formulario (un fieldset/campo deshabilitado no se envía).
 function mostrarEntrega(){const pickup=checkout.elements.entrega.value==='RECOJO',dir=$('#deliveryAddress');dir.hidden=pickup;dir.querySelectorAll('select,input').forEach(i=>{if(!i.classList.contains('js-distrito-lista')&&!i.classList.contains('js-distrito-texto'))i.disabled=pickup;});if(pickup)dir.querySelectorAll('.js-distrito-lista,.js-distrito-texto').forEach(i=>i.disabled=true);else entregaForm?.cotizar();$('#pickupInfo').hidden=!pickup;$('#pickupInfo').querySelector('input').disabled=!pickup;mostrarMetodo();totals();}
 checkout.addEventListener('change',e=>{if(e.target.name==='entrega')mostrarEntrega();if(e.target.name==='metodoElegido'){checkout.elements.metodo.value=e.target.value==='YAPE'?(checkout.elements.billetera?.value||'YAPE'):'QR';mostrarMetodo();totals();}if(e.target.name==='billetera'){checkout.elements.metodo.value=e.target.value;totals();}});
 // Solo para clientes (Tienda.iniciar): la mayoría compra en Lima, así que se propone Lima / Lima.
 function montarEntrega(){
  entregaForm=Entrega.montar(checkout,$('#envioOpciones'),{subtotal:subtotalCarrito,alCambiar:o=>{envioElegido=o;totals();}});
  entregaForm.fijar('Lima','Lima');
  Entrega.recojo().then(o=>{recojoInfo=o;if(o)$('#pickupTexto').innerHTML=`<strong>${esc(o.detalle)}</strong><br>Listo para recoger desde el ${esc(Entrega.dia(o.desde))}. Te avisamos por correo cuando esté listo.`;totals();}).catch(()=>{});
 }
 // ---- Pestañas de pago. Solo el grupo del método elegido se valida y se envía: un fieldset deshabilitado queda fuera del formulario. ----
 // ---- Forma de pago: tarjeta (Mercado Pago) o Yape/Plin. Solo el grupo elegido se valida y se envía. ----
 function mostrarMetodo(){
  const metodo=metodoActual(),panel=esBilletera(metodo)?'BILLETERA':'QR';
  checkout.querySelectorAll('.pago-campos[data-metodo]').forEach(g=>{const activo=g.dataset.metodo.split(' ').includes(metodo);g.hidden=!activo;g.disabled=!activo;});
  checkout.querySelectorAll('[data-panel]').forEach(p=>{p.hidden=p.dataset.panel!==panel;});
  const r=checkout.querySelector(`[name=metodoElegido][value="${esBilletera(metodo)?'YAPE':'QR'}"]`);if(r)r.checked=true;
 }
 function prepararQrBilletera(){}
 // Crear el pedido. Tarjeta: se abre el checkout de Mercado Pago (el pago llega a la cuenta del dueño).
 // Yape/Plin: el pedido queda «verificando pago» hasta que el dueño lo confirme.
 checkout.addEventListener('submit',e=>{e.preventDefault();if(!validarPaso('envio',true))return;const metodo=metodoActual();if(!checkout.reportValidity())return;
  if(esBilletera(metodo)&&!yapeReal()){status('Yape no está disponible en este momento. Paga con tarjeta.');return;}
  action(async()=>{checkoutKey??=crypto.randomUUID();const f=Object.fromEntries(new FormData(checkout));delete f.metodoElegido;delete f.billetera;f.clave=checkoutKey;
   const captura=$('#yapeCaptura')?.files?.[0];
   const d=await api('pedidos',f);checkoutKey=null;checkout.querySelectorAll('.pago-campos input').forEach(i=>{i.value='';});await refreshCart();
   const ir=sufijo=>{location.hash='/pedido/'+encodeURIComponent(d.id)+sufijo;};
   if(esBilletera(metodo)){await subirCaptura(d.id,captura);ir('');status('¡Listo! Recibimos tu número de operación. Te avisamos apenas verifiquemos el pago.');return;}
   status('Abriendo Mercado Pago…');
   try{const q=await api('pago-qr',{id:d.id});if(q.pasarela){location.href=q.enlace;return;}}catch(err){status(err.message);}
   ir('');
  });});
 document.addEventListener('submit',e=>{
  if(e.target.id==='yapeReintento'){e.preventDefault();const f=e.target;if(!f.reportValidity())return;action(async()=>{await api('../yape/reportar',{id:f.dataset.id,app:f.elements.app.value,operacion:f.elements.billeteraOperacion.value});await subirCaptura(f.dataset.id,f.querySelector('#yapeCaptura'));await route();status('Recibimos tu número de operación. Te avisamos apenas verifiquemos el pago.');});return;}
  if(e.target.id==='yapeCapturaTarde'){e.preventDefault();const f=e.target;if(!f.querySelector('input').files[0]){status('Elige la imagen de la captura.');return;}action(async()=>{if(await subirCaptura(f.dataset.id,f.querySelector('input'))){await route();status('Captura recibida. Gracias.');}});return;}
  if(e.target.matches('[data-cupon]')){e.preventDefault();const c=e.target.elements.cupon.value.trim().toUpperCase();cuponMsg=!c?'Escribe el código del cupón.':window.BlackFriday?.activa()&&/BLACK|FRIDAY|BF/.test(c)?'Los descuentos de Black Friday ya se aplican solos a tu compra.':'Este cupón no existe o ya venció.';totals();return;}
  const stock=e.target.dataset.stock;if(stock){e.preventDefault();action(async()=>{await api('stock',{id:stock,stock:new FormData(e.target).get('stock')});await route();status('Existencias actualizadas.');});}if(e.target.id==='alertsForm'){e.preventDefault();action(async()=>{const f=e.target,datos={minimo:f.elements.minimo.value};for(const k of ['COMPRAS','PANEL','AUDITORIA'])if(f.elements[k].checked)datos[k]='1';await api('alertas',datos);await route();status('Suscripciones guardadas.');});}if(e.target.id==='payOrder'){e.preventDefault();const cancelar=e.submitter?.value==='cancelar',resultado=e.target.elements.resultado?.value,id=e.target.dataset.id;action(async()=>{if(cancelar)await api('estado',{id,estado:'CANCELADO'});else await api('pago-prueba',{id,resultado});if(!cancelar&&resultado==='aprobar'){location.hash='/pedido/'+encodeURIComponent(id)+'/listo';}else await route();status(cancelar?'Pedido cancelado y existencias liberadas.':e.target.dataset.contraEntrega?'Pedido confirmado. Pagarás en efectivo al recibirlo.':resultado==='aprobar'?'Pago simulado aprobado. No se ha cobrado dinero.':'Pago simulado rechazado. Puedes reintentar o cancelar.');});}if(e.target.id==='advanceOrder'){e.preventDefault();action(async()=>{await api('estado',{id:e.target.dataset.id,...Object.fromEntries(new FormData(e.target))});await route();status('Seguimiento actualizado.');});}});
 document.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;if(b.hasAttribute('data-retry')){route();return;}if(b.hasAttribute('data-print')){window.print();return;}if(b.hasAttribute('data-qr-nuevo')){const caja=$('#qrPago');if(caja){caja.innerHTML='<p class="muted">Preparando el código QR…</p>';generarQr(caja.dataset.id,routeVersion,caja.dataset.total);}return;}if(b.id==='refreshOrders'){action(async()=>{await renderOrders();status('Pedidos actualizados.');});return;}
 if(b.dataset.cancelarPedido){if(!confirm('¿Cancelar este pedido? Las unidades vuelven al stock.'))return;action(async()=>{await api('estado',{id:b.dataset.cancelarPedido,estado:'CANCELADO'});await route();status('Pedido cancelado y existencias liberadas.');});return;}
 if(b.dataset.copiar){navigator.clipboard?.writeText(b.dataset.copiar).then(()=>status('Copiado: '+b.dataset.copiar),()=>status(b.dataset.copiar));return;}
 if(b.dataset.ckIr==='pago'){if(validarPaso('envio',true))location.hash='#/carrito/pago';return;}
 if(b.dataset.cant){const input=b.parentElement.querySelector('input'),n=Number(input.value)+Number(b.dataset.cant);if(n<1||n>Number(input.max))return;input.value=n;input.dispatchEvent(new Event('change',{bubbles:true}));return;}
 if(b.dataset.ckAdd)action(async()=>{const id=b.dataset.ckAdd,actual=cart.find(p=>p.id===id);await api('carrito',{id,cantidad:Number(actual?.cantidad||0)+1});checkoutKey=null;await refreshCart();renderCart();status('Laptop añadida al carrito.');});
 if(b.dataset.undo)action(async()=>{const stock=b.dataset.undo==='stock';try{const d=await api(stock?'stock/deshacer':'carrito/deshacer',{});status('Deshecho: '+d.deshecho+'.');}finally{if(stock)await route();else{await refreshCart();renderCart();}}});
 if(b.hasAttribute('data-empty-cart'))action(async()=>{await api('carrito/vaciar',{});checkoutKey=null;await refreshCart();renderCart();status('Carrito vaciado. Puedes deshacerlo.');});
 if(b.dataset.remove)action(async()=>{await api('carrito',{id:b.dataset.remove,cantidad:0});checkoutKey=null;await refreshCart();renderCart();status('Equipo retirado del carrito.');});
 });
 document.addEventListener('change',e=>{if(e.target.dataset.quantity)action(async()=>{try{await api('carrito',{id:e.target.dataset.quantity,cantidad:e.target.value});checkoutKey=null;status('Cantidad actualizada.');}finally{await refreshCart();renderCart();}});});
 window.addEventListener('hashchange',recordarVisto);
 // app.js ya conoce al usuario y llama a estas funciones desde su router.
 window.Tienda={
  mostrar:route,
  async iniciar(u){admin=u.rol==='ADMIN';usuario=u.usuario||'';cuentaDni=u.dni||'';recordarVisto();if(admin){$('#ordersTitle').textContent='Gestión de pedidos';$('#shopEyebrow').textContent='Panel del administrador';$('#shopTitle').textContent='Inventario de la tienda';$('#shopLead').textContent='Ajusta las existencias de prueba de cada laptop. Precios en USD.';}if(u.rol!=='USER')return; // el carrito y los datos de compra son solo del cliente
  montarEntrega();mostrarMetodo();PagosYape.config().then(c=>{yape=c;pintarBilleteraReal();}).catch(()=>{});try{await Promise.all([refreshCart(),cargarDatosCliente()]);}catch(e){status(e.message);}}
 };
})();
