package com.gamelab.patrones;

import com.gamelab.patrones.comportamiento.strategy.VerificacionSimulada;
import com.gamelab.patrones.comportamiento.strategy.VerificadorDni;
import com.gamelab.patrones.creacional.abstractfactory.FabricaReporte;
import com.gamelab.patrones.creacional.builder.DocumentoVentaBuilder;
import com.gamelab.patrones.creacional.builder.ReporteBuilder;
import com.gamelab.patrones.creacional.builder.ReporteTextoBuilder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Demostración SIN MySQL de los patrones añadidos el 2026-11-10:
 *   BUILDER  → el mismo director arma un reporte HTML (ReporteTextoBuilder) y una proforma
 *              (DocumentoVentaBuilder): mismos pasos, distinta representación.
 *   STRATEGY → VerificadorDni: la estrategia simulada valida el formato y es repetible.
 *
 * Ejecutar desde IntelliJ: clic derecho → Run 'VentasIdentidadDemo.main()'.
 */
public class VentasIdentidadDemo {

    private static int fallos = 0;

    /** Director: siempre los mismos pasos, no sabe qué builder recibe. */
    static String construir(ReporteBuilder b) {
        b.iniciar("Prueba", List.of("Equipo", "Unid.", "Precio USD", "Subtotal USD"));
        b.agregarFila(List.of("Laptop A", "2", "1000.00", "2000.00"));
        b.agregarFila(List.of("Laptop B", "1", "1499.50", "1499.50"));
        return b.finalizar();
    }

    public static void main(String[] args) {
        // ---------- BUILDER ----------
        String reporte = construir(new ReporteTextoBuilder(FabricaReporte.para("html")));
        var proforma = new DocumentoVentaBuilder(new DocumentoVentaBuilder.Encabezado("PROFORMA / COTIZACIÓN", "COT-000001",
            "2026-11-10", "17/11/2026", "Cliente <Prueba>", "DNI 90000001", "Vendedor (vendedor)", "", "No reserva unidades.", false));
        String html = construir(proforma);
        check("El mismo director produce el reporte del catálogo", reporte.contains("<table>") && reporte.contains("Laptop A"));
        check("…y también la proforma (otra representación)", html.contains("PROFORMA / COTIZACIÓN") && html.contains("Válida hasta: 17/11/2026"));
        check("La proforma suma el total: 3499.50", proforma.total().compareTo(new BigDecimal("3499.50")) == 0 && html.contains("Total USD 3499.50"));
        check("La proforma está rotulada como documento interno (no es comprobante)", html.contains("DOCUMENTO INTERNO DE GAMELAB"));
        check("Escapa el HTML de los datos del cliente", html.contains("Cliente &lt;Prueba&gt;") && !html.contains("<Prueba>"));
        boolean protegido;
        try { new DocumentoVentaBuilder(null).agregarFila(List.of("x", "1", "1", "1")); protegido = false; }
        catch (IllegalStateException e) { protegido = true; }
        check("No deja agregar filas sin iniciar el documento", protegido);

        // ---------- STRATEGY ----------
        VerificadorDni simulada = new VerificacionSimulada();
        try {
            var a = simulada.verificar("90000001").orElseThrow();
            var b = simulada.verificar("90000001").orElseThrow();
            System.out.println("  Simulación de 90000001 → " + a.nombreCompleto() + " (fuente: " + simulada.fuente() + ")");
            check("La simulación devuelve datos y se rotula SIMULACIÓN", simulada.simulada() && "SIMULACIÓN".equals(simulada.fuente()));
            check("Es repetible: el mismo DNI da el mismo nombre ficticio", a.equals(b));
            check("Rechaza formato inválido (letras)", simulada.verificar("1234567a").isEmpty());
            check("Rechaza 7 dígitos", simulada.verificar("1234567").isEmpty());
            check("Rechaza los 8 dígitos iguales", simulada.verificar("11111111").isEmpty());
        } catch (Exception e) {
            check("La simulación no debería lanzar excepciones: " + e, false);
        }
        // ---------- Tarjeta en mostrador (POS): sin número completo ni CVV ----------
        var pos = new java.util.HashMap<>(java.util.Map.of("tarjetaTipo", "DEBITO", "tarjetaMarca", "Visa", "tarjetaUltimos4", "4242", "posOperacion", "000123"));
        check("POS: se registra marca, tipo, últimos 4 y operación",
            com.gamelab.patrones.comportamiento.strategy.MetodosPago.resumenPos(pos).equals("Visa débito •••• 4242 · POS op. 000123"));
        pos.put("tarjetaUltimos4", "4242424242424242");
        check("POS: rechaza el número completo de la tarjeta", rechaza(() -> com.gamelab.patrones.comportamiento.strategy.MetodosPago.resumenPos(pos)));
        pos.put("tarjetaUltimos4", "4242"); pos.put("posOperacion", "");
        check("POS: exige la operación del voucher", rechaza(() -> com.gamelab.patrones.comportamiento.strategy.MetodosPago.resumenPos(pos)));

        System.out.println(fallos == 0 ? "\nTODO CORRECTO" : "\nFALLARON " + fallos + " comprobaciones");
        System.exit(fallos == 0 ? 0 : 1);
    }

    private static boolean rechaza(Runnable r) {
        try { r.run(); return false; } catch (IllegalArgumentException e) { return true; }
    }

    private static void check(String que, boolean ok) {
        System.out.printf("[%s] %s%n", ok ? "OK" : "FALLA", que);
        if (!ok) fallos++;
    }
}
