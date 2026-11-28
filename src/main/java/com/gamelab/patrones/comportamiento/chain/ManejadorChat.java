package com.gamelab.patrones.comportamiento.chain;

/**
 * PATRÓN CHAIN OF RESPONSIBILITY  (familia: comportamiento)
 *
 * Cada eslabón sabe reconocer UNA intención del cliente (saludo, recomendar, pagos,
 * envío, pedido, navegar…). Si la consulta es suya la responde; si no, la pasa al
 * siguiente. Quien pregunta (ChatHandler) solo conoce la cabeza de la cadena y no
 * hay un if/switch gigante por intención: una intención nueva = un eslabón nuevo.
 *
 * Además, atender() es un MÉTODO PLANTILLA: el recorrido es fijo y cada subclase
 * solo decide puedeAtender() y responder(). Si responder() devuelve null, la consulta
 * sigue al siguiente eslabón (así un fallo de la IA termina en PorDefecto).
 */
public abstract class ManejadorChat {

    private ManejadorChat siguiente;

    /** Engancha el siguiente eslabón y lo devuelve, para escribir a.enlazar(b).enlazar(c). */
    public ManejadorChat enlazar(ManejadorChat siguiente) { this.siguiente = siguiente; return siguiente; }

    public ManejadorChat siguiente() { return siguiente; }

    public final RespuestaChat atender(Consulta c) {
        if (puedeAtender(c)) {
            RespuestaChat r = responder(c);
            if (r != null) return r;   // null = «lo intenté y no pude» (p. ej. la IA no respondió): sigue la cadena
        }
        if (siguiente == null) throw new IllegalStateException("La cadena no tiene un eslabón final que responda siempre");
        return siguiente.atender(c);
    }

    protected abstract boolean puedeAtender(Consulta c);

    protected abstract RespuestaChat responder(Consulta c);
}
