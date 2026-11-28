package com.gamelab.patrones.estructural.adapter;

import java.io.IOException;
import java.math.BigDecimal;

/**
 * PATRÓN ADAPTER  (familia: estructural) — interfaz objetivo.
 *
 * La tienda solo sabe "crea un cobro con QR" y "dime cómo va ese cobro". Cada pasarela
 * real tiene su propia API (rutas, JSON, nombres de estados); su adaptador la traduce a
 * esta interfaz. Cambiar de Mercado Pago a otra pasarela = escribir otro adaptador,
 * sin tocar la tienda ni la pantalla del QR.
 */
public interface ProveedorQr {

    /** Nombre que ve el cliente debajo del QR. */
    String nombre();

    /** true si el cobro pasa por una pasarela real en modo de pruebas. */
    boolean esPasarela();

    /** Crea el cobro y devuelve el enlace que se dibuja como QR. */
    Cobro crear(String pedidoId, String descripcion, BigDecimal montoSoles, String urlBase) throws IOException;

    /** Consulta el cobro en la pasarela y lo traduce a un estado de la tienda. */
    Resultado consultar(Cobro cobro) throws IOException;

    /** Lo que la tienda guarda mientras el QR está en pantalla. */
    record Cobro(String pedidoId, String referencia, String enlace, BigDecimal monto, java.time.Instant creado) {}

    enum Estado { PENDIENTE, APROBADO, RECHAZADO }

    /** operacion: número de operación de la pasarela, o vacío. */
    record Resultado(Estado estado, String operacion) {
        public static final Resultado PENDIENTE = new Resultado(Estado.PENDIENTE, "");
    }
}
