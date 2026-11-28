// Filas de la tabla de comparación.
// El catálogo NO está aquí: lo entrega el backend Java desde MySQL en /api/laptops.
// mejor: "max" → gana el valor más alto, "min" → gana el más bajo, null → sin ganador
const fmtNum = v => (Number(v) === Math.round(Number(v)) ? String(Math.round(Number(v))) : String(v).replace(".", ","));

const SPECS = [
  { grupo: "Precio y sistema" },
  { key: "precio", label: "Precio (USD)", mejor: "min", fmt: v => "$" + Number(v).toLocaleString("es") },
  { key: "so", label: "Sistema operativo", mejor: null },
  { key: "lanzamiento", label: "Año de lanzamiento", mejor: "max" },
  { grupo: "Procesador" },
  { key: "cpu", label: "CPU", mejor: null },
  { key: "nucleos", label: "Núcleos", mejor: "max" },
  { key: "turbo", label: "Frecuencia turbo", mejor: "max", fmt: v => (Number(v) ? fmtNum(v) + " GHz" : "—") },
  { key: "npu", label: "NPU (TOPS)", mejor: "max", fmt: v => (Number(v) ? v + " TOPS" : "—") },
  { grupo: "Gráficos" },
  { key: "gpu", label: "GPU", mejor: null },
  { key: "vram", label: "VRAM", mejor: "max", fmt: v => (Number(v) ? v + " GB" : "Compartida") },
  { key: "tgp", label: "Potencia total (TGP)", mejor: "max", fmt: v => (Number(v) ? v + " W" : "—") },
  { grupo: "Memoria y almacenamiento" },
  { key: "ram", label: "RAM", mejor: "max", fmt: v => v + " GB" },
  { key: "ramTipo", label: "Tipo de RAM", mejor: null },
  { key: "ssd", label: "SSD NVMe", mejor: "max", fmt: v => (Number(v) < 1 ? Math.round(Number(v) * 1024) + " GB" : fmtNum(v) + " TB") },
  { grupo: "Pantalla" },
  { key: "pantalla", label: "Tamaño", mejor: null, fmt: v => fmtNum(v) + '"' },
  { key: "resolucion", label: "Resolución", mejor: null },
  { key: "panel", label: "Tipo de panel", mejor: null },
  { key: "hz", label: "Tasa de refresco", mejor: "max", fmt: v => v + " Hz" },
  { key: "brillo", label: "Brillo máximo", mejor: "max", fmt: v => (Number(v) ? v + " nits" : "—") },
  { grupo: "Diseño" },
  { key: "peso", label: "Peso", mejor: "min", fmt: v => (Number(v) ? Number(v).toFixed(2).replace(".", ",") + " kg" : "—") },
  { key: "grosor", label: "Grosor", mejor: "min", fmt: v => (Number(v) ? fmtNum(v) + " mm" : "—") },
  { key: "chasis", label: "Chasis", mejor: null },
  { key: "color", label: "Color", mejor: null },
  { key: "teclado", label: "Teclado", mejor: null },
  { key: "refrigeracion", label: "Refrigeración", mejor: null },
  { grupo: "Conectividad y batería" },
  { key: "bateria", label: "Batería", mejor: "max", fmt: v => (Number(v) ? fmtNum(v) + " Wh" : "—") },
  { key: "puertos", label: "Puertos", mejor: null },
  { key: "wifi", label: "Inalámbrico", mejor: null }
];

// Campos del formulario de administración: [clave, etiqueta, tipo, ancho]
const CAMPOS_ADMIN = [
  ["id", "Identificador", "text", 1], ["marca", "Marca", "text", 1],
  ["modelo", "Modelo", "text", 2], ["serie", "Serie", "text", 1],
  ["precio", "Precio (USD)", "number", 1], ["lanzamiento", "Año", "number", 1],
  ["cpu", "CPU", "text", 2], ["nucleos", "Núcleos", "number", 1], ["turbo", "Turbo (GHz)", "number", 1],
  ["npu", "NPU (TOPS)", "number", 1], ["gpu", "GPU", "text", 2], ["vram", "VRAM (GB)", "number", 1],
  ["tgp", "TGP (W)", "number", 1], ["ram", "RAM (GB)", "number", 1], ["ramTipo", "Tipo de RAM", "text", 1],
  ["ssd", "SSD (TB)", "number", 1], ["pantalla", 'Pantalla (")', "number", 1],
  ["resolucion", "Resolución", "text", 2], ["panel", "Panel", "text", 1], ["hz", "Refresco (Hz)", "number", 1],
  ["brillo", "Brillo (nits)", "number", 1], ["peso", "Peso (kg)", "number", 1], ["grosor", "Grosor (mm)", "number", 1],
  ["bateria", "Batería (Wh)", "number", 1], ["so", "Sistema operativo", "text", 1],
  ["puertos", "Puertos", "text", 3], ["refrigeracion", "Refrigeración", "text", 2],
  ["teclado", "Teclado", "text", 2], ["color", "Color", "text", 1], ["chasis", "Chasis", "text", 2],
  ["wifi", "Inalámbrico", "text", 2], ["temaA", "Color tema 1", "color", 1], ["temaB", "Color tema 2", "color", 1]
];
