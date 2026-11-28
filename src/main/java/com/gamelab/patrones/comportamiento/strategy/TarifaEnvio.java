package com.gamelab.patrones.comportamiento.strategy;

import com.gamelab.tienda.UbigeoPeru.Destino;

import java.math.BigDecimal;

/**
 * PATRÓN STRATEGY  (familia: comportamiento)
 *
 * Cada forma de entrega sabe a dónde llega, cuánto cobra y cuántos días hábiles tarda.
 * La tienda solo pregunta «¿llegas a este destino? ¿cuánto y cuándo?», sin un switch por
 * transportista. Añadir un courier nuevo = registrar una estrategia más en TarifasEnvio.
 *
 * Tarifas y plazos son referenciales (modo prueba): no hay integración con los couriers.
 */
public interface TarifaEnvio {

    /** Clave que llega desde el formulario y se guarda en el pedido (envio_tipo). */
    String clave();

    /** Texto para mostrar en la interfaz. */
    String etiqueta();

    /** Empresa que lleva el paquete; vacío si el cliente recoge en tienda. */
    String transportista();

    /** true si el paquete llega a la puerta del cliente; false en recojo (tienda o agencia). */
    boolean aDomicilio();

    /** true si la estrategia puede atender ese destino. */
    boolean cubre(Destino destino);

    /** Costo en USD para ese destino y ese subtotal (algunas tarifas son gratis desde un monto). */
    BigDecimal costo(Destino destino, BigDecimal subtotal);

    /** Plazo en días hábiles (lunes a sábado, sin feriados): mínimo y máximo. */
    int[] dias(Destino destino);

    /** Una línea para el cliente: dónde recibe o recoge. */
    String detalle(Destino destino);

    /** Número de guía sugerido para el vendedor (el formato que usa cada empresa). */
    String guiaSugerida(String numeroPedido);
}
