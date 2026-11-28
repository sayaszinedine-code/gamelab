package com.gamelab.tienda;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * ¿Se permiten los pagos simulados (tarjeta y transferencia de prueba, QR local, Yape simulado)?
 *
 * Están APAGADOS por defecto: en producción ningún cliente puede dar por pagado su propio pedido.
 * Para la exposición o el desarrollo local se encienden con la variable de entorno
 * GAMELAB_PAGOS_PRUEBA=true (o -Dgamelab.pagosPrueba=true, que tiene prioridad).
 *
 * Con los simulados apagados solo se cobra con:
 *   - EFECTIVO (se paga al recibir),
 *   - YAPE / PLIN con el cobro real activo (lo verifica el personal),
 *   - QR / tarjeta con Mercado Pago y un Access Token de producción.
 */
public final class ModoPagos {

    private ModoPagos() {}

    public static boolean simulados() {
        String prop = System.getProperty("gamelab.pagosPrueba");
        if (prop != null) return "true".equalsIgnoreCase(prop.strip());
        return "true".equalsIgnoreCase(String.valueOf(System.getenv("GAMELAB_PAGOS_PRUEBA")).strip());
    }

    /** Métodos que el checkout puede ofrecer ahora mismo. */
    public static List<String> disponibles() throws SQLException {
        return TiendaRepository.getInstance().transaccion(ModoPagos::disponibles);
    }

    static List<String> disponibles(Connection c) throws SQLException {
        var lista = new ArrayList<String>();
        boolean prueba = simulados();
        if (prueba || PagosQr.getInstance().pasarelaReal()) lista.add("QR");
        if (prueba || CobroYape.activo(c)) { lista.add("YAPE"); lista.add("PLIN"); }
        if (prueba) { lista.add("TARJETA"); lista.add("TRANSFERENCIA"); }
        lista.add("EFECTIVO");
        return lista;
    }

    /** ["QR","YAPE",...] para el catálogo de la tienda. Son claves fijas: no hace falta escapar. */
    public static String json() throws SQLException {
        return disponibles().stream().map(m -> "\"" + m + "\"").collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    /** Se llama al crear el pedido, dentro de la misma transacción. */
    static void exigirDisponible(Connection c, String metodo) throws SQLException {
        if (!disponibles(c).contains(metodo))
            throw new IllegalArgumentException("Ese método de pago no está disponible por ahora. Elige otro para completar tu compra.");
    }
}
