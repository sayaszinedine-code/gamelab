package com.gamelab.patrones.creacional.factory;

import com.gamelab.patrones.creacional.builder.LaptopBuilder;

import java.util.Map;

/**
 * FACTORY METHOD — fábrica concreta: crea una Laptop a partir del formulario del
 * panel de administración (todos los valores llegan como texto y pueden faltar).
 */
public class FabricaDesdeFormulario extends FabricaDeLaptops<Map<String, String>> {

    private final String idForzado;   // en un PUT el id viene en la URL, no en el formulario

    public FabricaDesdeFormulario() { this(null); }

    public FabricaDesdeFormulario(String idForzado) { this.idForzado = idForzado; }

    /** Atajo sin SQLException: esta fuente nunca toca la base de datos. */
    public com.gamelab.model.Laptop crearDesdeMapa(Map<String, String> f) {
        return construir(f).build();
    }

    @Override
    protected LaptopBuilder construir(Map<String, String> f) {
        LaptopBuilder b = LaptopBuilder.nueva()
                .id(idForzado != null ? idForzado : txt(f, "id", ""))
                .marca(txt(f, "marca", ""))
                .modelo(txt(f, "modelo", ""))
                .serie(txt(f, "serie", "—"))
                .precio(entero(f, "precio", 0))
                .lanzamiento(entero(f, "lanzamiento", 2026))
                .destacado("1".equals(f.get("destacado")) || "true".equalsIgnoreCase(f.get("destacado")))
                .cpu(txt(f, "cpu", "—"), entero(f, "nucleos", 8), decimal(f, "turbo", 4.5), entero(f, "npu", 0))
                .gpu(txt(f, "gpu", "—"), entero(f, "vram", 8), entero(f, "tgp", 100))
                .memoria(entero(f, "ram", 16), txt(f, "ramTipo", "DDR5-5600"), decimal(f, "ssd", 1))
                .pantalla(decimal(f, "pantalla", 16), txt(f, "resolucion", "1920 × 1080 (FHD)"),
                          txt(f, "panel", "IPS"), entero(f, "hz", 144), entero(f, "brillo", 300))
                .chasis(decimal(f, "peso", 2.2), decimal(f, "grosor", 22),
                        txt(f, "chasis", "Aluminio"), txt(f, "color", "Negro"))
                .bateria(decimal(f, "bateria", 70))
                .so(txt(f, "so", "Windows 11 Home"))
                .puertos(txt(f, "puertos", "USB-C, USB-A, HDMI 2.1, 3.5 mm"))
                .refrigeracion(txt(f, "refrigeracion", "Doble ventilador"))
                .teclado(txt(f, "teclado", "Retroiluminado"))
                .wifi(txt(f, "wifi", "Wi-Fi 6E + Bluetooth 5.3"))
                .tema(txt(f, "temaA", "#f2c14e"), txt(f, "temaB", "#0b1a3a"));
        return b;
    }

    private static String txt(Map<String, String> m, String k, String pd) {
        String v = m.get(k);
        return (v == null || v.isBlank()) ? pd : v.trim();
    }

    private static int entero(Map<String, String> m, String k, int pd) {
        try { return Integer.parseInt(txt(m, k, String.valueOf(pd))); }
        catch (NumberFormatException e) { return pd; }
    }

    private static double decimal(Map<String, String> m, String k, double pd) {
        try { return Double.parseDouble(txt(m, k, String.valueOf(pd))); }
        catch (NumberFormatException e) { return pd; }
    }
}
