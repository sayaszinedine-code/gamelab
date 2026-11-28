package com.gamelab.patrones.comportamiento.strategy;

import java.util.Map;

/**
 * PATRÓN STRATEGY  (familia: comportamiento)
 *
 * Cada método de pago valida sus propios datos. La tienda solo pide "valida esto y
 * dame un resumen que se pueda guardar", sin un switch por método. Añadir un método
 * nuevo = registrar una estrategia más en MetodosPago.
 *
 * Todos son simulados: no hay pasarela ni se cobra dinero.
 */
public interface MetodoPago {

    /** Clave que llega desde el formulario y se guarda en el pedido. */
    String clave();

    /** Texto para mostrar en la interfaz. */
    String etiqueta();

    /**
     * Valida los datos del formulario y devuelve el resumen para el pedido y el ticket.
     * Ese resumen es lo único que se guarda: nunca el número completo, el CVV ni un código.
     *
     * @throws IllegalArgumentException si un dato no es válido; el mensaje no repite el dato
     */
    String resumen(Map<String, String> datos);

    /** true si se paga al recibir el pedido, no por adelantado. */
    default boolean pagaAlRecibir() { return false; }
}
