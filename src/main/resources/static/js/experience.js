/* Portada · «Por dentro»: vista explotada de una laptop guiada por el scroll.
   Las capas se dibujan en planta (x, y) y se proyectan en isométrico con una matriz SVG.
   Al bajar: la laptop cerrada se separa en 6 capas y luego se ilumina cada pieza con su ficha.
   Independiente del catálogo; los datos en vivo (conteos) se piden a /api/laptops/filtros. */
(() => {
  const svg = document.getElementById('anatomiaSvg');
  const seccion = document.getElementById('anatomia');
  if (!svg || !seccion) return;

  const NS = 'http://www.w3.org/2000/svg';
  const CX = 420, CY = 470;                    // centro de la pila en el viewBox
  const ISO = 'matrix(0.866 0.5 -0.866 0.5 0 0)';
  const el = (tag, attrs = {}, padre) => {
    const n = document.createElementNS(NS, tag);
    for (const [k, v] of Object.entries(attrs)) n.setAttribute(k, v);
    if (padre) padre.appendChild(n);
    return n;
  };

  // ---------------------------------------------------------------- piezas
  // Cada pieza: color de la placa, grosor lateral (px) y un dibujo en planta.
  const PARTES = [
    {
      id: 'pantalla', nombre: 'Pantalla', base: '#0d0f14', lado: '#05060a', grosor: 8,
      desc: 'Es lo que miras todo el día. Compara tamaño, resolución, tipo de panel (OLED, Mini LED o IPS) y tasa de refresco: 144 Hz o más se nota en juegos rápidos.',
      dato: f => `${cuenta(f.paneles, v => v === 'OLED')} modelos con pantalla OLED · hasta ${f.rangos.hz[1]} Hz`,
      link: ['#/catalogo', 'Ver pantallas en el catálogo'],
      dibujo: g => {
        el('rect', { x: -186, y: -118, width: 372, height: 236, rx: 6, fill: 'url(#anPantalla)' }, g);
        el('rect', { x: -186, y: -118, width: 372, height: 236, rx: 6, fill: 'none', stroke: '#f2c14e', 'stroke-opacity': '.35' }, g);
        el('circle', { cx: 0, cy: -124, r: 2.6, fill: '#3a3f4a' }, g);
        for (let i = 0; i < 5; i++) el('path', { d: `M${-150 + i * 70} 90 Q ${-110 + i * 70} ${10 - i * 12} ${-60 + i * 70} -80`, stroke: '#ffe3a1', 'stroke-opacity': '.18', 'stroke-width': 2, fill: 'none' }, g);
      }
    },
    {
      id: 'teclado', nombre: 'Teclado', base: '#262a31', lado: '#14171c', grosor: 10,
      desc: 'Recorrido de tecla, retroiluminación (blanca, RGB por zonas o por tecla) y teclado numérico. Si escribes mucho, pruébalo antes de comprar.',
      dato: f => `${f.total} fichas con el tipo de teclado y su iluminación`,
      link: ['#/catalogo', 'Comparar teclados'],
      dibujo: g => {
        const filas = 6, cols = 15, w = 21, h = 19, x0 = -176, y0 = -112;
        for (let r = 0; r < filas; r++) for (let c = 0; c < cols; c++) {
          if (r === 5 && c > 4 && c < 10) continue;
          el('rect', { x: x0 + c * (w + 3), y: y0 + r * (h + 3), width: w, height: h, rx: 3, fill: '#1a1d22', stroke: '#f2c14e', 'stroke-opacity': (r + c) % 4 === 0 ? '.55' : '.18' }, g);
        }
        el('rect', { x: x0 + 5 * (w + 3), y: y0 + 5 * (h + 3), width: 5 * (w + 3) - 3, height: h, rx: 3, fill: '#1a1d22', stroke: '#f2c14e', 'stroke-opacity': '.3' }, g);
        el('rect', { x: -62, y: 30, width: 124, height: 80, rx: 8, fill: '#2e333b', stroke: '#454b55' }, g);
      }
    },
    {
      id: 'refrigeracion', nombre: 'Refrigeración', base: '#15181d', lado: '#0b0d10', grosor: 9,
      desc: 'Ventiladores, tubos de calor de cobre y cámara de vapor. Una buena refrigeración mantiene la velocidad del procesador y la GPU sin que la laptop queme.',
      dato: f => `Potencia gráfica de hasta ${f.rangos.tgp[1]} W que hay que enfriar`,
      link: ['#/catalogo', 'Ver modelos más potentes'],
      dibujo: g => {
        for (const cx of [-112, 112]) {
          el('circle', { cx, cy: -26, r: 62, fill: '#0d0f12', stroke: '#3a3f47', 'stroke-width': 3 }, g);
          const aspas = el('g', { class: 'an-ventilador', style: `transform-origin:${cx}px -26px` }, g);
          for (let i = 0; i < 9; i++) {
            const a = (i / 9) * Math.PI * 2;
            el('path', { d: `M${cx} -26 q ${Math.cos(a) * 40} ${Math.sin(a) * 40} ${Math.cos(a + .5) * 56} ${Math.sin(a + .5) * 56}`, stroke: '#8b919c', 'stroke-width': 7, 'stroke-linecap': 'round', fill: 'none' }, aspas);
          }
          el('circle', { cx, cy: -26, r: 14, fill: '#f2c14e' }, g);
        }
        for (const dy of [62, 80, 98]) el('path', { d: `M-176 ${dy - 40} C -120 ${dy} 120 ${dy} 176 ${dy - 40}`, stroke: 'url(#anCobre)', 'stroke-width': 9, fill: 'none', 'stroke-linecap': 'round' }, g);
        el('rect', { x: -40, y: 54, width: 80, height: 54, rx: 6, fill: '#b9773f', opacity: '.9' }, g);
      }
    },
    {
      id: 'placa', nombre: 'Procesador y gráficos', base: '#10161a', lado: '#080b0d', grosor: 7,
      desc: 'El cerebro (CPU) y la tarjeta gráfica (GPU) viven en la placa base junto a la RAM y el SSD. Para jugar manda la GPU; para multitarea, los núcleos y la RAM.',
      dato: f => `${cuenta(f.gpus, v => /GeForce/i.test(v))} laptops gaming con GeForce RTX · hasta ${f.rangos.ram[1]} GB de RAM`,
      link: ['#/catalogo', 'Ver laptops gaming'],
      gaming: true,
      dibujo: g => {
        for (let i = 0; i < 14; i++) el('path', { d: `M-190 ${-110 + i * 16} h ${60 + (i * 37) % 90} v 8 h ${40 + (i * 23) % 70}`, stroke: '#f2c14e', 'stroke-opacity': '.22', 'stroke-width': 1.5, fill: 'none' }, g);
        const chip = (x, y, s, txt, color) => {
          el('rect', { x: x - s / 2 - 6, y: y - s / 2 - 6, width: s + 12, height: s + 12, rx: 4, fill: '#1e252b', stroke: '#3c474f' }, g);
          el('rect', { x: x - s / 2, y: y - s / 2, width: s, height: s, rx: 3, fill: color }, g);
          const t = el('text', { x, y: y + 6, 'text-anchor': 'middle', 'font-size': 17, 'font-weight': 800, fill: '#0b0d10', 'font-family': 'Rajdhani, Inter, sans-serif' }, g);
          t.textContent = txt;
        };
        chip(-40, -30, 62, 'CPU', '#c9cdd4');
        chip(70, -30, 76, 'GPU', '#f2c14e');
        for (const y of [-96, -74]) el('rect', { x: -186, y, width: 110, height: 16, rx: 2, fill: '#2c6f4f', stroke: '#f2c14e', 'stroke-opacity': '.4' }, g);
        el('rect', { x: 120, y: 60, width: 72, height: 22, rx: 3, fill: '#23292f', stroke: '#f2c14e', 'stroke-opacity': '.5' }, g);
        el('rect', { x: -186, y: 70, width: 160, height: 46, rx: 4, fill: 'none', stroke: '#3c474f', 'stroke-dasharray': '4 4' }, g);
      }
    },
    {
      id: 'bateria', nombre: 'Batería', base: '#171a1f', lado: '#0c0e11', grosor: 9,
      desc: 'Se mide en vatios-hora (Wh). Más Wh suele dar más horas lejos del enchufe, aunque una GPU potente la gasta rápido. Por encima de 80 Wh es una batería grande.',
      dato: f => `Baterías de hasta ${String(f.rangos.bateria[1]).replace('.', ',')} Wh en el catálogo`,
      link: ['#/catalogo', 'Ver autonomía'],
      dibujo: g => {
        for (let i = 0; i < 4; i++) {
          el('rect', { x: -176 + i * 90, y: 20, width: 80, height: 96, rx: 6, fill: '#22262c', stroke: '#f2c14e', 'stroke-opacity': '.35' }, g);
          el('rect', { x: -168 + i * 90, y: 30, width: 64, height: 12, rx: 3, fill: '#f2c14e', opacity: i < 3 ? '.85' : '.25' }, g);
        }
        el('rect', { x: -40, y: -60, width: 80, height: 34, rx: 4, fill: '#1e2227', stroke: '#3c424a' }, g);
      }
    },
    {
      id: 'chasis', nombre: 'Chasis', base: '#2b2f36', lado: '#17191d', grosor: 12,
      desc: 'Aluminio, magnesio o plástico: cambia el peso, la rigidez y lo que aguanta la mochila. Las rejillas de abajo son por donde respira la refrigeración.',
      dato: f => `Desde ${String(f.rangos.peso[0]).replace('.', ',')} kg hasta ${String(f.rangos.peso[1]).replace('.', ',')} kg`,
      link: ['#/catalogo', 'Ver las más ligeras'],
      dibujo: g => {
        for (let i = 0; i < 16; i++) el('rect', { x: -150 + i * 19, y: -90, width: 9, height: 70, rx: 4.5, fill: '#16181c' }, g);
        for (const [x, y] of [[-180, -112], [180, -112], [-180, 112], [180, 112]]) el('ellipse', { cx: x, cy: y, rx: 12, ry: 12, fill: '#121418' }, g);
        el('rect', { x: -60, y: 40, width: 120, height: 40, rx: 6, fill: 'none', stroke: '#454a53' }, g);
      }
    }
  ];

  // ---------------------------------------------------------------- dibujo
  const capas = document.getElementById('anCapas');
  const etiquetas = document.getElementById('anEtiquetas');
  const nodos = PARTES.map((p, i) => {
    const g = el('g', { class: 'an-capa', 'data-parte': p.id }, capas);
    const lado = el('g', { transform: `translate(${CX} ${CY + p.grosor})` }, g);
    el('use', { href: '#anPlaca', transform: ISO, fill: p.lado }, lado);
    const top = el('g', { transform: `translate(${CX} ${CY})` }, g);
    const plano = el('g', { transform: ISO }, top);
    el('use', { href: '#anPlaca', fill: p.base, stroke: '#f2c14e', 'stroke-opacity': '.12' }, plano);
    p.dibujo(plano);
    // Etiqueta con línea guía hacia la esquina derecha de la placa (200,-130 en planta).
    const et = el('g', { class: 'an-etiqueta', 'data-parte': p.id }, etiquetas);
    el('line', { x1: CX + 290, y1: CY - 30, x2: CX + 360, y2: CY - 30, class: 'an-guia' }, et);
    el('circle', { cx: CX + 290, cy: CY - 30, r: 4, class: 'an-punto' }, et);
    const t = el('text', { x: CX + 372, y: CY - 25, class: 'an-texto' }, et);
    t.textContent = p.nombre;
    return { g, et, p, i };
  });
  // La primera del array queda arriba: se pinta al final.
  [...nodos].reverse().forEach(n => capas.appendChild(n.g));

  // ---------------------------------------------------------------- datos en vivo
  let filtros = null;
  const cuenta = (lista, ok) => (lista || []).filter(x => ok(x.valor)).reduce((s, x) => s + x.n, 0);
  fetch('/api/laptops/filtros', { credentials: 'same-origin' })
    .then(r => (r.ok ? r.json() : null)).then(f => { if (f && f.rangos) { filtros = f; pintarFicha(true); } }).catch(() => {});

  // ---------------------------------------------------------------- scroll
  const pasos = [...document.querySelectorAll('#anatomiaPasos li')];
  const nombre = document.getElementById('anatomiaNombre');
  const desc = document.getElementById('anatomiaDesc');
  const dato = document.getElementById('anatomiaDato');
  const link = document.getElementById('anatomiaLink');
  const barra = document.getElementById('anatomiaProgreso');
  const pista = document.getElementById('anatomiaPista');
  const reducido = matchMedia('(prefers-reduced-motion: reduce)');

  // Tramos del recorrido: 0–0.22 se abre la pila; 0.22–1 una pieza por tramo.
  const APERTURA = 0.22;
  const tramo = (1 - APERTURA) / PARTES.length;
  const suave = t => t * t * (3 - 2 * t);
  let activa = -2;
  let elegido = 0;                             // pieza elegida a mano cuando no hay animación

  function pintarFicha(forzar = false) {
    const i = activa;
    if (i < 0) {
      nombre.textContent = 'Seis capas, una decisión.';
      desc.textContent = 'Sigue bajando: la laptop se separa en sus piezas y te contamos qué mirar en cada una antes de comparar.';
      dato.hidden = true; link.hidden = true;
      return;
    }
    const p = PARTES[i];
    nombre.textContent = p.nombre;
    desc.textContent = p.desc;
    if (filtros) { dato.textContent = p.dato(filtros); dato.hidden = false; } else dato.hidden = true;
    link.hidden = false;
    link.firstChild.textContent = p.link[1] + ' ';
    link.href = p.link[0];
    link.dataset.gaming = p.gaming ? '1' : '';
    if (!forzar) { nombre.parentElement.classList.remove('is-cambio'); void nombre.offsetWidth; nombre.parentElement.classList.add('is-cambio'); }
  }

  function progreso() {
    const r = seccion.getBoundingClientRect();
    const recorrido = seccion.offsetHeight - innerHeight;
    return recorrido > 0 ? Math.min(1, Math.max(0, -r.top / recorrido)) : 1;
  }

  function render() {
    const p = reducido.matches ? 1 : progreso();
    const abrir = suave(Math.min(1, p / APERTURA));
    const angosto = innerWidth < 760;
    const separacion = (angosto ? 84 : 108) * abrir;
    const caja = angosto ? '120 0 600 880' : '0 0 1000 900';   // en móvil no hay etiquetas: se recorta el lateral
    if (svg.getAttribute('viewBox') !== caja) svg.setAttribute('viewBox', caja);
    const mitad = (PARTES.length - 1) / 2;
    const i = reducido.matches ? elegido : p < APERTURA ? -1 : Math.min(PARTES.length - 1, Math.floor((p - APERTURA) / tramo));

    nodos.forEach(n => {
      const cerrado = (n.i - mitad) * 9;                 // pila compacta: casi una laptop cerrada
      const y = cerrado + (n.i - mitad) * separacion;
      const foco = i >= 0 && n.i === i;
      const empuje = foco ? -14 : 0;
      n.g.style.transform = `translate(${foco ? 18 : 0}px, ${y + empuje}px)`;
      n.et.style.transform = `translate(0px, ${y + empuje}px)`;
      n.g.classList.toggle('is-activa', foco);
      n.g.classList.toggle('is-tenue', i >= 0 && !foco);
      n.et.classList.toggle('is-visible', abrir > .85);
      n.et.classList.toggle('is-activa', foco);
    });
    svg.classList.toggle('is-abierta', abrir > .5);
    barra.style.transform = `scaleX(${p})`;
    pista.classList.toggle('is-oculta', p > .03);
    pasos.forEach((li, k) => { li.classList.toggle('is-activa', k === i); li.classList.toggle('is-vista', k < i); });
    if (i !== activa) { activa = i; pintarFicha(); }
    // La escena 3D (js/anatomia-3d.js) escucha este estado; el SVG queda como respaldo sin WebGL.
    seccion.estado = { p, abrir, i, partes: PARTES.map(x => x.id), angosto, reducido: reducido.matches };
    seccion.dispatchEvent(new CustomEvent('anatomia:progreso', { detail: seccion.estado }));
  }

  // Solo se mueven 6 grupos: se recalcula en cada evento de scroll, sin esperar al siguiente frame.
  addEventListener('scroll', render, { passive: true });
  addEventListener('resize', render);
  reducido.addEventListener?.('change', render);

  // Saltar a una pieza desde la lista.
  pasos.forEach((li, k) => li.querySelector('button').addEventListener('click', () => {
    const recorrido = seccion.offsetHeight - innerHeight;
    const objetivo = seccion.offsetTop + recorrido * (APERTURA + tramo * (k + .5));
    if (reducido.matches) { elegido = k; render(); return; }
    scrollTo({ top: objetivo, behavior: 'smooth' });
  }));

  // El enlace de la pieza «Procesador y gráficos» abre el catálogo filtrado a gaming.
  link.addEventListener('click', () => {
    if (link.dataset.gaming) setTimeout(() => document.querySelector('[data-qf="gaming"]')?.click(), 350);
  });

  render();
})();
