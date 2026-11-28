package com.gamelab.patrones.comportamiento.chain;

import java.io.IOException;
import java.util.List;

/**
 * Lo único que el chat necesita de un modelo de lenguaje. ChatIAAdapter (patrón ADAPTER)
 * traduce este contrato a la API HTTP de Groq o de DeepSeek; la Demo usa uno falso.
 */
public interface ModeloLenguaje {

    /** Un mensaje previo de la conversación: rol "user" (cliente) o "assistant" (GameLab). */
    record Turno(String rol, String texto) {}

    /** true si hay clave configurada (si no, el eslabón de IA se salta solo). */
    boolean disponible();

    /** Nombre para la etiqueta del chat («IA · Groq»). */
    default String nombre() { return "IA"; }

    /** Envía las instrucciones y la conversación; devuelve el texto del modelo. */
    String completar(String instrucciones, List<Turno> conversacion) throws IOException;

    /** Sin modelo: el chat funciona solo con reglas. */
    ModeloLenguaje NINGUNO = new ModeloLenguaje() {
        public boolean disponible() { return false; }
        public String completar(String i, List<Turno> c) { throw new IllegalStateException("Sin modelo de lenguaje"); }
    };
}
