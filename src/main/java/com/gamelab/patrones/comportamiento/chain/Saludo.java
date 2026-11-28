package com.gamelab.patrones.comportamiento.chain;

/** Eslabón: «hola», «buenas», «gracias», «chau». Solo si el mensaje es corto (no es una pregunta disfrazada). */
public final class Saludo extends ManejadorChat {

    @Override protected boolean puedeAtender(Consulta c) {
        return c.normal().split(" ").length <= 3 && c.normal().matches("^(hola|holi|buenas|buen dia|buenos dias|buenas tardes|buenas noches|hey|que tal|gracias|muchas gracias|chau|adios|ok|listo|genial)\\b.*");
    }

    @Override protected RespuestaChat responder(Consulta c) {
        if (c.menciona("gracias", "chau", "adios", "ok", "listo", "genial"))
            return new RespuestaChat("saludo", "¡Con gusto! Si necesitas algo más, aquí estoy.").sugerir("Recomiéndame una laptop", "¿Dónde está mi pedido?");
        return new RespuestaChat("saludo", "¡Hola! Soy el asistente de GameLab. Puedo recomendarte una laptop por presupuesto o uso, explicarte pagos y envíos, o decirte cómo va tu pedido.")
            .sugerir("Laptop gaming hasta $1500", "¿Cómo puedo pagar?", "¿Cuánto cuesta el envío a Cusco?", "¿Dónde está mi pedido?");
    }
}
