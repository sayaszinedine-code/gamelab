/* ============================================================
   GameLab · Puntuación de laptops (0–10)
   Implementa el documento "Criterios de comparación de laptops":
   - Rangos FIJOS de referencia (piso → 0, techo → 10): la nota de una laptop
     ya no cambia cuando se agregan o quitan otras del catálogo.
   - Niveles de CPU y GPU para todo el catálogo (no solo RTX).
   - Autonomía estimada en horas (Wh / consumo típico de su clase).
   - Pesos por perfil + requisitos mínimos (F = 0,6 si falla alguno).
   Expone window.Puntuacion; lo usan app.js (comparador, duelo, ficha) y el cuestionario.
   ============================================================ */
(() => {
  "use strict";

  // ---------- 3.1 Fórmulas base ----------
  const clamp01 = n => Math.max(0, Math.min(1, n));
  const lineal = (x, piso, techo) => 10 * clamp01((x - piso) / (techo - piso));
  const linealInv = (x, piso, techo) => 10 - lineal(x, piso, techo);
  const log2 = Math.log2;
  const logaritmica = (x, piso, techo) => (x > 0 ? 10 * clamp01((log2(x) - log2(piso)) / (log2(techo) - log2(piso))) : 0);
  const logInv = (x, piso, techo) => 10 - logaritmica(x, piso, techo);
  // 0 = el fabricante no publica el dato → nota neutra (5) en vez de premiar o castigar.
  const conDato = (v, f) => (Number(v) > 0 ? f(Number(v)) : 5);

  // ---------- 3.2 Rangos de referencia ----------
  const RANGOS = {
    nucleos: [4, 24], turbo: [3.5, 5.8], tgp: [35, 175], ram: [4, 64], ssd: [0.25, 4],
    brillo: [250, 600], hz: [60, 240], horas: [3, 15], peso: [1.0, 3.5], grosor: [12, 30],
    npu: [0, 50], precio: [300, 4000]
  };

  // ---------- 3.3 Tablas de niveles ----------
  // Se evalúan en orden: la primera expresión que coincide define el nivel.
  const NIVELES_CPU = [
    [/Ultra 9 (275|285|290)HX|Ryzen 9 99\d\dHX/i, 10],
    [/Ryzen AI Max|RTX Spark/i, 9.5],
    [/Ryzen 9 89\d\dHX|i9[ -]?14[79]00HX|i7[ -]?14700HX|Ultra 7 270HX/i, 9],
    [/Ultra 7 2\d\dHX/i, 8.5],
    [/i7[ -]?14650HX|Ryzen AI 9 HX|Ultra (9|X9) (285H|3\d\dH)|Ryzen 7 8745HX|Core 9 270H/i, 8],
    [/Ryzen AI 9|Ultra 7 (265H|255H|3\d\dH)|Ultra X7|i7[ -]?136[45]\dHX|i5[ -]?14450HX|Snapdragon X(2E|1E)/i, 7],
    [/Ultra 9 185H|Ryzen AI 7|Ryzen 7 (PRO )?(88\d\dHS|78\d\dHS|25\d|26\d)\b|Ultra 7 2\d\dV|Ultra 7 3\d5\b|Ultra 7$/i, 6.5],
    [/Ultra 7 1\d5H|i5[ -]?1(3450|2450)HX|Core 7 (240H|350)|Ultra 5 2\d5H|Ryzen AI 5|Ultra 5 2\d\dV|Ultra 5 3\d5\b|Snapdragon X1P/i, 6],
    [/Ultra 5$|i7[ -]?1\d6\d0H|Ryzen 7 (77|74)\d5HS|Ryzen 5 7535HS|i5[ -]?1(2500|3420|2450)H\b|Core 5 210H|Ryzen 7 170|Ryzen 5 (22|23)\d\b/i, 5],
    [/Core 5 (320|\d+U)|Core 5$|Ultra [57] \d+U|Ryzen [57] (PRO )?(\d{4}U|1[25]\d|21\d|40)\b|i[57][ -]?1\d{3}U/i, 4],
    [/N[123]00\b|Celeron|Pentium/i, 1.5],
    [/Core 3|i3|Ryzen 3/i, 2.5]
  ];
  const nivelCpu = c => (NIVELES_CPU.find(([re]) => re.test(String(c))) || [, 4])[1];

  const NIVELES_GPU = [
    [/RTX PRO 5000/i, 8], [/RTX PRO 3000/i, 5.6], [/RTX PRO 2000/i, 4.4], [/RTX PRO 1000/i, 3.4],
    [/RTX PRO 500|RTX 500 Ada/i, 2.7], [/Blackwell RTX/i, 5],
    [/5090/, 10], [/5080/, 8.8], [/4090/, 8.5], [/4080/, 7.6], [/5070 Ti/i, 7.4], [/5070/, 6.5],
    [/4070/, 6.0], [/5060/, 5.2], [/4060/, 4.6], [/5050/, 4.0], [/4050|RX 7600S/i, 3.6],
    [/8060S/i, 5], [/3050|890M|Arc B390/i, 3.2], [/880M/i, 3.0], [/860M/i, 2.6],
    [/Arc( Graphics)? 1[34]0[VT]|780M/i, 2.5], [/760M/i, 2.2],
    [/Arc|680M|840M|Adreno/i, 2], [/MX\d{3}|740M/i, 1.8], [/660M|Intel Graphics/i, 1.6],
    [/Iris Xe|Radeon|integrad/i, 1.5], [/UHD|610M|Vega/i, 1]
  ];
  const nivelGpu = g => (NIVELES_GPU.find(([re]) => re.test(String(g))) || [, 1.5])[1];
  const gpuDedicada = g => /GeForce|RTX|RX \d{4}|MX\d{3}/i.test(String(g));

  const nivelPanel = p => (/OLED/i.test(p) ? 10 : /Mini LED/i.test(p) ? 9 : /IPS|WVA/i.test(p) ? 6 : 4);
  const nivelRes = r => (/3840|3200/.test(r) ? 10 : /2880|3072/.test(r) ? 9 : /2560 × 1600/.test(r) ? 8 : /2560/.test(r) ? 7.5 : /1920 × 1200/.test(r) ? 6 : /1920/.test(r) ? 5 : 3);
  const nivelWifi = w => (/Wi-Fi 7/i.test(w) ? 10 : /6E/i.test(w) ? 8 : /Wi-Fi 6/i.test(w) ? 6 : /Wi-Fi 5/i.test(w) ? 3 : 5);
  const nivelPuertos = p => (/Thunderbolt|USB4/i.test(p) ? 10 : /USB-C/i.test(p) ? 7 : 4);
  const usbcVideo = p => /Thunderbolt|USB4|USB-C/i.test(p);

  /** Autonomía: horas = Wh / consumo típico de su clase (0 si no se publica la batería). */
  function horas(l) {
    const wh = Number(l.bateria);
    if (!wh) return 0;
    const cpu = String(l.cpu);
    let consumo = 7;                                             // ultrabook: CPU U/V/H sin gráfica dedicada
    if (gpuDedicada(l.gpu)) consumo = /HX/i.test(cpu) ? 18 : 12;
    return wh / consumo;
  }

  // ---------- Nota 0–10 de cada criterio ----------
  function criterios(l) {
    const nc = nivelCpu(l.cpu), ng = nivelGpu(l.gpu), h = horas(l);
    const tgp = gpuDedicada(l.gpu) ? Number(l.tgp) : 0;
    return {
      cpu: 0.70 * nc + 0.15 * lineal(Number(l.nucleos), ...RANGOS.nucleos) + 0.15 * conDato(l.turbo, v => lineal(v, ...RANGOS.turbo)),
      gpu: ng * (0.85 + 0.15 * (tgp ? lineal(tgp, ...RANGOS.tgp) : 0) / 10),
      ram: logaritmica(Number(l.ram), ...RANGOS.ram),
      ssd: logaritmica(Number(l.ssd), ...RANGOS.ssd),
      pantalla: 0.45 * nivelPanel(l.panel) + 0.30 * nivelRes(l.resolucion) + 0.25 * conDato(l.brillo, v => lineal(v, ...RANGOS.brillo)),
      refresco: lineal(Number(l.hz), ...RANGOS.hz),
      autonomia: h ? lineal(h, ...RANGOS.horas) : 5,
      peso: conDato(l.peso, v => linealInv(v, ...RANGOS.peso)),
      grosor: conDato(l.grosor, v => linealInv(v, ...RANGOS.grosor)),
      conectividad: 0.5 * nivelWifi(l.wifi) + 0.5 * nivelPuertos(l.puertos),
      npu: lineal(Number(l.npu), ...RANGOS.npu),
      precio: logInv(Number(l.precio), ...RANGOS.precio),
      // datos auxiliares para explicaciones y mínimos
      nivelCpu: nc, nivelGpu: ng, horas: h
    };
  }

  // ---------- 4.1 Pesos por perfil (suman 100) ----------
  const PERFILES = {
    estudiante: {
      titulo: "Estudio y movilidad",
      pesos: { cpu: 12, gpu: 4, ram: 10, ssd: 8, pantalla: 8, refresco: 2, autonomia: 18, peso: 14, grosor: 4, conectividad: 4, npu: 0, precio: 16 },
      minimos: (l, c) => [Number(l.ram) < 16 && "RAM menor a 16 GB", Number(l.ssd) < 0.5 && "SSD menor a 512 GB",
        Number(l.peso) > 2.0 && "pesa más de 2 kg", c.horas && c.horas < 6 && "menos de 6 h de batería"]
    },
    gamer: {
      titulo: "Gaming AAA",
      pesos: { cpu: 14, gpu: 30, ram: 8, ssd: 5, pantalla: 8, refresco: 12, autonomia: 3, peso: 3, grosor: 2, conectividad: 3, npu: 0, precio: 12 },
      minimos: (l, c) => [c.nivelGpu < 3.6 && "gráfica por debajo de una RTX 4050", Number(l.ram) < 16 && "RAM menor a 16 GB",
        Number(l.hz) < 120 && "pantalla de menos de 120 Hz", gpuDedicada(l.gpu) && Number(l.tgp) > 0 && Number(l.tgp) < 60 && "TGP menor a 60 W"]
    },
    competitivo: {
      titulo: "Gaming competitivo",
      pesos: { cpu: 12, gpu: 24, ram: 8, ssd: 5, pantalla: 8, refresco: 20, autonomia: 3, peso: 3, grosor: 2, conectividad: 3, npu: 0, precio: 12 },
      minimos: (l, c) => [c.nivelGpu < 3.6 && "gráfica por debajo de una RTX 4050", Number(l.ram) < 16 && "RAM menor a 16 GB",
        Number(l.hz) < 144 && "pantalla de menos de 144 Hz"]
    },
    creador: {
      titulo: "Creación y streaming",
      pesos: { cpu: 18, gpu: 14, ram: 16, ssd: 10, pantalla: 22, refresco: 2, autonomia: 4, peso: 3, grosor: 1, conectividad: 4, npu: 0, precio: 6 },
      minimos: (l, c) => [Number(l.ram) < 16 && "RAM menor a 16 GB", Number(l.ssd) < 1 && "SSD menor a 1 TB",
        c.nivelCpu < 6 && "procesador de gama baja para editar"]
    },
    oficina: {
      titulo: "Oficina",
      pesos: { cpu: 14, gpu: 2, ram: 12, ssd: 8, pantalla: 12, refresco: 2, autonomia: 16, peso: 12, grosor: 4, conectividad: 10, npu: 2, precio: 6 },
      minimos: (l, c) => [Number(l.ram) < 16 && "RAM menor a 16 GB", Number(l.peso) > 1.8 && "pesa más de 1,8 kg",
        c.horas && c.horas < 7 && "menos de 7 h de batería", !usbcVideo(l.puertos) && "sin USB-C con video"]
    }
  };

  /** Puntaje_p = (Σ w·s / 100) × F, con F = 0,6 si no cumple algún mínimo. */
  function perfil(l, clave, c = criterios(l)) {
    const p = PERFILES[clave];
    const base = Object.entries(p.pesos).reduce((a, [k, w]) => a + w * c[k], 0) / 100;
    const fallas = p.minimos(l, c).filter(Boolean);
    return { base, total: base * (fallas.length ? 0.6 : 1), fallas, criterios: c };
  }

  /** Los cuatro ejes que dibuja el comparador (radar, barras, duelo) más una nota general. */
  function resumen(l) {
    const c = criterios(l);
    const rendimiento = c.gpu * 0.45 + c.cpu * 0.35 + c.ram * 0.12 + c.ssd * 0.08;
    const pantalla = c.pantalla * 0.7 + c.refresco * 0.3;
    const portabilidad = c.autonomia * 0.4 + c.peso * 0.4 + c.grosor * 0.2;
    // Calidad/precio: lo que ofrece el equipo frente a lo que cuesta, ambos en escala fija.
    const valor = c.precio * 0.55 + ((rendimiento + pantalla + portabilidad) / 3) * 0.45;
    const total = rendimiento * 0.4 + pantalla * 0.25 + portabilidad * 0.15 + valor * 0.2;
    return { rendimiento, pantalla, portabilidad, valor, total, criterios: c };
  }

  window.Puntuacion = { RANGOS, PERFILES, criterios, perfil, resumen, nivelCpu, nivelGpu, gpuDedicada, horas };
})();
