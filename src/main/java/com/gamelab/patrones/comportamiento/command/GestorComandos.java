package com.gamelab.patrones.comportamiento.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * COMMAND — invocador y caretaker: ejecuta comandos y los apila para poder
 * deshacerlos. No sabe qué hace cada uno ni lee los Mementos que guardan.
 * Hay un historial por cliente (su carrito) y uno compartido para el inventario.
 */
public final class GestorComandos {

    private static final int MAXIMO = 20;
    private static final Map<String, GestorComandos> HISTORIALES = new ConcurrentHashMap<>();

    public static GestorComandos carrito(String usuario) {
        return HISTORIALES.computeIfAbsent("carrito:" + usuario, k -> new GestorComandos());
    }

    public static GestorComandos inventario() {
        return HISTORIALES.computeIfAbsent("inventario", k -> new GestorComandos());
    }

    private final Deque<Comando> ejecutados = new ArrayDeque<>();

    public synchronized void ejecutar(Comando comando) throws Exception {
        comando.ejecutar();              // si falla, no entra al historial
        ejecutados.push(comando);
        if (ejecutados.size() > MAXIMO) ejecutados.removeLast();  // límite de memoria
    }

    /** Deshace el último comando y devuelve su descripción. */
    public synchronized String deshacer() throws Exception {
        if (ejecutados.isEmpty()) throw new IllegalArgumentException("No hay nada que deshacer");
        Comando ultimo = ejecutados.peek();
        try {
            ultimo.deshacer();
        } finally {
            ejecutados.pop();            // aunque no se pueda deshacer, se descarta
        }
        return ultimo.descripcion();
    }

    /** Descripción de lo que se desharía, o vacío. */
    public synchronized String siguienteDeshacer() {
        return ejecutados.isEmpty() ? "" : ejecutados.peek().descripcion();
    }

    public synchronized void olvidar() {
        ejecutados.clear();
    }
}
