package com.gamelab.patrones.comportamiento.state;

import java.util.Map;

/**
 * PATRÓN STATE  (familia: comportamiento)
 *
 * Contrato de las operaciones que dependen del estado del pedido. Por defecto toda
 * operación se rechaza; cada estado concreto redefine solo las que tiene permitidas.
 * Así desaparecen los if/switch por estado y un estado nuevo es una clase nueva.
 */
public interface EstadoPedido {

    String nombre();

    default void aprobarPago(PedidoTienda p) { p.rechazar("pagar"); }
    default void rechazarPago(PedidoTienda p) { p.rechazar("pagar"); }
    default void confirmarContraEntrega(PedidoTienda p) { p.rechazar("confirmar"); }
    default void avanzar(PedidoTienda p, Map<String, String> datos) { p.rechazar("avanzar"); }
    default void cancelar(PedidoTienda p) { p.rechazar("cancelar"); }
    /** Pago real con Yape o Plin: el cliente avisa que pagó y GameLab lo revisa a mano. */
    default void reportarPago(PedidoTienda p, String detalle) { p.rechazar("reportar el pago de"); }
    default void verificarPago(PedidoTienda p, boolean aprobado, String motivo) { p.rechazar("verificar el pago de"); }
    /** Pago real que confirma la pasarela (Mercado Pago con credenciales de producción). */
    default void confirmarPagoPasarela(PedidoTienda p, String detalle) { p.rechazar("pagar"); }

    /** Nombre del estado al que se puede avanzar, o null si este estado no avanza. */
    default String siguiente(PedidoTienda p) { return null; }
    default boolean admitePago() { return false; }
    default boolean admiteCancelacion() { return false; }

    /** Reconstruye el estado concreto a partir del texto guardado en MySQL. */
    static EstadoPedido desde(String nombre) {
        return switch (nombre) {
            case "PENDIENTE" -> new Pendiente();
            case "POR_VERIFICAR" -> new PorVerificar();
            case "CONFIRMADO" -> new Confirmado();
            case "PREPARANDO" -> new Preparando();
            case "ENVIADO" -> new Enviado();
            case "LISTO_RECOJO" -> new ListoRecojo();
            case "ENTREGADO" -> new Entregado();
            case "CANCELADO" -> new Cancelado();
            default -> throw new IllegalArgumentException("Estado de pedido desconocido: " + nombre);
        };
    }
}
