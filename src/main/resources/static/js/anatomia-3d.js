/* Portada · «Por dentro» en 3D (three.js, MIT, en vendor/three).
   Una laptop gaming de 16" modelada pieza por pieza con proporciones reales (≈1,8 cm cerrada):
   aluminio cepillado gris grafito, teclas sueltas con su leyenda y retroiluminación, bisagra,
   pantalla de bordes finos, placa con chips, tubos de calor, ventiladores tipo turbina y
   batería de celdas. Al deslizar: llega cerrada, se abre la tapa, se separan las capas y
   se ilumina cada pieza. El estado del scroll lo calcula js/experience.js y llega con el
   evento «anatomia:progreso». Si el navegador no tiene WebGL, se queda la vista SVG. */
import * as THREE from '../vendor/three/three.module.min.js';
import { RoomEnvironment } from '../vendor/three/RoomEnvironment.js';
import { RoundedBoxGeometry } from '../vendor/three/RoundedBoxGeometry.js';

const seccion = document.getElementById('anatomia');
const escena3d = seccion?.querySelector('.anatomia__escena');
if (seccion && escena3d) iniciar();

function iniciar() {
  let renderer;
  try {
    renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
  } catch { return; }                                   // sin WebGL: se queda el SVG

  renderer.setPixelRatio(Math.min(devicePixelRatio, 1.75));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  renderer.domElement.className = 'anatomia__canvas';
  renderer.domElement.setAttribute('aria-hidden', 'true');
  escena3d.prepend(renderer.domElement);
  seccion.classList.add('is-3d');

  const etiqueta = document.createElement('span');
  etiqueta.className = 'anatomia__tag';
  etiqueta.setAttribute('aria-hidden', 'true');
  escena3d.appendChild(etiqueta);

  // ------------------------------------------------------------ escena, luz y cámara
  // Un estudio (RoomEnvironment) da los reflejos del metal y el vidrio; encima, luz principal
  // con sombra suave, relleno frío y una contraluz dorada que dibuja los bordes.
  const scene = new THREE.Scene();
  const pmrem = new THREE.PMREMGenerator(renderer);
  const entorno = pmrem.fromScene(new RoomEnvironment(), 0.03).texture;
  scene.environment = entorno;
  scene.environmentIntensity = 0.6;

  const camara = new THREE.PerspectiveCamera(30, 1, 2, 400);
  const sol = new THREE.DirectionalLight(0xfff6e8, 2.2);
  sol.position.set(16, 42, 26);
  sol.castShadow = true;
  sol.shadow.mapSize.set(2048, 2048);
  Object.assign(sol.shadow.camera, { left: -32, right: 32, top: 32, bottom: -32, near: 1, far: 120 });
  sol.shadow.bias = -0.0002;
  sol.shadow.normalBias = 0.02;
  sol.shadow.radius = 4;
  scene.add(sol);
  const contra = new THREE.DirectionalLight(0xffd58a, 0.18);  // contraluz dorada de la marca (suave: el metal la amplifica)
  contra.position.set(-26, 14, -32);
  scene.add(contra);
  const relleno = new THREE.DirectionalLight(0x9db4ff, 0.45);
  relleno.position.set(-30, 10, 18);
  scene.add(relleno);
  scene.add(new THREE.HemisphereLight(0xf5efe1, 0x0f172a, 0.25));

  const suelo = new THREE.Mesh(new THREE.PlaneGeometry(200, 200), new THREE.ShadowMaterial({ opacity: 0.32 }));
  suelo.rotation.x = -Math.PI / 2;
  suelo.position.y = -0.02;
  suelo.receiveShadow = true;
  scene.add(suelo);

  const laptop = new THREE.Group();
  scene.add(laptop);

  // Sombra de contacto: un degradado bajo el equipo que lo «asienta» sobre el suelo.
  const contacto = new THREE.Mesh(new THREE.PlaneGeometry(46, 34),
    new THREE.MeshBasicMaterial({ map: texturaContacto(), transparent: true, depthWrite: false, opacity: 0.85 }));
  contacto.rotation.x = -Math.PI / 2;
  contacto.position.y = -0.01;
  laptop.add(contacto);

  // ------------------------------------------------------------ materiales
  // Cada pieza crea sus propios materiales para poder atenuarla sin afectar al resto.
  const cepillado = texturaCepillado();
  const mat = {
    aluminio: (c = 0x2b2f36, r = 0.5) => new THREE.MeshPhysicalMaterial({
      color: c, metalness: 0.92, roughness: r, roughnessMap: cepillado, bumpMap: cepillado, bumpScale: 0.06, envMap: entorno, envMapIntensity: 0.8,
      anisotropy: 0.2, clearcoat: 0.08, clearcoatRoughness: 0.4
    }),
    plastico: (c = 0x111317, r = 0.6) => new THREE.MeshStandardMaterial({ color: c, metalness: 0.02, roughness: r }),
    cobre: (r = 0.3) => new THREE.MeshPhysicalMaterial({ color: 0xd08454, metalness: 1, roughness: r, clearcoat: 0.25, clearcoatRoughness: 0.3 }),
    niquel: () => new THREE.MeshStandardMaterial({ color: 0xc9ccd2, metalness: 1, roughness: 0.28 }),
    metal: (c = 0xb8bcc4, r = 0.25) => new THREE.MeshStandardMaterial({ color: c, metalness: 1, roughness: r }),
    oro: () => new THREE.MeshStandardMaterial({ color: 0xf2c14e, metalness: 1, roughness: 0.22 }),
    silicio: () => new THREE.MeshPhysicalMaterial({ color: 0x1a1d27, metalness: 0.55, roughness: 0.12, clearcoat: 1, clearcoatRoughness: 0.05, iridescence: 0.35 }),
    vidrio: (c = 0x050608) => new THREE.MeshPhysicalMaterial({ color: c, metalness: 0, roughness: 0.04, clearcoat: 1, clearcoatRoughness: 0.02, envMap: entorno, envMapIntensity: 0.35 })
  };

  const partes = {};                                    // id → { grupo, base, explotado, foco, materiales }
  const W = 36, D = 25;                                 // ancho y fondo (cm) de una 16"

  const malla = (geo, m, grupo, x = 0, y = 0, z = 0, sombra = true) => {
    const o = new THREE.Mesh(geo, m);
    o.position.set(x, y, z);
    o.castShadow = sombra; o.receiveShadow = true;
    grupo.add(o);
    return o;
  };
  // Muchas piezas pequeñas iguales (componentes SMD, aletas, rejillas) en una sola llamada.
  const lote = (geo, m, grupo, posiciones, sombra = false) => {
    const im = new THREE.InstancedMesh(geo, m, posiciones.length);
    const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler(), s = new THREE.Vector3(), p = new THREE.Vector3();
    posiciones.forEach((v, k) => {
      e.set(0, v[3] || 0, 0); q.setFromEuler(e);
      s.set(v[4] || 1, v[5] || 1, v[6] || 1);
      im.setMatrixAt(k, m4.compose(p.set(v[0], v[1], v[2]), q, s));
    });
    im.castShadow = sombra; im.receiveShadow = true;
    grupo.add(im);
    return im;
  };
  const parte = (id, base, explotado, foco) => {
    const grupo = new THREE.Group();
    grupo.position.copy(base);
    laptop.add(grupo);
    partes[id] = { grupo, base, explotado, foco: foco || new THREE.Vector3(), materiales: new Set() };
    return grupo;
  };
  const registrar = id => {
    partes[id].grupo.traverse(o => { if (o.material) partes[id].materiales.add(o.material); });
    partes[id].materiales.forEach(m => { m.userData.opacidad = m.opacity; m.userData.transparente = m.transparent; });
  };

  // Rectángulo redondeado en el plano de la forma (x, y); en la escena y = −z.
  const rrect = (ruta, cx, cy, w, h, r) => {
    const x0 = cx - w / 2, y0 = cy - h / 2;
    ruta.moveTo(x0 + r, y0);
    ruta.lineTo(x0 + w - r, y0); ruta.quadraticCurveTo(x0 + w, y0, x0 + w, y0 + r);
    ruta.lineTo(x0 + w, y0 + h - r); ruta.quadraticCurveTo(x0 + w, y0 + h, x0 + w - r, y0 + h);
    ruta.lineTo(x0 + r, y0 + h); ruta.quadraticCurveTo(x0, y0 + h, x0, y0 + h - r);
    ruta.lineTo(x0, y0 + r); ruta.quadraticCurveTo(x0, y0, x0 + r, y0);
    return ruta;
  };
  const forma = (w, d, r, cz = 0) => rrect(new THREE.Shape(), 0, -cz, w, d, r);
  const hueco = (cx, cz, w, d, r) => rrect(new THREE.Path(), cx, -cz, w, d, r);
  const circulo = (cx, cz, r) => { const p = new THREE.Path(); p.absarc(cx, -cz, r, 0, Math.PI * 2, true); return p; };
  // Placa extruida hacia arriba (y de 0 a h) con chaflán en los bordes, como un mecanizado CNC.
  const losa = (shape, h, chaflan = 0) => {
    const geo = new THREE.ExtrudeGeometry(shape, {
      depth: Math.max(0.001, h - 2 * chaflan), bevelEnabled: chaflan > 0, bevelThickness: chaflan, bevelSize: chaflan,
      bevelSegments: 3, curveSegments: 10
    });
    geo.rotateX(-Math.PI / 2);
    geo.translate(0, chaflan, 0);
    return geo;
  };

  // 6 · Chasis inferior: bandeja de aluminio con rejillas traseras, puertos y barra de luz
  {
    const g = parte('chasis', new THREE.Vector3(0, 0, 0), new THREE.Vector3(0, 0, 0));
    const exterior = mat.aluminio(0x262a30, 0.52);
    const pared = forma(W - 0.24, D - 0.24, 1.1);
    pared.holes.push(hueco(0, 0, W - 0.9, D - 0.9, 0.8));
    malla(losa(pared, 0.95, 0.12), exterior, g);
    malla(losa(forma(W - 0.6, D - 0.6, 0.9), 0.18, 0.06), exterior, g);
    const interior = mat.plastico(0x1f2329, 0.7);
    malla(losa(forma(W - 0.95, D - 0.95, 0.75), 0.02), interior, g, 0, 0.18, 0, false);
    // rejilla de admisión en panal bajo cada ventilador
    const panal = new THREE.MeshStandardMaterial({ map: texturaPanal(), transparent: true, roughness: 0.8, metalness: 0.3 });
    for (const x of [-11.5, 11.5]) malla(new THREE.CircleGeometry(3.3, 48), panal, g, x, 0.205, -6.4, false).rotation.x = -Math.PI / 2;
    // torretas de los tornillos
    const laton = mat.metal(0xb48a4a, 0.35);
    for (const [x, z] of [[-16.4, -10.8], [16.4, -10.8], [-16.4, 10.8], [16.4, 10.8], [-6.5, 1.2], [6.5, 1.2], [0, -11.3], [0, 11.3]]) {
      malla(new THREE.CylinderGeometry(0.32, 0.36, 0.55, 20), interior, g, x, 0.47, z);
      malla(new THREE.CylinderGeometry(0.16, 0.16, 0.02, 16), laton, g, x, 0.755, z, false);
    }
    // rejillas de salida de aire en el borde trasero, con los puertos al centro
    const ranura = mat.plastico(0x050608, 0.9);
    const ranuras = [];
    for (const lado of [-1, 1]) for (let k = 0; k < 30; k++) ranuras.push([lado * (6.6 + k * 0.33), 0.5, -D / 2 + 0.1]);
    lote(new THREE.BoxGeometry(0.17, 0.48, 0.06), ranura, g, ranuras);
    const lateral = [];
    for (const lado of [-1, 1]) for (let k = 0; k < 16; k++) lateral.push([lado * (W / 2 - 0.1), 0.52, -10.6 + k * 0.33, Math.PI / 2]);
    lote(new THREE.BoxGeometry(0.17, 0.4, 0.06), ranura, g, lateral);
    // puertos: traseros (corriente, HDMI, RJ45, USB-C) y laterales (USB-A, USB-C, audio)
    const boca = mat.plastico(0x07080a, 0.85);
    const lengua = mat.plastico(0x2c3038, 0.5);
    const puerto = (x, y, z, w, h, girar, lenguaH = 0) => {
      const p = malla(new RoundedBoxGeometry(w, h, 0.08, 2, Math.min(h, w) * 0.3), boca, g, x, y, z, false);
      if (girar) p.rotation.y = Math.PI / 2;
      if (lenguaH) { const l = malla(new THREE.BoxGeometry(w * 0.7, lenguaH, 0.09), lengua, g, x, y + h * 0.12, z, false); if (girar) l.rotation.y = Math.PI / 2; }
    };
    puerto(-4.6, 0.5, -D / 2 + 0.1, 0.85, 0.32, false);
    puerto(-2.4, 0.5, -D / 2 + 0.1, 1.45, 0.48, false, 0.12);
    puerto(0.2, 0.52, -D / 2 + 0.1, 1.55, 0.6, false, 0.18);
    puerto(2.6, 0.5, -D / 2 + 0.1, 0.85, 0.3, false);
    puerto(4.4, 0.5, -D / 2 + 0.1, 0.85, 0.3, false);
    for (const [z, w, h, l] of [[-3.5, 1.3, 0.48, 0.13], [-1.6, 1.3, 0.48, 0.13], [0.3, 0.85, 0.3, 0]]) puerto(-W / 2 + 0.1, 0.5, z, w, h, true, l);
    for (const [z, w, h, l] of [[-3.5, 1.3, 0.48, 0.13], [-1.6, 0.85, 0.3, 0], [0.2, 0.42, 0.42, 0]]) puerto(W / 2 - 0.1, 0.5, z, w, h, true, l);
    // barra de luz en el borde frontal (toque RGB con la paleta de la marca)
    const barra = new THREE.MeshBasicMaterial({ map: texturaBarraLuz(), toneMapped: false });
    malla(new THREE.PlaneGeometry(22, 0.07), barra, g, 0, 0.16, D / 2 - 0.115, false);
    // patas de goma
    const goma = mat.plastico(0x0a0a0c, 0.95);
    for (const z of [-10.4, 10.4]) malla(new RoundedBoxGeometry(28, 0.12, 0.9, 2, 0.05), goma, g, 0, 0.0, z);
    registrar('chasis');
  }

  // 5 · Batería: cuatro celdas de polímero de litio, marco, placa de protección y cable
  {
    const g = parte('bateria', new THREE.Vector3(0, 0.2, 6.4), new THREE.Vector3(-1.2, 4.4, 8.2));
    const marco = mat.plastico(0x15171b, 0.55);
    malla(losa(forma(28.4, 8.8, 0.4), 0.1, 0.03), marco, g);
    for (const x of [-14.1, 14.1]) malla(new THREE.BoxGeometry(0.2, 0.45, 8.6), marco, g, x, 0.25, 0);
    const funda = new THREE.MeshPhysicalMaterial({ color: 0x24272d, metalness: 0.55, roughness: 0.32, clearcoat: 0.6, clearcoatRoughness: 0.25 });
    for (let i = 0; i < 4; i++) malla(new RoundedBoxGeometry(6.6, 0.42, 7.5, 3, 0.16), funda, g, -10.35 + i * 6.9, 0.31, 0.45);
    const etiquetaMat = new THREE.MeshStandardMaterial({ map: texturaEtiqueta(), roughness: 0.55 });
    malla(new THREE.PlaneGeometry(12.6, 4.6), etiquetaMat, g, 0, 0.525, 0.6, false).rotation.x = -Math.PI / 2;
    // placa de protección (BMS) a lo largo del borde trasero
    const pcbMat = new THREE.MeshStandardMaterial({ color: 0x0f3a2a, roughness: 0.5, metalness: 0.2 });
    malla(new THREE.BoxGeometry(24, 0.08, 0.7), pcbMat, g, 0, 0.18, -3.75);
    const ci = mat.plastico(0x0b0c0e, 0.4);
    lote(new THREE.BoxGeometry(0.5, 0.08, 0.4), ci, g, Array.from({ length: 9 }, (_, k) => [-10 + k * 2.5, 0.26, -3.75]));
    const cable = mat.plastico(0x0d0e10, 0.6);
    malla(new THREE.BoxGeometry(1.6, 0.04, 2.6), cable, g, -1.5, 0.24, -5.2, false);
    malla(new THREE.BoxGeometry(1.8, 0.18, 0.5), mat.plastico(0xe8e1d0, 0.6), g, -1.5, 0.27, -6.4);
    registrar('bateria');
  }

  // 4 · Placa base: CPU, GPU con su memoria, VRM, RAM SO-DIMM, SSD M.2 y puertos
  {
    const g = parte('placa', new THREE.Vector3(0, 0.2, -5.6), new THREE.Vector3(-2.4, 8.6, -7.4), new THREE.Vector3(0, 0.6, 0));
    const contorno = forma(33, 10.4, 0.3);
    for (const x of [-11.5, 11.5]) contorno.holes.push(circulo(x, -0.8, 3.75));   // huecos de los ventiladores
    const pcbTex = texturaPCB();
    pcbTex.repeat.set(1 / 33, 1 / 10.4);
    pcbTex.offset.set(0.5, 0.5);
    const pcb = new THREE.MeshStandardMaterial({ color: 0x9aa6a0, map: pcbTex, metalness: 0.25, roughness: 0.45 });
    malla(losa(contorno, 0.12), pcb, g, 0, 0.04, 0);
    const top = 0.16;
    const sustrato = new THREE.MeshStandardMaterial({ color: 0x1d4a37, roughness: 0.45, metalness: 0.2 });
    const procesador = (x, z, sw, sd, dw, dd) => {
      malla(new THREE.BoxGeometry(sw, 0.06, sd), sustrato, g, x, top + 0.03, z);
      malla(new THREE.BoxGeometry(dw, 0.06, dd), mat.silicio(), g, x, top + 0.09, z);
      const smd = [];
      for (let k = 0; k < 10; k++) smd.push([x - sw / 2 + 0.35 + (k % 5) * 0.22, top + 0.08, z + sd / 2 - 0.3 - Math.floor(k / 5) * 0.2]);
      lote(new THREE.BoxGeometry(0.12, 0.05, 0.08), mat.metal(0xb79a62, 0.4), g, smd);
    };
    procesador(-3.5, -0.5, 4.2, 3.6, 1.9, 1.3);          // CPU
    procesador(4.4, -0.5, 4.6, 4.6, 2.5, 2.2);           // GPU
    const chipNegro = new THREE.MeshStandardMaterial({ map: texturaChip('GDDR6'), roughness: 0.42 });
    for (const [x, z] of [[3.2, -3.6], [5.6, -3.6], [3.2, 2.6], [5.6, 2.6]]) malla(new THREE.BoxGeometry(1.4, 0.12, 1.15), chipNegro, g, x, top + 0.06, z);
    // VRM: bobinas grises y MOSFET a la izquierda de la CPU
    const bobina = new THREE.MeshStandardMaterial({ color: 0x6c7078, metalness: 0.6, roughness: 0.45 });
    lote(new RoundedBoxGeometry(0.62, 0.42, 0.62, 2, 0.06), bobina, g, Array.from({ length: 6 }, (_, k) => [-6.8, top + 0.21, -3.4 + k * 0.82]), true);
    lote(new THREE.BoxGeometry(0.45, 0.08, 0.45), mat.plastico(0x0c0d10, 0.4), g, Array.from({ length: 6 }, (_, k) => [-6.0, top + 0.04, -3.4 + k * 0.82]));
    // RAM: dos módulos SO-DIMM en el frente
    const ramPcb = new THREE.MeshStandardMaterial({ color: 0x103b2b, roughness: 0.5, metalness: 0.2 });
    const ramChip = new THREE.MeshStandardMaterial({ map: texturaChip('DDR5'), roughness: 0.42 });
    const zocalo = mat.plastico(0x0c0d10, 0.5);
    const oroMat = mat.oro();
    for (const x of [-11.6, -4.2]) {
      malla(new THREE.BoxGeometry(6.9, 0.32, 0.5), zocalo, g, x, top + 0.16, 3.25);
      malla(new THREE.BoxGeometry(6.8, 0.06, 2.0), ramPcb, g, x, top + 0.3, 4.25);
      malla(new THREE.BoxGeometry(6.4, 0.012, 0.22), oroMat, g, x, top + 0.336, 3.4, false);
      for (let k = 0; k < 4; k++) malla(new THREE.BoxGeometry(1.15, 0.08, 1.0), ramChip, g, x - 2.4 + k * 1.6, top + 0.37, 4.45);
    }
    // SSD M.2 con su etiqueta y tornillo dorado
    malla(new THREE.BoxGeometry(8, 0.06, 2.2), mat.plastico(0x111316, 0.45), g, 8.6, top + 0.08, 4.1);
    malla(new THREE.PlaneGeometry(6.6, 1.9), new THREE.MeshStandardMaterial({ map: texturaSSD(), roughness: 0.5 }), g, 8.4, top + 0.115, 4.1, false).rotation.x = -Math.PI / 2;
    malla(new THREE.CylinderGeometry(0.22, 0.22, 0.1, 16), oroMat, g, 12.75, top + 0.14, 4.1);
    // puertos soldados en el borde trasero
    const acero = mat.metal(0xb9bdc5, 0.3);
    for (const [x, w, h] of [[-4.6, 0.9, 0.34], [-2.4, 1.5, 0.52], [0.2, 1.6, 0.66], [2.6, 0.9, 0.34], [4.4, 0.9, 0.34]]) malla(new RoundedBoxGeometry(w, h, 1.2, 2, 0.08), acero, g, x, top + h / 2, -4.75);
    // pila de la BIOS y conectores de los ventiladores
    malla(new THREE.CylinderGeometry(0.62, 0.62, 0.16, 32), mat.metal(0xd2d5da, 0.2), g, 1.4, top + 0.08, 4.2);
    for (const x of [-7.4, 7.4]) malla(new THREE.BoxGeometry(0.7, 0.22, 0.35), mat.plastico(0xe8e1d0, 0.6), g, x, top + 0.11, -4.6);
    // cientos de componentes SMD repartidos donde hay sitio
    const libres = [];
    const ocupado = (x, z) => Math.hypot(Math.abs(x) - 11.5, z + 0.8) < 3.95
      || (Math.abs(x + 3.5) < 2.4 && Math.abs(z + 0.5) < 2.1) || (Math.abs(x - 4.4) < 2.6 && Math.abs(z + 0.5) < 3.8)
      || (z > 2.9 && (x < -0.4 || (x > 4.4 && x < 13))) || (z < -4.1 && Math.abs(x) < 5.5) || (Math.abs(x + 6.4) < 0.75 && Math.abs(z + 1.3) < 2.6);
    for (let k = 0; k < 1400 && libres.length < 320; k++) {
      const x = (Math.random() - 0.5) * 32, z = (Math.random() - 0.5) * 9.8;
      if (!ocupado(x, z)) libres.push([x, top + 0.025, z, Math.random() < 0.5 ? 0 : Math.PI / 2, 0.6 + Math.random() * 1.4, 1, 0.6 + Math.random() * 0.8]);
    }
    lote(new THREE.BoxGeometry(0.14, 0.05, 0.08), mat.plastico(0x26211a, 0.5), g, libres);
    const anillos = [];
    for (const [x, z] of [[-16, -4.7], [16, -4.7], [-16, 4.7], [16, 4.7], [-0.4, 2.2], [0.8, -2.8]]) anillos.push([x, top + 0.004, z]);
    lote(new THREE.CylinderGeometry(0.34, 0.34, 0.01, 20), oroMat, g, anillos);
    registrar('placa');
  }

  // 3 · Refrigeración: dos turbinas, aletas de cobre, tubos de calor aplanados y placas frías
  const aspas = [];
  {
    const g = parte('refrigeracion', new THREE.Vector3(0, 0.55, -5.6), new THREE.Vector3(-3.6, 12.8, -9.2), new THREE.Vector3(0, 0.6, 0));
    const carcasa = mat.plastico(0x15171b, 0.5);
    const tapaFan = mat.metal(0x22262c, 0.45);
    const aspaMat = mat.plastico(0x2a2e35, 0.38);
    const cubo = new THREE.MeshStandardMaterial({ map: texturaCubo(), metalness: 0.4, roughness: 0.35 });
    const cobre = mat.cobre(0.32);
    for (const lado of [-1, 1]) {
      const cx = lado * 11.5, cz = -0.8;
      // pared en «C» abierta hacia atrás (la salida) y conducto hasta las aletas
      const pared = new THREE.Shape();
      const a0 = THREE.MathUtils.degToRad(130), a1 = THREE.MathUtils.degToRad(50);
      pared.absarc(0, 0, 3.6, a0, a1 + Math.PI * 2, false);
      pared.absarc(0, 0, 3.35, a1 + Math.PI * 2, a0, true);
      const anillo = malla(losa(pared, 0.62), carcasa, g, cx, -0.32, cz);
      anillo.geometry.computeVertexNormals();
      const base = new THREE.Shape(); base.absarc(0, 0, 3.6, 0, Math.PI * 2, false);
      malla(losa(base, 0.05), carcasa, g, cx, -0.35, cz);
      for (const s of [-1, 1]) malla(new THREE.BoxGeometry(0.25, 0.62, 2.2), carcasa, g, cx + s * 2.95, -0.01, cz - 3.75);
      const tapaForma = new THREE.Shape(); tapaForma.absarc(0, 0, 3.6, 0, Math.PI * 2, false);
      tapaForma.holes.push(circulo(0, 0, 2.55));
      malla(losa(tapaForma, 0.05), tapaFan, g, cx, 0.3, cz);
      malla(new THREE.BoxGeometry(6.15, 0.05, 2.1), tapaFan, g, cx, 0.325, cz - 3.85);
      // turbina: cubo con adhesivo y 31 álabes curvos
      const rotor = new THREE.Group();
      rotor.position.set(cx, -0.04, cz);
      g.add(rotor);
      malla(new THREE.CylinderGeometry(1.15, 1.15, 0.5, 40), cubo, rotor, 0, 0, 0);
      malla(new THREE.CylinderGeometry(3.15, 3.15, 0.03, 48), aspaMat, rotor, 0, -0.22, 0);
      const geoAspa = new THREE.BoxGeometry(1.75, 0.46, 0.05);
      for (let k = 0; k < 31; k++) {
        const a = (k / 31) * Math.PI * 2;
        const aspa = malla(geoAspa, aspaMat, rotor, Math.cos(a) * 2.15, 0, Math.sin(a) * 2.15, false);
        aspa.rotation.y = -a + lado * 0.55;
      }
      aspas.push(rotor);
      // bloque de aletas de cobre en la salida
      const aletas = [];
      for (let k = 0; k < 46; k++) aletas.push([cx - 2.8 + k * 0.124, -0.02, cz - 4.9]);
      lote(new THREE.BoxGeometry(0.03, 0.6, 1.05), cobre, g, aletas, true);
    }
    // tres tubos de calor que unen CPU y GPU con los dos bloques de aletas
    const tuboMat = mat.cobre(0.24);
    [-0.55, 0, 0.55].forEach((dz, n) => {
      const curva = new THREE.CatmullRomCurve3([
        new THREE.Vector3(-14.2, 0.0, -5.7 + dz * 0.4), new THREE.Vector3(-8.6, 0.0, -5.7 + dz * 0.4),
        new THREE.Vector3(-6.4, 0.06, -4.3 + dz), new THREE.Vector3(-4.8, 0.1, -1.9 + dz),
        new THREE.Vector3(-3.4, 0.1, -0.5 + dz), new THREE.Vector3(0.5, 0.1, -0.4 + dz * (n === 1 ? 1.6 : 1)),
        new THREE.Vector3(4.4, 0.1, -0.5 + dz), new THREE.Vector3(5.9, 0.1, -2 + dz),
        new THREE.Vector3(7.1, 0.06, -4.3 + dz), new THREE.Vector3(8.6, 0.0, -5.7 + dz * 0.4), new THREE.Vector3(14.2, 0.0, -5.7 + dz * 0.4)
      ]);
      const tubo = malla(new THREE.TubeGeometry(curva, 160, 0.28, 16, false), tuboMat, g);
      tubo.scale.y = 0.42;
    });
    // placas frías niqueladas y brazos de presión con tornillos de resorte
    const niquel = mat.niquel();
    const acero = mat.metal(0x1a1c20, 0.4);
    const tornillo = mat.metal(0xd7dadf, 0.2);
    for (const [x, w, d, brazo] of [[-3.5, 3.0, 2.6, 2.4], [4.4, 3.8, 3.6, 2.9]]) {
      malla(new RoundedBoxGeometry(w, 0.12, d, 2, 0.04), niquel, g, x, -0.02, -0.5);
      for (let k = 0; k < 4; k++) {
        const a = Math.PI / 4 + k * Math.PI / 2;
        const ex = x + Math.cos(a) * brazo, ez = -0.5 + Math.sin(a) * brazo;
        const b = malla(new THREE.BoxGeometry(brazo, 0.05, 0.45), acero, g, x + Math.cos(a) * brazo / 2, 0.2, -0.5 + Math.sin(a) * brazo / 2);
        b.rotation.y = -a;
        malla(new THREE.CylinderGeometry(0.24, 0.24, 0.12, 20), tornillo, g, ex, 0.25, ez);
        malla(new THREE.TorusGeometry(0.17, 0.035, 6, 16), acero, g, ex, 0.1, ez, false).rotation.x = Math.PI / 2;
      }
    }
    registrar('refrigeracion');
  }

  // 2 · Teclado: cubierta de aluminio, teclas sueltas con leyenda retroiluminada y trackpad de vidrio
  {
    const g = parte('teclado', new THREE.Vector3(0, 0.95, 0), new THREE.Vector3(-4.8, 17.2, -5.2));
    const U = 1.68, HOLGURA = 0.3;
    const teclas = distribucionTeclado(U);
    const anchoBloque = 19.4 * U, fondoBloque = 5.84 * U;
    const pozo = { w: anchoBloque + 0.6, d: fondoBloque + 0.6, cz: -5.2 };
    const pad = { w: 12.6, d: 7.8, cz: 6.1 };
    const cubierta = forma(W - 0.24, D - 0.24, 1.1);
    cubierta.holes.push(hueco(0, pozo.cz, pozo.w, pozo.d, 0.45), hueco(0, pad.cz, pad.w, pad.d, 0.7));
    malla(losa(cubierta, 0.3, 0.07), mat.aluminio(0x2d3138, 0.48), g);
    // fondo del teclado: placa que se ilumina entre las teclas
    const brillo = new THREE.MeshStandardMaterial({ color: 0x0b0c0f, emissive: 0xffffff, emissiveMap: texturaRetro(), emissiveIntensity: 0.2, roughness: 0.9 });
    malla(new THREE.PlaneGeometry(pozo.w, pozo.d), brillo, g, 0, 0.04, pozo.cz, false).rotation.x = -Math.PI / 2;
    // teclas: una malla por tecla, con el mismo radio de borde sea cual sea su ancho
    const capMat = new THREE.MeshPhysicalMaterial({ color: 0x14161b, roughness: 0.62, metalness: 0.05, sheen: 0.3, sheenColor: 0x30343c });
    const geos = new Map();
    const x0 = -anchoBloque / 2, z0 = pozo.cz - fondoBloque / 2;
    for (const t of teclas) {
      const w = t.u * U - HOLGURA, d = t.h * U - HOLGURA;
      const clave = `${w.toFixed(2)}x${d.toFixed(2)}`;
      if (!geos.has(clave)) geos.set(clave, new RoundedBoxGeometry(w, 0.2, d, 3, 0.09));
      malla(geos.get(clave), capMat, g, x0 + (t.x + t.u / 2) * U, 0.17, z0 + (t.z + t.h / 2) * U, false);
    }
    // leyendas impresas sobre las teclas (las WASD en dorado)
    const leyendaTex = texturaLeyendas(teclas, U, anchoBloque, fondoBloque);
    const leyenda = new THREE.MeshStandardMaterial({ map: leyendaTex, emissiveMap: leyendaTex, emissive: 0xffffff, emissiveIntensity: 0.9, transparent: true, depthWrite: false, roughness: 0.6 });
    malla(new THREE.PlaneGeometry(anchoBloque, fondoBloque), leyenda, g, 0, 0.273, pozo.cz, false).rotation.x = -Math.PI / 2;
    // trackpad de vidrio con bisel dorado
    malla(new RoundedBoxGeometry(pad.w - 0.12, 0.08, pad.d - 0.12, 2, 0.04), mat.vidrio(0x14161b), g, 0, 0.24, pad.cz);
    const bisel = forma(pad.w + 0.1, pad.d + 0.1, 0.75, pad.cz);
    bisel.holes.push(hueco(0, pad.cz, pad.w - 0.1, pad.d - 0.1, 0.65));
    malla(losa(bisel, 0.02), mat.oro(), g, 0, 0.282, 0, false);
    // rejilla de altavoz/ventilación bajo la bisagra y botón de encendido
    const rejilla = new THREE.MeshStandardMaterial({ map: texturaRejilla(), transparent: true, roughness: 0.6, metalness: 0.4 });
    malla(new THREE.PlaneGeometry(27, 0.7), rejilla, g, -1.2, 0.302, -11.1, false).rotation.x = -Math.PI / 2;
    malla(new RoundedBoxGeometry(1.2, 0.08, 0.6, 2, 0.06), new THREE.MeshStandardMaterial({ color: 0x14161b, emissive: 0xf2c14e, emissiveIntensity: 0.25, roughness: 0.5 }), g, 15.6, 0.29, -11.1, false);
    registrar('teclado');
    partes.teclado.brillos = [[brillo, 0.2], [leyenda, 0.9]];
  }

  // 1 · Pantalla: tapa de aluminio, bisagra, marcos finos de vidrio, cámara y panel IPS
  let tapa;
  {
    const g = parte('pantalla', new THREE.Vector3(0, 1.25, -D / 2 + 0.45), new THREE.Vector3(-6, 20.6, -D / 2 - 8), new THREE.Vector3(0, 0, 0));
    tapa = new THREE.Group();                            // pivote en la bisagra
    g.add(tapa);
    const L = 23.9, z0 = 0.45, cz = z0 + L / 2;
    malla(losa(forma(W - 0.24, L, 1.0, cz), 0.48, 0.1), mat.aluminio(0x2a2e35, 0.46), tapa);
    // cara frontal: vidrio negro de borde a borde, panel con marcos de 5 mm, mentón y cámara
    malla(new THREE.PlaneGeometry(W - 0.7, L - 0.5), mat.vidrio(), tapa, 0, -0.01, cz, false).rotation.x = Math.PI / 2;
    const ment = 1.6, arriba = 0.8, lado = 0.55;
    const imagen = texturaPantalla();
    const pantalla = new THREE.MeshPhysicalMaterial({
      color: 0x000000, emissive: 0xffffff, emissiveMap: imagen, emissiveIntensity: 1.1,
      roughness: 0.12, metalness: 0, clearcoat: 0.5, clearcoatRoughness: 0.08, envMap: entorno, envMapIntensity: 0.3
    });
    const altoPanel = L - ment - arriba - 0.25;
    malla(new THREE.PlaneGeometry(W - 0.7 - 2 * lado, altoPanel), pantalla, tapa, 0, -0.035, z0 + 0.25 + ment + altoPanel / 2, false).rotation.x = Math.PI / 2;
    const marca = new THREE.MeshBasicMaterial({ map: texturaMarca(), transparent: true, depthWrite: false });
    malla(new THREE.PlaneGeometry(4, 0.5), marca, tapa, 0, -0.035, z0 + 0.25 + ment / 2, false).rotation.x = Math.PI / 2;
    malla(new THREE.CircleGeometry(0.16, 24), mat.vidrio(0x1b2235), tapa, 0, -0.01, z0 + L - arriba / 2 - 0.1, false).rotation.x = Math.PI / 2;
    malla(new THREE.CircleGeometry(0.05, 12), new THREE.MeshBasicMaterial({ color: 0x0d1424 }), tapa, 0, -0.012, z0 + L - arriba / 2 - 0.1, false).rotation.x = Math.PI / 2;
    // bisagra: barril central y dos tapas cromadas
    const barril = mat.aluminio(0x24272d, 0.35);
    malla(new THREE.CylinderGeometry(0.33, 0.33, W - 9, 32), barril, g, 0, 0.1, 0.05).rotation.z = Math.PI / 2;
    for (const s of [-1, 1]) malla(new THREE.CylinderGeometry(0.35, 0.35, 0.14, 32), mat.metal(0x6d727a, 0.3), g, s * (W - 9) / 2, 0.1, 0.05).rotation.z = Math.PI / 2;
    // emblema dorado en la tapa (el chevrón de GameLab)
    const chevron = new THREE.Shape();
    chevron.moveTo(-2, -1.5); chevron.lineTo(0, 1.8); chevron.lineTo(2, -1.5); chevron.lineTo(1.25, -1.5); chevron.lineTo(0, 0.55); chevron.lineTo(-1.25, -1.5); chevron.closePath();
    malla(losa(chevron, 0.03), mat.oro(), tapa, 0, 0.48, cz + 1, false);
    registrar('pantalla');
    partes.pantalla.panel = pantalla;
  }

  // ------------------------------------------------------------ distribución del teclado
  // Unidades de tecla (u): bloque principal de 15 u, hueco de 0,4 u y teclado numérico de 4 u.
  function distribucionTeclado() {
    const t = [];
    const fila = (z, h, lista, x = 0) => { for (const [l, u, alto] of lista) { if (l !== null) t.push({ l, x, z, u, h: alto || h }); x += u; } };
    const r = k => 0.84 + (k - 1);
    fila(0, 0.72, [['Esc', 1], ...Array.from({ length: 12 }, (_, i) => [`F${i + 1}`, 1]), ['Ins', 1], ['Supr', 1], [null, 0.4], ['Inicio', 1], ['RePág', 1], ['AvPág', 1], ['Fin', 1]]);
    fila(r(1), 1, [['º', 1], ...'1234567890'.split('').map(c => [c, 1]), ["'", 1], ['¡', 1], ['⟵', 2], [null, 0.4], ['Num', 1], ['/', 1], ['*', 1], ['−', 1]]);
    fila(r(2), 1, [['⇥', 1.5], ...'QWERTYUIOP'.split('').map(c => [c, 1]), ['`', 1], ['+', 1], ['Ç', 1.5], [null, 0.4], ['7', 1], ['8', 1], ['9', 1], ['+', 1, 2]]);
    fila(r(3), 1, [['Bloq', 1.75], ...'ASDFGHJKLÑ'.split('').map(c => [c, 1]), ['´', 1], ['Intro', 2.25], [null, 0.4], ['4', 1], ['5', 1], ['6', 1]]);
    fila(r(4), 1, [['⇧', 2.25], ...'ZXCVBNM,.-'.split('').map(c => [c, 1]), ['⇧', 1.75], ['↑', 1], [null, 0.4], ['1', 1], ['2', 1], ['3', 1], ['⏎', 1, 2]]);
    fila(r(5), 1, [['Ctrl', 1], ['Fn', 1], ['⊞', 1], ['Alt', 1], ['', 6], ['AltGr', 1], ['Ctrl', 1], ['←', 1], ['↓', 1], ['→', 1], [null, 0.4], ['0', 2], [',', 1]]);
    return t;
  }

  // ------------------------------------------------------------ texturas procedurales
  function lienzo(w, h, dibujar, color = true) {
    const c = document.createElement('canvas'); c.width = w; c.height = h;
    const ctx = c.getContext('2d');
    dibujar(ctx, w, h);
    const t = new THREE.CanvasTexture(c);
    if (color) t.colorSpace = THREE.SRGBColorSpace;
    t.anisotropy = renderer.capabilities.getMaxAnisotropy();
    // Las que llevan texto se redibujan cuando cargan las fuentes de la página.
    document.fonts?.ready.then(() => { ctx.clearRect(0, 0, w, h); dibujar(ctx, w, h); t.needsUpdate = true; });
    return t;
  }
  function rnd(seed) { return () => (seed = (seed * 16807) % 2147483647) / 2147483647; }
  function texturaCepillado() {
    const t = lienzo(512, 512, (x, w, h) => {
      const r = rnd(7);
      x.fillStyle = '#9a9a9a'; x.fillRect(0, 0, w, h);
      for (let i = 0; i < 5000; i++) {
        const v = 130 + r() * 50 | 0;
        x.fillStyle = `rgba(${v},${v},${v},${0.12 + r() * 0.12})`;
        x.fillRect(r() * w - 60, r() * h, 60 + r() * 260, 1);
      }
    }, false);
    t.wrapS = t.wrapT = THREE.RepeatWrapping;
    t.repeat.set(0.12, 0.12);                           // las UV de las extrusiones van en cm
    return t;
  }
  function texturaContacto() {
    return lienzo(256, 256, (x, w, h) => {
      const g = x.createRadialGradient(w / 2, h / 2, 10, w / 2, h / 2, w / 2);
      g.addColorStop(0, 'rgba(0,0,0,.75)'); g.addColorStop(0.55, 'rgba(0,0,0,.35)'); g.addColorStop(1, 'rgba(0,0,0,0)');
      x.fillStyle = g; x.fillRect(0, 0, w, h);
    });
  }
  function texturaPanal() {
    return lienzo(256, 256, (x, w, h) => {
      x.fillStyle = '#2a2e35';
      x.beginPath(); x.arc(w / 2, h / 2, w / 2, 0, Math.PI * 2); x.fill();
      x.globalCompositeOperation = 'destination-out';
      const s = 9;
      for (let fy = 0; fy < h / (s * 1.5) + 1; fy++) for (let fx = 0; fx < w / (s * 1.74) + 1; fx++) {
        const cx = fx * s * 1.74 + (fy % 2) * s * 0.87, cy = fy * s * 1.5;
        x.beginPath();
        for (let k = 0; k < 6; k++) { const a = Math.PI / 6 + k * Math.PI / 3; x.lineTo(cx + Math.cos(a) * s * 0.8, cy + Math.sin(a) * s * 0.8); }
        x.fill();
      }
    });
  }
  function texturaBarraLuz() {
    return lienzo(512, 8, (x, w, h) => {
      const g = x.createLinearGradient(0, 0, w, 0);
      g.addColorStop(0, 'rgba(242,193,78,0)'); g.addColorStop(0.15, '#f2c14e'); g.addColorStop(0.5, '#ffe6a8');
      g.addColorStop(0.82, '#c77dff'); g.addColorStop(1, 'rgba(120,140,255,0)');
      x.fillStyle = g; x.fillRect(0, 0, w, h);
    });
  }
  function texturaRetro() {
    return lienzo(512, 64, (x, w, h) => {
      const g = x.createLinearGradient(0, 0, w, 0);
      g.addColorStop(0, '#d9932f'); g.addColorStop(0.45, '#f2c14e'); g.addColorStop(0.75, '#ffd98c'); g.addColorStop(1, '#b77de0');
      x.fillStyle = g; x.fillRect(0, 0, w, h);
    });
  }
  function texturaLeyendas(teclas, U, ancho, fondo) {
    const px = 64;
    return lienzo(Math.round(ancho * px), Math.round(fondo * px), (x) => {
      x.textAlign = 'center'; x.textBaseline = 'middle';
      for (const t of teclas) {
        if (!t.l) continue;
        const cx = (t.x + t.u / 2) * U * px, cy = (t.z + t.h / 2) * U * px;
        const corta = t.l.length === 1;
        const dorada = 'WASD'.includes(t.l) && corta;
        x.fillStyle = dorada ? '#f2c14e' : '#f4ead5';
        x.font = `${corta ? 600 : 500} ${corta ? 0.42 * px : (t.l.length > 3 ? 0.22 : 0.26) * px}px Inter, Arial, sans-serif`;
        if (corta && /[A-ZÑÇ]/.test(t.l)) x.fillText(t.l, cx - t.u * U * px * 0.2, cy - 0.22 * px);
        else x.fillText(t.l, cx, cy);
      }
    });
  }
  function texturaRejilla() {
    return lienzo(1024, 28, (x, w, h) => {
      x.fillStyle = '#07080a';
      for (let i = 0; i < 150; i++) for (let j = 0; j < 2; j++) { x.beginPath(); x.arc(6 + i * 6.8 + j * 3.4, 8 + j * 12, 2.2, 0, Math.PI * 2); x.fill(); }
    });
  }
  function texturaPantalla() {
    return lienzo(1600, 1000, (x, w, h) => {
      const r = rnd(11);
      const cielo = x.createLinearGradient(0, 0, 0, h);
      cielo.addColorStop(0, '#060a16'); cielo.addColorStop(0.4, '#0f172a'); cielo.addColorStop(0.62, '#2b2140'); cielo.addColorStop(0.78, '#a8702c'); cielo.addColorStop(1, '#0c1222');
      x.fillStyle = cielo; x.fillRect(0, 0, w, h);
      for (let i = 0; i < 260; i++) { x.fillStyle = `rgba(245,239,225,${r() * 0.7})`; x.fillRect(r() * w, r() * h * 0.55, 1.6, 1.6); }
      const sol = x.createRadialGradient(w * 0.64, h * 0.7, 10, w * 0.64, h * 0.7, w * 0.42);
      sol.addColorStop(0, 'rgba(255,226,150,.95)'); sol.addColorStop(0.12, 'rgba(242,193,78,.55)'); sol.addColorStop(1, 'rgba(242,193,78,0)');
      x.fillStyle = sol; x.fillRect(0, 0, w, h);
      const montes = (base, amp, color, borde) => {
        x.beginPath(); x.moveTo(0, h);
        let y = base;
        for (let px = 0; px <= w; px += 20) { y += (r() - 0.5) * amp; y = Math.min(base + amp * 2, Math.max(base - amp * 2.5, y)); x.lineTo(px, y); }
        x.lineTo(w, h); x.closePath(); x.fillStyle = color; x.fill();
        if (borde) { x.strokeStyle = borde; x.lineWidth = 2; x.stroke(); }
      };
      montes(h * 0.68, 26, '#1b2442', 'rgba(242,193,78,.35)');
      montes(h * 0.76, 30, '#121a33', 'rgba(242,193,78,.2)');
      montes(h * 0.86, 22, '#0a1021');
      x.fillStyle = 'rgba(245,239,225,.95)'; x.font = '700 64px Rajdhani, Inter, sans-serif'; x.fillText('GameLab', 80, 140);
      x.fillStyle = 'rgba(245,239,225,.6)'; x.font = '500 26px Inter, sans-serif'; x.fillText('Next level hardware', 82, 180);
      x.fillStyle = 'rgba(242,193,78,.9)'; x.fillRect(82, 200, 60, 3);
      // widget de rendimiento
      x.fillStyle = 'rgba(10,15,30,.55)'; x.beginPath(); x.roundRect(w - 380, 70, 300, 150, 18); x.fill();
      x.fillStyle = 'rgba(245,239,225,.7)'; x.font = '500 22px Inter, sans-serif'; x.fillText('GPU · 165 Hz', w - 350, 115);
      x.fillStyle = '#f2c14e'; x.font = '700 54px Rajdhani, Inter, sans-serif'; x.fillText('240 FPS', w - 352, 180);
      // barra de tareas
      x.fillStyle = 'rgba(8,12,24,.78)'; x.fillRect(0, h - 60, w, 60);
      for (let i = 0; i < 7; i++) {
        x.fillStyle = i === 0 ? '#f2c14e' : i === 3 ? '#5b8def' : 'rgba(245,239,225,.55)';
        x.beginPath(); x.roundRect(w / 2 - 150 + i * 44, h - 46, 32, 32, 8); x.fill();
      }
      x.fillStyle = 'rgba(245,239,225,.8)'; x.font = '500 22px Inter, sans-serif'; x.fillText('09:41', w - 100, h - 22);
    });
  }
  function texturaMarca() {
    return lienzo(512, 64, (x, w, h) => {
      x.fillStyle = 'rgba(245,239,225,.55)'; x.font = '700 40px Rajdhani, Inter, sans-serif';
      x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('G A M E L A B', w / 2, h / 2 + 2);
    });
  }
  function texturaCubo() {
    return lienzo(256, 256, (x, w, h) => {
      x.fillStyle = '#1a1c21'; x.fillRect(0, 0, w, h);
      x.fillStyle = '#f2c14e'; x.beginPath(); x.arc(w / 2, h / 2, w * 0.36, 0, Math.PI * 2); x.fill();
      x.fillStyle = '#131d35'; x.font = '700 40px Rajdhani, Inter, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle';
      x.fillText('GL', w / 2, h / 2 + 2);
    });
  }
  function texturaChip(texto) {
    return lienzo(128, 104, (x, w, h) => {
      x.fillStyle = '#121316'; x.fillRect(0, 0, w, h);
      x.fillStyle = 'rgba(220,220,220,.55)'; x.font = '600 20px Inter, sans-serif'; x.fillText(texto, 12, 42);
      x.font = '500 14px Inter, sans-serif'; x.fillText('16Gb 7000', 12, 66);
      x.beginPath(); x.arc(16, 86, 5, 0, Math.PI * 2); x.fill();
    });
  }
  function texturaSSD() {
    return lienzo(512, 148, (x, w, h) => {
      x.fillStyle = '#1b1d22'; x.fillRect(0, 0, w, h);
      x.fillStyle = '#f2c14e'; x.fillRect(0, 0, 12, h);
      x.fillStyle = '#f4ead5'; x.font = '700 40px Rajdhani, Inter, sans-serif'; x.fillText('GameLab NVMe', 34, 58);
      x.fillStyle = 'rgba(244,234,213,.65)'; x.font = '500 24px Inter, sans-serif'; x.fillText('PCIe 4.0 · 1 TB · M.2 2280', 36, 102);
    });
  }
  function texturaPCB() {
    const t = lienzo(2048, 640, (x, w, h) => {
      const r = rnd(3);
      x.fillStyle = '#0b231a'; x.fillRect(0, 0, w, h);
      // buses de pistas paralelas con quiebres a 45°
      x.lineCap = 'round';
      for (let b = 0; b < 46; b++) {
        const n = 3 + (r() * 8 | 0), sep = 5;
        let px = r() * w, py = r() * h;
        const tramos = [[(r() < 0.5 ? -1 : 1) * (60 + r() * 260), 0], [0, 0], [(r() - 0.5) * 300, 0]];
        tramos[1] = [(r() < 0.5 ? -1 : 1) * (30 + r() * 80), 0];
        tramos[1][1] = Math.abs(tramos[1][0]) * (r() < 0.5 ? -1 : 1);
        x.strokeStyle = `rgba(${150 + r() * 40 | 0},${130 + r() * 30 | 0},80,${0.22 + r() * 0.15})`; x.lineWidth = 2;
        for (let k = 0; k < n; k++) {
          let cx = px, cy = py + k * sep;
          x.beginPath(); x.moveTo(cx, cy);
          for (const [dx, dy] of tramos) { cx += dx; cy += dy; x.lineTo(cx, cy); }
          x.stroke();
          x.fillStyle = 'rgba(214,170,80,.8)'; x.beginPath(); x.arc(cx, cy, 3, 0, Math.PI * 2); x.fill();
        }
      }
      // vías y rotulación serigrafiada
      for (let i = 0; i < 500; i++) { x.fillStyle = 'rgba(214,170,80,.55)'; x.beginPath(); x.arc(r() * w, r() * h, 1.6 + r() * 1.5, 0, Math.PI * 2); x.fill(); }
      x.strokeStyle = 'rgba(235,235,225,.35)'; x.lineWidth = 1.5;
      x.fillStyle = 'rgba(235,235,225,.45)'; x.font = '500 13px Inter, sans-serif';
      for (let i = 0; i < 90; i++) {
        const px = r() * w, py = r() * h;
        x.strokeRect(px, py, 14 + r() * 30, 8 + r() * 16);
        x.fillText(`${'CRLUQ'[r() * 5 | 0]}${100 + (r() * 900 | 0)}`, px, py - 3);
      }
      x.fillStyle = 'rgba(235,235,225,.5)'; x.font = '700 22px Inter, sans-serif'; x.fillText('GL-16 MB REV 2.1', w * 0.45, h - 26);
    });
    return t;
  }
  function texturaEtiqueta() {
    return lienzo(1024, 374, (x, w, h) => {
      x.fillStyle = '#ece6d6'; x.fillRect(0, 0, w, h);
      x.fillStyle = '#131d35'; x.fillRect(0, 0, w, 70);
      x.fillStyle = '#f2c14e'; x.font = '700 46px Rajdhani, Inter, sans-serif'; x.fillText('GAMELAB · BATERÍA', 30, 50);
      x.fillStyle = '#17130b'; x.font = '600 38px Inter, sans-serif'; x.fillText('Li-ion polímero · 90 Wh', 30, 140);
      x.font = '500 30px Inter, sans-serif'; x.fillText('15,48 V ⎓ 5845 mAh · 4S1P', 30, 192);
      x.fillStyle = 'rgba(23,19,11,.6)'; x.font = '500 22px Inter, sans-serif';
      x.fillText('No perforar · No exponer al fuego · Reciclar', 30, 250);
      for (let i = 0; i < 46; i++) { x.fillStyle = '#17130b'; x.fillRect(30 + i * 9, 286, i % 3 ? 3 : 5, 60); }
      x.strokeStyle = '#17130b'; x.lineWidth = 4;
      for (let i = 0; i < 3; i++) { x.beginPath(); x.arc(w - 330 + i * 110, 300, 38, 0, Math.PI * 2); x.stroke(); }
    });
  }

  // ------------------------------------------------------------ estado y animación
  const NOMBRES = { pantalla: 'Pantalla', teclado: 'Teclado', refrigeracion: 'Refrigeración', placa: 'Procesador y gráficos', bateria: 'Batería', chasis: 'Chasis' };
  let objetivo = seccion.estado || { p: 0, abrir: 0, i: -1, partes: Object.keys(NOMBRES), angosto: innerWidth < 760, reducido: false };
  const actual = { llegada: 0, tapa: 0, abrir: 0, foco: -1 };
  const vista = new THREE.Vector3(), mirar = new THREE.Vector3(), tmp = new THREE.Vector3();
  const suave = t => t * t * (3 - 2 * t);
  const clamp01 = v => Math.min(1, Math.max(0, v));

  seccion.addEventListener('anatomia:progreso', e => { objetivo = e.detail; });

  function tamano() {
    const r = escena3d.getBoundingClientRect();
    const w = Math.max(1, r.width), h = Math.max(1, r.height);
    renderer.setSize(w, h, false);
    camara.aspect = w / h;
    camara.updateProjectionMatrix();
  }
  new ResizeObserver(tamano).observe(escena3d);
  tamano();

  let visible = false;
  new IntersectionObserver(([e]) => { visible = e.isIntersecting; if (visible) bucle(); }, { rootMargin: '200px' }).observe(seccion);

  const reloj = new THREE.Clock();
  let corriendo = false;
  function bucle() {
    if (corriendo) return;
    corriendo = true;
    const paso = () => {
      if (!visible) { corriendo = false; return; }
      cuadro(Math.min(0.05, reloj.getDelta()));
      requestAnimationFrame(paso);
    };
    requestAnimationFrame(paso);
  }

  function cuadro(dt, dibujar = true) {
    const o = objetivo, k = o.reducido ? 1 : 1 - Math.pow(0.0025, dt);   // amortiguación independiente de los fps
    // Fases: 0–0.08 llega girando, 0.08–0.16 abre la tapa, luego «abrir» separa las capas.
    const llegada = o.reducido ? 1 : suave(clamp01(o.p / 0.08));
    const tapaAbierta = o.reducido ? 1 : suave(clamp01((o.p - 0.06) / 0.1));
    actual.llegada += (llegada - actual.llegada) * k;
    actual.tapa += (tapaAbierta - actual.tapa) * k;
    actual.abrir += (suave(clamp01((o.abrir - 0.45) / 0.55)) - actual.abrir) * k;

    tapa.rotation.x = -THREE.MathUtils.degToRad(115) * actual.tapa;
    laptop.rotation.y = THREE.MathUtils.lerp(-0.9, -0.42, actual.llegada) + actual.abrir * 0.12;
    contacto.material.opacity = 0.85 * (1 - actual.abrir * 0.6);

    const foco = o.i >= 0 ? o.partes[o.i] : null;
    for (const [id, pz] of Object.entries(partes)) {
      tmp.lerpVectors(pz.base, pz.explotado, actual.abrir);
      pz.grupo.position.lerp(tmp, k);
      const destino = !foco || foco === id ? 1 : 0.14;
      pz.materiales.forEach(m => {
        m.opacity += (m.userData.opacidad * destino - m.opacity) * k;
        // Solo es transparente mientras se atenúa: así las piezas opacas se ordenan bien.
        const transparente = m.userData.transparente || m.opacity < 0.995;
        if (m.transparent !== transparente) { m.transparent = transparente; m.needsUpdate = true; }
        m.depthWrite = m.userData.transparente ? false : m.opacity > 0.6;
      });
    }
    const luzTeclado = (foco === 'teclado' ? 1.8 : 1) * (0.3 + 0.7 * actual.tapa);
    partes.teclado.brillos.forEach(([m, base]) => { m.emissiveIntensity += (base * luzTeclado - m.emissiveIntensity) * k; });
    partes.pantalla.panel.emissiveIntensity += ((foco === 'pantalla' ? 1.5 : 1.1) * actual.tapa - partes.pantalla.panel.emissiveIntensity) * k;
    const velocidad = o.reducido ? 0 : (foco === 'refrigeracion' ? 14 : 2.2);
    aspas.forEach((a, n) => { a.rotation.y += (n ? -1 : 1) * velocidad * dt; });

    // Cámara: plano general que se aleja al separar y se acerca a la pieza activa.
    const angosto = o.angosto;
    const ajuste = Math.max(1, 1.45 / camara.aspect);  // en lienzos altos la cámara se aleja
    const lejos = ((angosto ? 84 : 70) + actual.abrir * (angosto ? 34 : 36)) * ajuste;
    const pzFoco = foco ? partes[foco] : null;
    mirar.set(0, 4 + actual.abrir * 7.5, 0);
    if (pzFoco) mirar.lerp(tmp.copy(pzFoco.grupo.position).add(pzFoco.foco), 0.45);
    vista.set(lejos * 0.62, lejos * 0.55 + 4, lejos * 0.75);
    if (pzFoco) vista.multiplyScalar(0.86);
    if (!camara.userData.listo) { camara.position.copy(vista); camara.userData.mirada = mirar.clone(); camara.userData.listo = true; }
    camara.position.lerp(vista, k * 0.6);
    camara.userData.mirada.lerp(mirar, k * 0.6);
    camara.lookAt(camara.userData.mirada);

    if (!dibujar) return;
    renderer.render(scene, camara);

    // Etiqueta HTML junto a la pieza activa (solo escritorio).
    if (pzFoco && !angosto) {
      tmp.copy(pzFoco.grupo.position).add(pzFoco.foco).add({ x: W / 2 + 1, y: 0.5, z: 0 });
      laptop.localToWorld(tmp);
      tmp.project(camara);
      const r = renderer.domElement.getBoundingClientRect();
      etiqueta.textContent = NOMBRES[foco];
      etiqueta.style.transform = `translate(${(tmp.x * 0.5 + 0.5) * r.width}px, ${(-tmp.y * 0.5 + 0.5) * r.height}px)`;
      etiqueta.classList.add('is-visible');
    } else etiqueta.classList.remove('is-visible');
  }

  // Acceso para pruebas manuales desde la consola (avanzar la animación y capturarla).
  seccion.anatomia3d = { cuadro, renderer };
  bucle();
}
