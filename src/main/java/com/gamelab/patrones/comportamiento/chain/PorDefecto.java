package com.gamelab.patrones.comportamiento.chain;

/** Último eslabón: siempre responde. Garantiza que ninguna consulta quede sin respuesta. */
public final class PorDefecto extends ManejadorChat {

    @Override protected boolean puedeAtender(Consulta c) { return true; }

    @Override protected RespuestaChat responder(Consulta c) {
        String t = c.normal().isBlank() ? "Escríbeme tu pregunta." : "No estoy seguro de haberte entendido.";
        return new RespuestaChat("ayuda", t + " Puedo ayudarte con: recomendar laptops por presupuesto o uso, métodos de pago, envíos y el estado de tu pedido.")
            .sugerir("Laptop gaming hasta $1500", "Algo liviano para estudiar", "¿Cómo puedo pagar?", "¿Dónde está mi pedido?")
            .enlace("Ver catálogo", "#/catalogo");
    }
}
