package com.gamelab.tienda;

import com.gamelab.patrones.comportamiento.strategy.TarifaEnvio;
import com.gamelab.patrones.comportamiento.strategy.TarifasEnvio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Cómo y dónde se entrega un pedido, y con qué comprobante. Lo arma el servidor a partir
 * del formulario (compra web o venta en mostrador): el costo y las fechas los calcula la
 * estrategia de envío, nunca la página.
 */
public final class Despacho {

    private Despacho() {}

    /**
     * Entrega ya cotizada. entrega es DOMICILIO o RECOJO (lo que necesita el STATE);
     * Shalom cuenta como DOMICILIO porque viaja con guía, aunque el cliente recoja en agencia.
     */
    public record Entrega(String entrega, TarifaEnvio tarifa, BigDecimal costo, LocalDate desde, LocalDate hasta,
                          String direccion, String ciudad, UbigeoPeru.Destino destino) {}

    public static Entrega entrega(Map<String, String> f, BigDecimal subtotal) {
        String clave = f.getOrDefault("envio", "");
        // Formularios anteriores solo mandaban entrega=RECOJO.
        if (clave.isEmpty() && "RECOJO".equals(f.get("entrega"))) clave = "RECOJO";
        TarifaEnvio t = TarifasEnvio.de(clave);
        if ("RECOJO".equals(t.clave())) {
            var o = TarifasEnvio.cotizar(t, null, subtotal);
            return new Entrega("RECOJO", t, o.costo(), o.desde(), o.hasta(), "Recojo en tienda · Av. Arequipa 2450, Lince", "Lima, Lima, Lima", null);
        }
        var destino = UbigeoPeru.destino(f.get("departamento"), f.get("provincia"), f.get("distrito"), true);
        var o = TarifasEnvio.cotizar(t, destino, subtotal);
        String direccion;
        if (t.aDomicilio()) {
            direccion = TiendaRepository.campo(f, "direccion", 8, 180);
            String ref = f.getOrDefault("referencia", "").strip();
            if (ref.length() > 60 || ref.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("La referencia admite hasta 60 caracteres");
            if (!ref.isEmpty()) direccion += " (Ref.: " + ref + ")";
        } else direccion = "Agencia " + t.transportista() + " de " + destino.provincia();
        return new Entrega("DOMICILIO", t, o.costo(), o.desde(), o.hasta(), direccion, destino.texto(), destino);
    }

    /** Boleta (con DNI) o factura (con RUC y razón social), como en cualquier tienda del Perú. */
    public record Comprobante(String tipo, String ruc, String razonSocial) {
        public String serie() { return "FACTURA".equals(tipo) ? "F001" : "B001"; }
    }

    public static Comprobante comprobante(Map<String, String> f) {
        String tipo = f.getOrDefault("comprobante", "BOLETA");
        if ("BOLETA".equals(tipo)) return new Comprobante("BOLETA", null, null);
        if (!"FACTURA".equals(tipo)) throw new IllegalArgumentException("Elige boleta o factura");
        String ruc = f.getOrDefault("ruc", "").strip();
        if (!rucValido(ruc)) throw new IllegalArgumentException("Revisa el RUC: 11 dígitos que empiezan con 10, 15, 17 o 20");
        return new Comprobante("FACTURA", ruc, TiendaRepository.campo(f, "razonSocial", 3, 150));
    }

    /** RUC de SUNAT: prefijo válido y dígito verificador (módulo 11). */
    public static boolean rucValido(String ruc) {
        if (ruc == null || !ruc.matches("(10|15|16|17|20)[0-9]{9}")) return false;
        int[] pesos = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
        int suma = 0;
        for (int i = 0; i < 10; i++) suma += (ruc.charAt(i) - '0') * pesos[i];
        int dv = 11 - suma % 11;
        if (dv == 10) dv = 0; else if (dv == 11) dv = 1;
        return dv == ruc.charAt(10) - '0';
    }
}
